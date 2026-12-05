package com.scriptura.metropulse.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.UIKit.UIApplication

/* iOS OTA plumbing: HTTPS fetch + Safari hand-off. Unsigned dev IPAs cannot
 * be installed in-app, so "install" opens the GitHub release page where the
 * user downloads the IPA and sideloads it (AltStore / Sideloadly / Xcode). */

actual suspend fun httpGetString(url: String): String? = withContext(Dispatchers.Default) {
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
        UIApplication.sharedApplication.openURL(nsUrl)
    }
}
