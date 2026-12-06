package com.scriptura.metropulse.core

import platform.Foundation.NSUserDefaults
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.setUnhandledExceptionHook

/* iOS crash black box backed by NSUserDefaults (survives process death when
 * synchronized before the abort). The Swift shell (iosApp/Source/CrashBox.swift)
 * captures ObjC NSExceptions and tracks the lifecycle stage; this side captures
 * uncaught Kotlin exceptions. collect() assembles the forensic verdict. */

private const val KEY_CRASH_KOTLIN = "mp_crash_kotlin"
private const val KEY_CRASH_OBJC = "mp_crash_objc"
private const val KEY_PREV_STAGE = "mp_prev_stage"

/* Stages written by Swift: "boot" (process started), "active" (foreground),
 * "suspended" (clean background). "compose" is written here when the first
 * composition runs. A leftover foreground stage with no crash keys means the
 * process died without any app-level exception — an external termination. */
private val FOREGROUND_STAGES = setOf("boot", "compose", "active")

@OptIn(ExperimentalNativeApi::class)
actual object CrashBox {

    actual fun install() {
        /* Uncaught Kotlin exceptions print and abort the process; this hook is
         * the only chance to persist the stack before death. It runs instead
         * of the default termination path, so persist FIRST, synchronously. */
        try {
            setUnhandledExceptionHook { t ->
                val text = buildString {
                    append("Uncaught Kotlin exception: ")
                    append(t::class.simpleName ?: "Throwable")
                    append("\nmessage: ")
                    append(t.message ?: "(none)")
                    append("\n")
                    append(t.stackTraceToString())
                }
                runCatching {
                    NSUserDefaults.standardUserDefaults.setObject(text, KEY_CRASH_KOTLIN)
                    NSUserDefaults.standardUserDefaults.synchronize()
                }
            }
        } catch (_: Throwable) {
            // hook unsupported on this runtime — the Swift side still covers ObjC
        }
    }

    actual fun markStage(stage: String) {
        runCatching {
            NSUserDefaults.standardUserDefaults.setObject(stage, "mp_stage")
            NSUserDefaults.standardUserDefaults.synchronize()
        }
    }

    actual fun collect(): String? = runCatching {
        val d = NSUserDefaults.standardUserDefaults
        val kt = d.stringForKey(KEY_CRASH_KOTLIN)
        val objc = d.stringForKey(KEY_CRASH_OBJC)
        val prevStage = d.stringForKey(KEY_PREV_STAGE)

        if (kt != null || objc != null) {
            return@runCatching buildString {
                append("CRASH REPORT — captured from the previous run\n")
                append("(the app-level exception below killed the app)\n")
                append("──────────────────────────────\n")
                if (kt != null) append(kt).append("\n\n")
                if (objc != null) append("ObjC NSException:\n").append(objc)
            }
        }
        /* No exception captured, but the previous run never reached a clean
         * background state: the process was terminated by the system while
         * in the foreground. Nothing in app code can cause a death without
         * leaving one of the two crash traces above — so this verdict points
         * at the install environment (signature/profile validation, watchdog
         * or jetsam), not at the app. */
        if (prevStage != null && prevStage in FOREGROUND_STAGES) {
            return@runCatching buildString {
                append("NO app-level exception was captured.\n\n")
                append("The previous run was killed externally while the app was in the foreground")
                append(" (last stage: ").append(prevStage).append(").\n\n")
                append("This pattern means the termination came from OUTSIDE the app: ")
                append("expired or revoked provisioning profile / enterprise certificate, ")
                append("signature validation, or a system watchdog/memory kill — ")
                append("NOT from app code. Re-sign with a valid, non-revoked profile ")
                append("(check Settings > General > VPN & Device Management for the ")
                append("certificate state) and try again.")
            }
        }
        null
    }.getOrNull()

    actual fun clear() {
        runCatching {
            val d = NSUserDefaults.standardUserDefaults
            d.removeObjectForKey(KEY_CRASH_KOTLIN)
            d.removeObjectForKey(KEY_CRASH_OBJC)
            d.setObject("suspended", KEY_PREV_STAGE) // consumed — no repeat banner
            d.synchronize()
        }
    }
}
