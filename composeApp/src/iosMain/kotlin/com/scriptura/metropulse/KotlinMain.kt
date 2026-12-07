@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.scriptura.metropulse

import com.scriptura.metropulse.core.CrashBox
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.cstr
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.toCValues
import platform.Foundation.NSBundle
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSStringFromClass
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDelegateProtocol
import platform.UIKit.UIApplicationDelegateProtocolMeta
import platform.UIKit.UIApplicationMain
import platform.UIKit.UIResponder
import platform.UIKit.UIResponderMeta
import platform.UIKit.UIScreen
import platform.UIKit.UIWindow
import kotlin.native.concurrent.Worker
import platform.posix.sleep

/* Pure Kotlin/Native iOS entry — drives the FRAMEWORK-FREE single-binary IPA
 * (MetroPulse-<version>-kt.ipa).
 *
 * WHY A SECOND ENTRY POINT EXISTS
 * The standard build compiles a tiny Swift shell that loads the embedded
 * ComposeApp.framework. That embedded ~32 MB framework binary is exactly what
 * on-device re-signing tools (ESign/SideStore class) corrupt: a broken page
 * hash passes launch validation and the process is SIGKILLed when a later
 * code page first executes — the "runs for ~1 s, then killed externally with
 * no exception" signature seen in the v1.9.x diagnostic reports.
 *
 * This entry removes the Swift shell AND the framework from the picture:
 * Gradle links the whole app (Kotlin + Compose + Skia) into ONE Mach-O
 * executable via linkReleaseExecutableIosArm64, and the IPA carries that
 * single binary plus resources — there is no embedded framework for a
 * signing tool to break. No Swift compiler, no Xcode involved.
 *
 * The UIKit bootstrap uses the classic UIApplicationMain lifecycle with the
 * delegate class name, mirroring what the Swift shell does for the standard
 * IPA (crash black box install, stage markers, 1 Hz heartbeat). */

/* Strong process-lifetime references. UIApplication.delegate is
 * unsafe_unretained and the window must outlive didFinishLaunching, so the
 * window is retained by the delegate's UIApplicationDelegateProtocol window
 * property AND by the Kotlin delegate singleton UIApplicationMain creates. */
private val heartbeat = Worker.start().apply {
    executeAfter(0L) {
        while (true) {
            try {
                val up = NSProcessInfo.processInfo.systemUptime
                NSUserDefaults.standardUserDefaults.setObject(
                    "t=${up.toLong()}s stage=alive", "mp_hb"
                )
                NSUserDefaults.standardUserDefaults.synchronize()
            } catch (_: Throwable) {
                // never let the heartbeat kill the app
            }
            sleep(1u)
        }
    }
}

fun main() {
    // Force the heartbeat worker up before anything risky runs.
    heartbeat

    // Crash black box FIRST — before anything can throw (same order the Swift
    // shell uses on the standard IPA).
    CrashBox.install()

    val d = NSUserDefaults.standardUserDefaults
    // Rotate the previous run's stage into the forensic slot — the Swift shell
    // does this on the standard IPA; Kotlin owns the whole lifecycle here.
    d.objectForKey("mp_stage")?.let { prev -> d.setObject(prev, "mp_prev_stage") }
    // Stamp the build version so every forensic verdict names the exact IPA.
    (NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String)
        ?.let { ver -> d.setObject(ver, "mp_ver") }
    CrashBox.markStage("boot")

    // Classic UIApplication lifecycle: UIApplicationMain instantiates
    // MetroAppDelegate and drives didFinishLaunching / didBecomeActive /
    // didEnterBackground. It never returns. (bootstrap mirrors the official
    // JetBrains skiko/KotlinConf UIKit samples.)
    memScoped {
        val argc = 1
        val argv = arrayOf("MetroPulse").map { it.cstr.ptr }.toCValues()
        autoreleasepool {
            UIApplicationMain(
                argc,
                argv,
                null,
                NSStringFromClass(MetroAppDelegate)
            )
        }
    }
}

class MetroAppDelegate : UIResponder, UIApplicationDelegateProtocol {
    companion object : UIResponderMeta(), UIApplicationDelegateProtocolMeta

    @kotlinx.cinterop.ObjCObjectBase.OverrideInit
    constructor() : super()

    /* UIApplicationDelegateProtocol window property — keeps the window alive
     * through the delegate for the whole process lifetime. */
    private var _window: UIWindow? = null
    override fun window() = _window
    override fun setWindow(window: UIWindow?) {
        _window = window
    }

    override fun application(
        application: UIApplication,
        didFinishLaunchingWithOptions: Map<Any?, *>?
    ): Boolean {
        CrashBox.markStage("boot-ui")
        val window = UIWindow(frame = UIScreen.mainScreen.bounds)
        // MainViewController() installs the crash black box, disables the
        // strict plist sanity check (container environments spoof
        // NSBundle.mainBundle) and hosts the shared Compose App() — the
        // exact same entry the Swift shell calls.
        window.rootViewController = MainViewController()
        window.makeKeyAndVisible()
        this.window = window // strong reference — keeps the window alive
        return true
    }

    override fun applicationDidBecomeActive(application: UIApplication) {
        CrashBox.markStage("active")
    }

    override fun applicationDidEnterBackground(application: UIApplication) {
        CrashBox.markStage("suspended")
    }
}
