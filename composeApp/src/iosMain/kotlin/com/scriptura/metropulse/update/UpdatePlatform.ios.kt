package com.scriptura.metropulse.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.UIKit.UIApplication
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/* iOS OTA plumbing: HTTPS fetch + Safari hand-off. Unsigned dev IPAs cannot
 * be installed in-app, so "install" opens the GitHub release page where the
 * user downloads the IPA and sideloads it (AltStore / Sideloadly / Xcode). */

/* NSData's contentsOfURL read uses the OS default (~60 s) request timeout —
 * already above the small-API timeouts, and [readTimeoutMs] only needs to
 * cover the multi-MB songbook fetches, so the parameter is accepted but the
 * platform default is appropriate for both cases here. */
actual suspend fun httpGetString(url: String, readTimeoutMs: Int): String? = withContext(Dispatchers.Default) {
    runCatching {
        val nsUrl = NSURL.URLWithString(url) ?: return@runCatching null
        val data = NSData.create(contentsOfURL = nsUrl) ?: return@runCatching null
        NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
    }.getOrNull()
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
