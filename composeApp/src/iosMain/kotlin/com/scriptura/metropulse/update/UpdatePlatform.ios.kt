package com.scriptura.metropulse.update

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.allocArrayOf
import kotlinx.cinterop.memScoped
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSURLResponse
import platform.Foundation.NSURLSession
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setAllHTTPHeaderFields
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIModalPresentationFormSheet
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

/* iOS OTA plumbing: HTTPS fetch + IN-APP update download + share-sheet
 * hand-off. Unsigned dev IPAs cannot install themselves, so "install"
 * downloads the release IPA INTO the app (Documents, atomic write) and then
 * presents the iOS share sheet with the finished file — AltStore / SideStore
 * register as .ipa handlers there ("Copy to SideStore" installs over the
 * air), and "Save to Files" covers Sideloadly / xtool from a PC. No Safari,
 * no GitHub page, no manual asset hunting. */

/* v1.9.5: the old implementation read NSData(contentsOfURL:) — a BLOCKING
 * call with the OS-default ~60 s timeout. The launch OTA check therefore
 * held the "ota-start" forensic stage for up to a minute, and any kill
 * inside that window looked like a silent crash at startup. Now a real
 * NSURLSession task carries the caller's timeout, never blocks a worker
 * thread, and is cancelled the moment the coroutine dies. */

@OptIn(ExperimentalForeignApi::class)
actual suspend fun httpGetString(url: String, readTimeoutMs: Int): String? =
    suspendCancellableCoroutine { cont ->
        try {
            val nsUrl = NSURL.URLWithString(url)
            if (nsUrl == null) {
                cont.resume(null)
                return@suspendCancellableCoroutine
            }
            val request = NSMutableURLRequest.requestWithURL(nsUrl).apply {
                setTimeoutInterval(readTimeoutMs / 1000.0)
            }
            val session = NSURLSession.sharedSession
            val task = session.dataTaskWithRequest(
                request = request,
                completionHandler = { data, _, _ ->
                    val text = data?.let {
                        NSString.create(data = it, encoding = NSUTF8StringEncoding)
                    }?.toString()
                    // resuming twice (completion racing cancellation) throws —
                    // swallow it; a cancelled continuation must not take the
                    // app down
                    runCatching { cont.resume(text) }
                },
            )
            cont.invokeOnCancellation {
                runCatching { task.cancel() }
            }
            task.resume()
        } catch (_: Throwable) {
            runCatching { cont.resume(null) }
        }
    }

@OptIn(ExperimentalForeignApi::class)
actual suspend fun httpPostString(
    url: String,
    body: String,
    contentType: String,
    bearerToken: String?,
    readTimeoutMs: Int,
): String? = suspendCancellableCoroutine { cont ->
    try {
        val nsUrl = NSURL.URLWithString(url)
        if (nsUrl == null) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        val payload = memScoped {
            val bytes = body.encodeToByteArray()
            NSData.create(bytes = allocArrayOf(bytes), length = bytes.size.toULong())
        }
        // the mutable-request mutators (setHTTPMethod / setAllHTTPHeaderFields /
        // setHTTPBody) are ObjC category methods that K/N exposes as top-level
        // EXTENSIONS of platform.Foundation — they need the explicit imports
        // above and an explicit receiver (CI-refuted: without the import every
        // form — method, Swift-style property — is unresolved)
        val headers: Map<Any?, Any?> = buildMap {
            put("Content-Type", contentType)
            put("Accept", "application/json")
            put("User-Agent", "MetroPulse-TunerAgent/1.0")
            if (!bearerToken.isNullOrEmpty()) put("Authorization", "Bearer $bearerToken")
        }
        val request = NSMutableURLRequest.requestWithURL(nsUrl)
        request.setTimeoutInterval(readTimeoutMs / 1000.0)
        request.setHTTPMethod("POST")
        request.setAllHTTPHeaderFields(headers)
        request.setHTTPBody(payload)
        val session = NSURLSession.sharedSession
        val task = session.dataTaskWithRequest(
            request = request,
            completionHandler = { data, response, _ ->
                val ok = (response as? NSHTTPURLResponse)?.statusCode?.let { it in 200..299 } ?: false
                val text = if (ok) data?.let {
                    NSString.create(data = it, encoding = NSUTF8StringEncoding)
                }?.toString() else null
                // resuming twice (completion racing cancellation) throws —
                // swallow it; a cancelled continuation must not take the
                // app down
                runCatching { cont.resume(text) }
            },
        )
        cont.invokeOnCancellation {
            runCatching { task.cancel() }
        }
        task.resume()
    } catch (_: Throwable) {
        runCatching { cont.resume(null) }
    }
}

actual suspend fun performUpdateInstall(releaseUrl: String, apkUrl: String?, ipaUrl: String?): String? {
    val url = ipaUrl ?: run {
        // no IPA asset on the release (never happened so far — every release
        // ships one) — degrade to the release page instead of failing blind
        openInBrowser(releaseUrl)
        return "No update package found in the release — opened the release page instead."
    }
    reportUpdateInstallHint(null)
    val fileName = url.substringAfterLast('/').ifBlank { "MetroPulse-update.ipa" }
    val path = runCatching { downloadIpaToDevice(url, fileName) }
        .getOrElse { return it.message ?: "Update download failed — try again." }
        ?: return "Update download failed — check your connection and try again."
    // Repeated taps never re-download a package that is already on the
    // device — the share sheet opens instantly with the cached IPA.
    return presentIpaShareSheet(path)
}

