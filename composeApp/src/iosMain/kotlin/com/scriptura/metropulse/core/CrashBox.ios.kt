package com.scriptura.metropulse.core

import platform.Foundation.NSUserDefaults
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.setUnhandledExceptionHook

/* iOS crash black box backed by NSUserDefaults (survives process death when
 * synchronized before the abort). The Swift shell (iosApp/Source/CrashBox.swift)
 * captures ObjC NSExceptions, POSIX signal deaths, a 1 Hz heartbeat
 * (uptime + jetsam headroom) and the lifecycle stage; this side captures
 * uncaught Kotlin exceptions. collect() assembles the forensic verdict. */

private const val KEY_CRASH_KOTLIN = "mp_crash_kotlin"
private const val KEY_CRASH_OBJC = "mp_crash_objc"
private const val KEY_SIG = "mp_sig"
private const val KEY_HB = "mp_hb"
private const val KEY_PREV_STAGE = "mp_prev_stage"

/* Stages written by Swift: "boot" (process started), "active" (foreground),
 * "suspended" (clean background). "compose" is written here when the first
 * composition runs, "ota-done" when the launch coroutine finished. The
 * framework-free Kotlin entry (KotlinMain.kt) writes "boot-ui" between the
 * UIApplicationMain bootstrap and the first composition. A leftover
 * foreground stage with no crash keys means the process died without leaving
 * an app-level exception trace. */
private val FOREGROUND_STAGES = setOf("boot", "boot-ui", "compose", "active", "ota-start", "ota-done")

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
            // hook unsupported on this runtime — the Swift side still covers ObjC + signals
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
        val sig = d.stringForKey(KEY_SIG)
        val hb = d.stringForKey(KEY_HB)
        val prevStage = d.stringForKey(KEY_PREV_STAGE)
        val ver = d.stringForKey("mp_ver") ?: "?"

        if (kt != null || objc != null || sig != null) {
            return@runCatching buildString {
                append("CRASH REPORT — captured from the previous run\n")
                append("(app v$ver — the exception/signal below killed the app)\n")
                append("──────────────────────────────\n")
                if (sig != null) {
                    append("Native signal death: ").append(sig.trim())
                    append("\n→ the app binary itself faulted (Metal/Skia or native code)")
                    append(" — the heartbeat line shows how far it got.\n\n")
                }
                if (hb != null) append("Last heartbeat: ").append(hb).append("\n")
                if (kt != null) append(kt).append("\n\n")
                if (objc != null) append("ObjC NSException:\n").append(objc)
            }
        }
        /* No exception and no signal captured, but the previous run never
         * reached a clean background state: the process was terminated by the
         * system while in the foreground. With the heartbeat we can say how
         * long it survived and what memory headroom it had:
         *  - tiny uptime + healthy avail  → external kill (signature/profile
         *    enforcement — a re-sign with broken page hashes passes launch
         *    validation and dies when later code pages first execute)
         *  - shrinking avail over seconds → memory kill (jetsam) */
        if (prevStage != null && prevStage in FOREGROUND_STAGES) {
            return@runCatching buildString {
                append("NO app-level exception or signal was captured.\n\n")
                append("App version tested: v$ver\n\n")
                append("The previous run was killed externally while the app was in the foreground")
                append(" (last stage: ").append(prevStage).append(").\n\n")
                if (hb != null) append("Last heartbeat: ").append(hb).append("\n\n")
                append("A silent kill (no exception, no signal) comes from outside the\n")
                append("Kotlin/ObjC runtime. Most common causes, in order:\n")
                append("1. The re-signing produced a broken code signature — launch\n")
                append("   validation passes, the UI appears, and the system kills the\n")
                append("   process when later code pages first execute. On-device\n")
                append("   signers (ESign/SideStore class) are known to corrupt LARGE\n")
                append("   binaries. Re-sign again, try the OTHER IPA variant from the\n")
                append("   release (-unsigned first, then -adhoc), or sign on a PC with\n")
                append("   Sideloadly / AltStore.\n")
                append("2. Provisioning profile / certificate expired or revoked —\n")
                append("   re-sign with a fresh profile; check Settings > General >\n")
                append("   VPN & Device Management for the certificate state.\n")
                append("3. Memory kill — only if avail=MB is small and shrinking.\n\n")
                append("Definitive evidence: Settings > Privacy & Security >\n")
                append("Analytics & Improvements > Analytics Data — open the newest\n")
                append("MetroPulse-….ips file and share its TERMINATION REASON line.\n")
            }
        }
        null
    }.getOrNull()

    actual fun clear() {
        runCatching {
            val d = NSUserDefaults.standardUserDefaults
            d.removeObjectForKey(KEY_CRASH_KOTLIN)
            d.removeObjectForKey(KEY_CRASH_OBJC)
            d.removeObjectForKey(KEY_SIG)
            d.removeObjectForKey(KEY_HB)
            d.setObject("suspended", KEY_PREV_STAGE) // consumed — no repeat banner
            d.synchronize()
        }
    }
}
