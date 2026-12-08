package com.scriptura.metropulse

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.scriptura.metropulse.maps.MapLocationProvider

/* MainActivity — requests the display's highest refresh mode first, so the UI
 * runs at up to 144 Hz (Compose renders per Choreographer = display rate).
 *
 * Microphone permission is asked exactly ONCE per install: the request fires
 * only when the permission is not granted AND we have never asked before
 * (recorded in prefs, which a reinstall or "clear data" resets). After a
 * grant the system remembers it and we never prompt again; after a denial the
 * tuner shows its settings hint instead of re-prompting. */
class MainActivity : ComponentActivity() {

    private val micPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* one ask per install — no follow-up prompts */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestHighestRefreshRate()
        maybeAskForMicrophoneOnce()

        setContent {
            Surface(Modifier.fillMaxSize(), color = Color(0xFF171923)) {
                App()
            }
        }
    }

    /** Ask for RECORD_AUDIO once per install; never re-prompt afterwards. */
    private fun maybeAskForMicrophoneOnce() {
        val alreadyGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (alreadyGranted) return
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_MIC_ASKED, false)) return
        prefs.edit().putBoolean(KEY_MIC_ASKED, true).apply()
        micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    /** pick the display mode with the highest refresh rate (60/90/120/144 Hz) */
    private fun requestHighestRefreshRate() {
        try {
            val display: Display? = if (android.os.Build.VERSION.SDK_INT >= 30) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            }
            val best = display?.supportedModes?.maxByOrNull { it.refreshRate } ?: return
            window.attributes = window.attributes.apply {
                preferredDisplayModeId = best.modeId
                @Suppress("DEPRECATION")
                preferredRefreshRate = best.refreshRate
            }
        } catch (_: Exception) {
            // devices without mode switching simply run at their default rate
        }
    }

    /* Maps "My Location" + voice navigation use the classic
     * requestPermissions path (fired from the Maps screen on demand); the
     * result is forwarded to the pending MapLocationProvider callbacks. */
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == MapLocationProvider.PERMISSION_REQUEST_CODE) {
            MapLocationProvider.dispatchPermissionResult(
                grantResults.isNotEmpty() &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED,
            )
        }
    }

    private companion object {
        const val PREFS = "metropulse_prefs"
        const val KEY_MIC_ASKED = "mic_permission_asked"
    }
}
