package com.scriptura.metropulse

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/* iOS entry point — hosts the shared Compose UI. The static Kotlin framework
 * exposes this via MainViewControllerKt.MainViewController(); the Swift app embeds it. */
fun MainViewController(): UIViewController = ComposeUIViewController { App() }
