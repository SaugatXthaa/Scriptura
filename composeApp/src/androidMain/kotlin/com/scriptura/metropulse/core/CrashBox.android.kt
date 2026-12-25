package com.scriptura.metropulse.core

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import com.scriptura.metropulse.AppContext
import com.scriptura.metropulse.update.BuildInfo
import java.io.PrintWriter
import java.io.StringWriter

/* Android crash black box — the counterpart of the iOS one (CrashBox.ios.kt +
 * the Swift shell). Until v1.48.0 this actual was a no-op: an Android death
 * left NO in-app evidence at all, so "it crashes after playing the chords
 * sounds" could never be checked against facts. Now every death class is
 * captured and assembled into the same DIAGNOSTIC REPORT dialog:
 *
 *   - Uncaught Kotlin/Java exceptions → persisted SYNCHRONOUSLY in the
 *     handler (before the process dies), then chained to the previous
 *     handler so the system still records the crash normally.
 *   - Native signal deaths (SIGSEGV/SIGABRT from native code — audio, Skia)
 *     → recovered from ApplicationExitInfo (REASON_SIGNALED / REASON_CRASH
 *     + description) on the next launch, API 30+.
 *   - ANR (main-thread hang, the "app froze then died" class) →
 *     ApplicationExitInfo REASON_ANR.
 *   - External kills (LMK / system) → REASON_SIGNALED(SIGKILL)/
 *     REASON_LOW_MEMORY with the 1 Hz heartbeat's memory figure ruling
 *     memory in or out, exactly like the iOS report.
 *
 * Heartbeat: "t=<uptime>ms avail=<MB>MB stage=<fg|bg>" written once a
 * second on a background HandlerThread; rotated into *_prev keys at install
 * so collect() always describes the run that died. Stage history mirrors
 * the iOS timeline ("compose@+92ms ui-ready@+207ms …"). */

private const val PREFS = "metropulse_crashbox"
private const val KEY_CRASH = "mp_crash_kotlin"
private const val KEY_NAT = "mp_crash_native"
private const val KEY_HB = "mp_hb"
private const val KEY_HB_PREV = "mp_hb_prev"
private const val KEY_STAGE = "mp_stage"
private const val KEY_PREV_STAGE = "mp_prev_stage"
private const val KEY_HIST = "mp_hist"
private const val KEY_HIST_PREV = "mp_hist_prev"
private const val KEY_VER = "mp_ver"

private val FOREGROUND_STAGES = setOf("boot", "compose", "active", "ui-ready", "ota-start", "ota-net", "ota-recv", "ota-parse", "ota-parsed", "ota-done")

/* (reason, description) of the most recent process death — the API-30
 * ApplicationExitInfo type is NEVER named in a signature or a non-guarded
 * body, so nothing on a minSdk-24 device can fail class verification. */
private data class ExitRecord(val reason: Int, val description: String?)

