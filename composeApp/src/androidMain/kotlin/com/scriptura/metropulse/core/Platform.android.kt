package com.scriptura.metropulse.core

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.scriptura.metropulse.AppContext

actual fun epochMillis(): Long = System.currentTimeMillis()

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