/** Documents directory — resolved per-app through NSFileManager (same
 *  pattern as ota/OtaStorage.ios.kt), so each app sandbox / LiveContainer
 *  guest downloads into its own copy. */
private fun documentsDirectoryPath(): String? = runCatching {
    NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
        .firstOrNull() as? String
}.getOrNull()

/** Downloads the release IPA into the app sandbox. The package is ~50 MB so
 *  the whole request carries a 5-minute timeout and the result is validated
 *  (HTTP 2xx, ≥ 1 MB — a GitHub error page would be kilobytes) before it is
 *  written ATOMICALLY (NSData.writeToFile atomically — iOS stages the data
 *  in an auxiliary file and renames it, an interrupted download can never
 *  leave a half-written .ipa behind). A finished IPA from a previous tap is
 *  reused, not re-downloaded. Returns the absolute file path, null when the
 *  request failed, or throws with a human-readable message on guardrails. */
@OptIn(ExperimentalForeignApi::class)
private suspend fun downloadIpaToDevice(url: String, fileName: String): String? =
    suspendCancellableCoroutine { cont ->
        try {
            val dir = documentsDirectoryPath()
            if (dir == null) {
                cont.resumeWith(Result.failure(IllegalStateException("Device storage unavailable — try again.")))
                return@suspendCancellableCoroutine
            }
            val path = dir.trimEnd('/') + "/" + fileName
            // cached from a previous install tap? reuse it (share sheet only)
            val cached = runCatching {
                if (NSFileManager.defaultManager.fileExistsAtPath(path)) {
                    NSData.create(contentsOfFile = path)
                } else {
                    null
                }
            }.getOrNull()
            if (cached != null && cached.length.toLong() >= 1_000_000L) {
                cont.resume(path)
                return@suspendCancellableCoroutine
            }
            val nsUrl = NSURL.URLWithString(url)
            if (nsUrl == null) {
                cont.resume(null)
                return@suspendCancellableCoroutine
            }
            val request = NSMutableURLRequest.requestWithURL(nsUrl).apply {
                // ~50 MB over mobile networks — the default 60 s is far too
                // tight for the tail of a slow download
                setTimeoutInterval(300.0)
            }
            val task = NSURLSession.sharedSession.dataTaskWithRequest(
                request = request,
                completionHandler = { data, response, error ->
                    // every resume below is wrapped: resuming a continuation
                    // that was already cancelled (screen left mid-download)
                    // throws — the same runCatching shape httpGetString /
                    // httpPostString ship above; a thrown exception inside an
                    // ObjC completion block would abort the process
                    runCatching {
                        val http = response as? NSHTTPURLResponse
                        val bytes = data?.let { it.length.toLong() } ?: 0L
                        when {
                            error != null -> cont.resumeWith(Result.failure(
                                IllegalStateException("Download failed — check your connection and try again.")))
                            http == null || http.statusCode !in 200..299 ->
                                cont.resume(null)
                            data == null || bytes < 1_000_000L -> cont.resumeWith(Result.failure(
                                IllegalStateException("Downloaded update looks incomplete — try again.")))
                            else -> {
                                val written = runCatching {
                                    data.writeToFile(path, atomically = true)
                                }.getOrDefault(false)
                                if (written) cont.resume(path) else cont.resumeWith(Result.failure(
                                    IllegalStateException("Could not save the update on the device — try again.")))
                            }
                        }
                    }
                },
            )
            cont.invokeOnCancellation {
                runCatching { task.cancel() }
            }
            task.resume()
        } catch (_: Throwable) {
            runCatching { cont.resume(null) }
        }
    }

/** Presents the iOS share sheet with the downloaded .ipa so the user hands
 *  it to AltStore / SideStore (one tap — both register as .ipa handlers) or
 *  saves it to Files for a PC-side sideload. Main-thread presentation (the
 *  download coroutine resumes on a worker thread) — the exact pattern
 *  core/ImageShare.ios.kt ships for the Verse Image share sheet. */
@OptIn(ExperimentalForeignApi::class)
private fun presentIpaShareSheet(path: String): String? = runCatching {
    val fileUrl = NSURL.fileURLWithPath(path)
    dispatch_async(dispatch_get_main_queue()) {
        try {
            val root = UIApplication.sharedApplication.keyWindow?.rootViewController
            val activity = UIActivityViewController(listOf(fileUrl), null)
            // iPad support: anchor to the window center (same as ImageShare)
            activity.modalPresentationStyle = UIModalPresentationFormSheet
            root?.presentViewController(activity, true, null)
        } catch (_: Throwable) {
            // a share-sheet failure must never abort the process
        }
    }
    reportUpdateInstallHint(
        "Update downloaded — choose AltStore / SideStore in the share sheet " +
            "(or Save to Files and sideload with your usual tool).",
    )
    null
}.getOrElse { it.message ?: "Could not open the share sheet." }

actual fun openInBrowser(url: String) {
    runCatching {
        val nsUrl = NSURL.URLWithString(url) ?: return
        // openURL must be called on the main thread; dispatch when we're not
        // (e.g. after a background download coroutine resumes on Default).
        dispatch_async(dispatch_get_main_queue()) {
            UIApplication.sharedApplication.openURL(
                nsUrl,
                options = emptyMap<Any?, Any?>(),
                completionHandler = null,
            )
        }
    }
}
