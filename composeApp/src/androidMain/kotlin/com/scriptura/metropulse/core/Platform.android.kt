package com.scriptura.metropulse.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import com.scriptura.metropulse.AppContext

actual fun epochMillis(): Long = System.currentTimeMillis()

/** Settings → Always On Display: FLAG_KEEP_SCREEN_ON on the current activity
 *  window (the flag only keeps the screen on while the window is visible, so
 *  it is safe to leave set). */
actual fun setKeepScreenAwake(awake: Boolean) {
    try {
        val ctx = AppContext.get()
        val activity = when (ctx) {
            is android.app.Activity -> ctx
            else -> AppContext.activity()
        } ?: return
        if (awake) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    } catch (_: Exception) {
    }
}

/** Opens this app's page in the Android system settings, where the
 *  microphone toggle lives. */
actual fun openAppSettings() {
    val ctx = AppContext.get()
    try {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", ctx.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: Exception) {
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
        }
    }
}