actual object CrashBox {

    private val bootMarkMs = SystemClock.elapsedRealtime()

    @Volatile
    private var currentStage: String = "boot"

    private var hbThread: HandlerThread? = null

    actual fun install() {
        val ctx = runCatching { AppContext.get() }.getOrNull() ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        // rotate: the keys this run writes describe THIS run; the *_prev keys
        // frozen here always describe the run that actually died
        val prevStage = prefs.getString(KEY_STAGE, null)
        prefs.edit()
            .putString(KEY_HB_PREV, prefs.getString(KEY_HB, null))
            .putString(KEY_HIST_PREV, prefs.getString(KEY_HIST, null))
            .putString(KEY_PREV_STAGE, prevStage)
            .putLong("mp_t0", System.currentTimeMillis())
            .putString(KEY_VER, BuildInfo.VERSION_NAME)
            .commit()

        // 1 Hz heartbeat on its own thread — uptime + memory headroom + fg/bg,
        // the same figures the iOS Swift shell records
        val thread = HandlerThread("metropulse-crashbox").apply { start() }
        hbThread = thread
        val hb = Handler(thread.looper)
        val tick = object : Runnable {
            override fun run() {
                runCatching {
                    val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                    val mb = am?.let {
                        val mi = ActivityManager.MemoryInfo()
                        it.getMemoryInfo(mi)
                        (mi.availMem / 1048576L).coerceAtLeast(0)
                    } ?: -1L
                    val fg = AppContext.activity() != null
                    prefs.edit()
                        .putString(
                            KEY_HB,
                            "t=${SystemClock.elapsedRealtime() - bootMarkMs}ms avail=${mb}MB stage=${if (fg) "fg" else "bg"}",
                        )
                        .putString(KEY_STAGE, currentStage)
                        .commit()
                }
                hb.postDelayed(this, 1000)
            }
        }
        hb.postDelayed(tick, 1000)

        // uncaught Kotlin/Java exceptions: persist FIRST, synchronously, then
        // chain to the previous handler so the platform still handles the crash
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                prefs.edit()
                    .putString(
                        KEY_CRASH,
                        buildString {
                            append("Uncaught exception on thread ").append(t?.name ?: "?")
                            append("\n").append(sw.toString())
                        },
                    )
                    .putString(KEY_STAGE, currentStage)
                    .commit()
            }
            previous?.uncaughtException(t, e)
        }
    }

    actual fun markStage(stage: String) {
        currentStage = stage
        runCatching {
            val ctx = AppContext.get()
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val cur = prefs.getString(KEY_HIST, null)
                ?.split(" ")?.filter { it.isNotBlank() }?.toMutableList()
                ?: mutableListOf()
            cur.add("$stage@+${SystemClock.elapsedRealtime() - bootMarkMs}ms")
            while (cur.size > 32) cur.removeAt(0)
            prefs.edit()
                .putString(KEY_STAGE, stage)
                .putString(KEY_HIST, cur.joinToString(" "))
                .commit()
        }
    }

    actual fun collect(): String? = runCatching { assembleReport() }.getOrNull()

    /* Reads the persisted evidence for the PREVIOUS run and builds the report.
     * Priority: captured exception > ANR > native signal > external kill.
     * Clean/user exits return null — no banner, ever. */
    private fun assembleReport(): String? {
        val ctx = AppContext.get()
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val crash = prefs.getString(KEY_CRASH, null)
        val hb = prefs.getString(KEY_HB_PREV, null) ?: prefs.getString(KEY_HB, null)
        val prevStage = prefs.getString(KEY_PREV_STAGE, null)
        val hist = prefs.getString(KEY_HIST_PREV, null) ?: prefs.getString(KEY_HIST, null)
        val ver = prefs.getString(KEY_VER, null) ?: BuildInfo.VERSION_NAME

        val exit = latestExitInfo(ctx)

        /* A persisted uncaught exception is definitive — the previous run
         * crashed in Kotlin/Java code. Show the stack + the exit record. */
        if (crash != null) {
            return buildString {
                append("CRASH REPORT — captured from the previous run\n")
                append("(app v$ver — the exception below killed the app)\n")
                append("──────────────────────────────\n")
                if (hb != null) {
                    append("Last heartbeat: ").append(hb).append("\n")
                }
                if (hist != null) {
                    append("Stage timeline: ").append(hist).append("\n")
                }
                exit?.description?.let { append("System exit record: ").append(it).append("\n") }
                append("\n").append(crash.trim())
            }
        }

        if (exit != null) {
            val desc = exit.description ?: ""
            val lower = desc.lowercase()
            return when (exit.reason) {
                ApplicationExitInfo.REASON_ANR -> buildString {
                    append("ANR REPORT — the previous run FROZE, then Android closed it\n")
                    append("(app v$ver)\n")
                    append("──────────────────────────────\n")
                    append("The MAIN THREAD stopped responding for over 5 seconds and\n")
                    append("the system displayed/killed the app. Audio and rendering run\n")
                    append("on background threads here — if this follows a chord strum,\n")
                    append("the report below shows the exact instant of the last alive\n")
                    append("heartbeat, which discriminates a hang from a kill.\n\n")
                    if (hb != null) {
                        append("Last heartbeat: ").append(hb).append("\n")
                    }
                    if (hist != null) {
                        append("Stage timeline: ").append(hist).append("\n")
                    }
                    if (desc.isNotBlank()) append("System record: ").append(desc).append("\n")
                }

                ApplicationExitInfo.REASON_CRASH,
                ApplicationExitInfo.REASON_CRASH_NATIVE,
                ApplicationExitInfo.REASON_INITIALIZATION_FAILURE,
                -> buildString {
                    append("CRASH REPORT — captured from the previous run\n")
                    append("(app v$ver — a native/runtime fault killed the app)\n")
                    append("──────────────────────────────\n")
                    if (hb != null) append("Last heartbeat: ").append(hb).append("\n")
                    if (hist != null) append("Stage timeline: ").append(hist).append("\n")
                    if (desc.isNotBlank()) append("System exit record: ").append(desc).append("\n")
                    append("\nThe app-level handler captured no Kotlin exception — this\n")
                    append("was a NATIVE fault (runtime/audio/render code). Share this\n")
                    append("report together with the strum that preceded it.\n")
                }

                ApplicationExitInfo.REASON_SIGNALED -> {
                    if (lower.contains("sigsegv") || lower.contains("sigabort") ||
                        lower.contains("sigabrt") || lower.contains("sigbus") ||
                        lower.contains("sigill") || lower.contains("tombstone")
                    ) {
                        buildString {
                            append("CRASH REPORT — native signal death\n")
                            append("(app v$ver)\n")
                            append("──────────────────────────────\n")
                            append("System exit record: ").append(desc).append("\n")
                            if (hb != null) append("Last heartbeat: ").append(hb).append("\n")
                            if (hist != null) append("Stage timeline: ").append(hist).append("\n")
                        }
                    } else {
                        externalKillReport(ver, hb, prevStage, hist, exit.description)
                    }
                }

                ApplicationExitInfo.REASON_LOW_MEMORY -> buildString {
                    append("MEMORY REPORT — Android reclaimed the previous run\n")
                    append("(app v$ver)\n")
                    append("──────────────────────────────\n")
                    if (hb != null) append("Last heartbeat: ").append(hb).append("\n")
                    append("System exit record: ").append(desc).append("\n")
                    append("\nClose background apps; this is a device memory state,\n")
                    append("not an app fault.\n")
                }

                ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
                ApplicationExitInfo.REASON_DEPENDENCY_DIED,
                -> buildString {
                    append("SYSTEM KILL — Android stopped the previous run\n")
                    append("(app v$ver — system policy, not an app fault)\n")
                    append("──────────────────────────────\n")
                    if (hb != null) append("Last heartbeat: ").append(hb).append("\n")
                    if (hist != null) append("Stage timeline: ").append(hist).append("\n")
                    if (desc.isNotBlank()) append("System exit record: ").append(desc).append("\n")
                }

                ApplicationExitInfo.REASON_EXIT_SELF,
                ApplicationExitInfo.REASON_USER_REQUESTED,
                ApplicationExitInfo.REASON_USER_STOPPED,
                ApplicationExitInfo.REASON_FREEZER,
                ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE,
                ApplicationExitInfo.REASON_PACKAGE_UPDATED,
                ApplicationExitInfo.REASON_PERMISSION_CHANGE,
                ApplicationExitInfo.REASON_UNKNOWN,
                ApplicationExitInfo.REASON_OTHER,
                -> null // normal / user-driven / system housekeeping exits
                else -> null
            }
        }

        /* No exit record readable (API < 30, or the record rolled off) and no
         * captured exception: fall back to the same discriminator the iOS box
         * uses — a silent foreground death with healthy memory is an external
         * kill; anything else stays quiet. */
        if (prevStage != null && prevStage in FOREGROUND_STAGES && hb != null) {
            val availMb = Regex("avail=(-?\\d+)MB").find(hb)?.groupValues?.get(1)?.toLongOrNull()
            if (availMb != null && availMb >= 800) {
                return externalKillReport(ver, hb, prevStage, hist, null)
            }
        }
        return null
    }

    /* External kill (system/LMK/user swiped the FOREGROUND app away with
     * unusual force): memory verdict from the last heartbeat, no app fault
     * implied, no scary crash wording. */
    private fun externalKillReport(
        ver: String,
        hb: String?,
        prevStage: String?,
        hist: String?,
        exitDesc: String?,
    ): String = buildString {
        append("NO app-level exception was captured for the previous run.\n\n")
        append("VERDICT: the process was terminated from OUTSIDE while in the\n")
        append("foreground — the app code did not fault (app v$ver).\n\n")
        if (hb != null) {
            append("Last heartbeat: ").append(hb).append("\n")
            val availMb = Regex("avail=(-?\\d+)MB").find(hb)?.groupValues?.get(1)?.toLongOrNull()
            when {
                availMb == null -> {}
                availMb >= 800 -> append("Memory verdict: RULED OUT — ${availMb}MB was still free at the last-alive instant; not a memory kill.\n")
                availMb >= 200 -> append("Memory verdict: unclear — ${availMb}MB free at the last-alive instant.\n")
                else -> append("Memory verdict: LIKELY — only ${availMb}MB was left; the system reclaimed the app.\n")
            }
        }
        if (prevStage != null) {
            append("Last stage: ").append(prevStage).append("\n")
        }
        if (hist != null) {
            append("\nStage timeline: ").append(hist).append("\n")
        }
        exitDesc?.let {
            if (it.isNotBlank()) append("\nSystem exit record: ").append(it).append("\n")
        }
    }

    /* Most recent death record of THIS app (API 30+). Returns null on older
     * devices or when no record exists yet (first launch after install). */
    private fun latestExitInfo(ctx: Context): ExitRecord? {
        if (Build.VERSION.SDK_INT < 30) return null
        return runCatching {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return@runCatching null
            val record = am.getHistoricalProcessExitReasons(ctx.packageName, 0, 3).firstOrNull()
                ?: return@runCatching null
            ExitRecord(record.reason, record.description)
        }.getOrNull()
    }

    actual fun clear() {
        runCatching {
            val ctx = AppContext.get()
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs.edit()
                .remove(KEY_CRASH)
                .remove(KEY_NAT)
                .remove(KEY_HB)
                .remove(KEY_HB_PREV)
                .remove(KEY_HIST)
                .remove(KEY_HIST_PREV)
                .putString(KEY_PREV_STAGE, "suspended")
                .commit()
        }
    }
}
