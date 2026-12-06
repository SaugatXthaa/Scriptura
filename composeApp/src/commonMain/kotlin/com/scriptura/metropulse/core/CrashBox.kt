package com.scriptura.metropulse.core

/* In-app crash black box — the device-only iOS crash discriminator.
 *
 * The iOS app dies instantly after the home screen on the user's device,
 * while the CI simulator (diagnose-ios.yml) survives 45 s on the same code.
 * Static analysis of the released binary rules out version-sensitive symbol
 * traps, and the whole startup path is audited — so the two remaining
 * possibilities are (a) an app-level exception that only fires on-device, or
 * (b) the PROCESS being terminated externally (expired/revoked provisioning
 * profile validation, watchdog, memory kill). This black box tells them
 * apart with hard evidence captured on the user's own device:
 *
 *   - ObjC NSExceptions are captured by the Swift side (uncatchable in Kotlin)
 *     and persisted under "mp_crash_objc".
 *   - Uncaught Kotlin exceptions are captured by a native hook and persisted
 *     under "mp_crash_kotlin".
 *   - [collect] returns a report: either the captured crash, or — when a run
 *     died in the foreground with NO captured exception — a definitive
 *     "terminated externally" verdict pointing at the signing environment.
 *   - The report is shown once at the next launch and cleared on dismiss.
 *
 * Android is unaffected: the actual is a no-op (null report, ever). */

expect object CrashBox {
    /** Installs platform crash capture. Call once before any UI is created. */
    fun install()

    /** Marks a startup stage (boot/compose/...) for external-kill forensics. */
    fun markStage(stage: String)

    /** Report text from the previous run, or null when nothing to report. */
    fun collect(): String?

    /** Clears the stored report (called when the user dismisses it). */
    fun clear()
}
