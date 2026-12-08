package com.scriptura.metropulse.update

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSURLResponse
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDataTask
import platform.Foundation.create
import platform.UIKit.UIApplication
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.concurrent.AtomicBoolean
import kotlin.coroutines.resume

/* iOS OTA plumbing: HTTPS fetch + Safari hand-off. Unsigned dev IPAs cannot
 * be installed in-app, so "install" opens the GitHub release page where the
 * user downloads the IPA and sideloads it (AltStore / Sideloadly / xtool). */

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
            val config = NSURLSessionConfiguration.defaultSessionConfiguration().apply {
                timeoutIntervalForRequest = readTimeoutMs / 1000.0
                timeoutIntervalForResource = readTimeoutMs / 1000.0 * 2.0
            }
            val session = NSURLSession.sessionWithConfiguration(config)
            val done = AtomicBoolean(false)
            val task: NSURLSessionDataTask = session.dataTaskWithURL(nsUrl) { data: NSData?, _: NSURLResponse?, _: NSError? ->
                runCatching { session.finishTasksAndInvalidate() }
                if (done.compareAndSet(false, true)) {
                    val text = data?.let {
                        NSString.create(data = it, encoding = NSUTF8StringEncoding)
                    }?.toString()
                    cont.resume(text)
                }
            }
            cont.invokeOnCancellation {
                if (done.compareAndSet(false, true)) {
                    runCatching { task.cancel() }
                }
            }
            task.resume()
        } catch (_: Throwable) {
            cont.resume(null)
        }
    }

actual suspend fun performUpdateInstall(releaseUrl: String, apkUrl: String): String? {
    openInBrowser(releaseUrl)
    return null
}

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
