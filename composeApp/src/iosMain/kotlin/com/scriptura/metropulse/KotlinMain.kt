@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.scriptura.metropulse

import com.scriptura.metropulse.core.CrashBox
import com.scriptura.metropulse.core.epochMillis
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.cstr
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.toCValues
import platform.Foundation.NSBundle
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
import kotlin.time.TimeSource
import platform.posix.usleep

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
 * IPA (crash black box install, stage markers, heartbeat). */

/* Strong process-lifetime reference. UIApplication.delegate is
 * unsafe_unretained and the window must outlive didFinishLaunching, so the
 * window is retained by the delegate's UIApplicationDelegateProtocol window
 * property AND by the Kotlin delegate singleton UIApplicationMain creates.
 * The heartbeat worker is started EXPLICITLY from main() only AFTER the
 * forensic rotation below — so its first tick can never overwrite the
 * previous run's last heartbeat before it is rotated into mp_hb_prev. */
private var heartbeatWorker: Worker? = null

private fun startHeartbeat() {
    heartbeatWorker = Worker.start().apply {
        executeAfter(0L) {
            /* Session uptime from kotlin.time.TimeSource.Monotonic — NOT
             * NSProcessInfo.systemUptime, which measures since the PHONE
             * booted and made every forensic verdict unreadable
             * ("t=41231s" was device uptime, not the session's). */
            val startMark = TimeSource.Monotonic.markNow()
            while (true) {
                try {
                    val tMs = startMark.elapsedNow().inWholeMilliseconds
                    // mirror the live stage (written by this entry, the Swift
                    // shell, or the OTA coroutine) into the heartbeat record,
                    // same as the Swift shell does on the standard IPA
                    val stage = NSUserDefaults.standardUserDefaults.stringForKey("mp_stage") ?: "boot"
                    NSUserDefaults.standardUserDefaults.setObject(
                        "t=${tMs}ms stage=$stage", "mp_hb"
                    )
                    NSUserDefaults.standardUserDefaults.synchronize()
                } catch (_: Throwable) {
                    // never let the heartbeat kill the app
                }
                // v3 cadence — 4 Hz like the Swift shell: a 1 s kill window is
                // sampled 4x, so the verdict shows the last-alive instant.
                usleep(250_000u)
            }
        }
    }
}

fun main() {
    // Crash black box FIRST — before anything can throw (same order the Swift
    // shell uses on the standard IPA).
    CrashBox.install()

    val d = NSUserDefaults.standardUserDefaults
    // Rotate the previous run's forensic evidence BEFORE this run's heartbeat
    // starts: stage → mp_prev_stage, last heartbeat → mp_hb_prev, stage
    // timeline → mp_hist_prev. collect() reads the rotated slots, so the
    // verdict always describes the run that actually died — never this run's
    // first ticks.
    d.objectForKey("mp_stage")?.let { prev -> d.setObject(prev, forKey = "mp_prev_stage") }
    d.stringForKey("mp_hb")?.let { prev -> d.setObject(prev, forKey = "mp_hb_prev") }
    d.stringForKey("mp_hist")?.let { prev -> d.setObject(prev, forKey = "mp_hist_prev") }
    d.removeObjectForKey("mp_hist")
    // Time base for the stage timeline — Swift install() writes the same key
    // on the standard IPA; every stage entry is a delta from this instant.
    // epochMillis() is the proven cinterop helper (Platform.ios.kt) — the
    // inline NSDate().timeIntervalSince1970 form does not resolve without
    // the non-obvious extension-property import and broke the macOS CI build.
    d.setObject(epochMillis().toDouble(), forKey = "mp_t0")
    // Stamp the build version so every forensic verdict names the exact IPA.
    (NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String)
        ?.let { ver -> d.setObject(ver, forKey = "mp_ver") }
    CrashBox.markStage("boot")

    // 4 Hz process-uptime heartbeat with live stage mirror (same cadence as
    // the Swift shell on the standard IPA).
    startHeartbeat()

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
