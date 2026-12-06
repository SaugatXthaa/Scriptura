package com.scriptura.metropulse.core

import platform.Foundation.NSDate
import platform.Foundation.NSURL
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

actual fun epochMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

/** Settings → Always On Display: disable the iOS idle timer while reading. */
actual fun setKeepScreenAwake(awake: Boolean) {
    runCatching {
        dispatch_async(dispatch_get_main_queue()) {
            UIApplication.sharedApplication.idleTimerDisabled = awake
        }
    }
}

/** Opens this app's page in the iOS Settings app (the microphone toggle lives
 *  there once it has been denied at least once). Same main-thread dispatch
 *  pattern as the release-page browser hand-off. */
actual fun openAppSettings() {
    runCatching {
        val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
        dispatch_async(dispatch_get_main_queue()) {
            UIApplication.sharedApplication.openURL(
                url,
                options = emptyMap<Any?, Any?>(),
                completionHandler = null,
            )
        }
    }
}
