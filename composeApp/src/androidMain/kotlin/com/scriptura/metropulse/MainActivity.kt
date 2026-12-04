package com.scriptura.metropulse

import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.scriptura.metropulse.ui.App

/* MainActivity — requests the display's highest refresh mode first, so the UI
 * runs at up to 144 Hz (Compose renders per Choreographer = display rate).
 * Mic permission is requested up-front for the tuner. */
class MainActivity : ComponentActivity() {

    private val micPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* tuner shows its own hint if denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestHighestRefreshRate()
        micPermission.launch(android.Manifest.permission.RECORD_AUDIO)

        setContent {
            Surface(Modifier.fillMaxSize(), color = Color(0xFF171923)) {
                App()
            }
        }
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
}
