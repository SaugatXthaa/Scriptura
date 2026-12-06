package com.scriptura.metropulse

import androidx.compose.ui.window.ComposeUIViewController
import com.scriptura.metropulse.core.CrashBox
import platform.UIKit.UIViewController

/* iOS entry point — hosts the shared Compose UI. The static Kotlin framework
 * exposes this via MainViewControllerKt.MainViewController(); the Swift app embeds it. */
fun MainViewController(): UIViewController {
    // before anything else can throw: persist uncaught Kotlin exceptions to
    // NSUserDefaults (Swift already handles ObjC NSExceptions)
    CrashBox.install()
    return ComposeUIViewController {
        CrashBox.markStage("compose")
        App()
    }
}
