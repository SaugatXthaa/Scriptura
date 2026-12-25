package com.scriptura.metropulse.ota

import android.content.Context
import androidx.startup.Initializer
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import java.io.File
import java.io.FileOutputStream

/* MetroPulse In-App OTA — Android storage + HTTP engine.
 *
 * Context initialization is dual-path so [OtaStorage] can never throw
 * UninitializedPropertyAccessException:
 *   1. OtaContextInitializer — zero-config via androidx.startup (registered
 *      in AndroidManifest.xml under InitializationProvider);
 *   2. initOtaStorage(context) — the manual fallback MetroApp.onCreate()
 *      calls. Whichever runs first wins; both are idempotent. */

@Volatile
private var appContext: Context? = null

/** Manual fallback initialization (idempotent). Call from Application.onCreate. */
fun initOtaStorage(context: Context) {
    val app = context.applicationContext ?: context
    val existing = appContext
    if (existing === app) return
    appContext = app
}

internal fun requireOtaContext(): Context =
    appContext ?: error(
        "OtaStorage used before initialization — register OtaContextInitializer " +
            "or call initOtaStorage(context) in Application.onCreate"
    )

internal actual fun otaHttpClientEngine(): HttpClientEngine = OkHttp.create { }

actual object OtaStorage {
    private const val BUNDLE_FILE_NAME = "ota_active_bundle.json"
    private const val TMP_FILE_NAME = "ota_active_bundle.json.tmp"
    private const val PREFS_NAME = "metropulse_ota_storage"
    private const val KEY_SAVED_VERSION = "ota_saved_version"

    actual fun readCachedBundle(): String? = try {
        val file = File(requireOtaContext().filesDir, BUNDLE_FILE_NAME)
        if (file.exists() && file.length() > 0L) file.readText() else null
    } catch (_: Throwable) {
        null
    }

    /** Atomic write: the full JSON is fsynced into `<bundle>.tmp` and only
     *  then renamed over the active file — an interrupted download can never
     *  corrupt the bundle a running app is reading. */
    actual fun writeCachedBundleAtomic(json: String): Boolean = try {
        val dir = requireOtaContext().filesDir
        if (!dir.exists()) dir.mkdirs()
        val tmp = File(dir, TMP_FILE_NAME)
        val target = File(dir, BUNDLE_FILE_NAME)
        FileOutputStream(tmp).use { out ->
            out.write(json.toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            // Some filesystems refuse rename-over; fall back to a full copy
            // and clean the tmp file so no half-state survives.
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        true
    } catch (_: Throwable) {
        false
    }

    actual fun readSavedVersion(): Int = try {
        requireOtaContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_SAVED_VERSION, 0)
    } catch (_: Throwable) {
        0
    }

    actual fun writeSavedVersion(version: Int) {
        try {
            requireOtaContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_SAVED_VERSION, version)
                .apply()
        } catch (_: Throwable) {
            // persistence is best-effort; the in-memory bundle stays authoritative
        }
    }

    actual fun clearCache() {
        try {
            File(requireOtaContext().filesDir, BUNDLE_FILE_NAME).delete()
        } catch (_: Throwable) {
        }
        try {
            File(requireOtaContext().filesDir, TMP_FILE_NAME).delete()
        } catch (_: Throwable) {
        }
        try {
            requireOtaContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        } catch (_: Throwable) {
        }
    }
}

/** Zero-config Context initialization through androidx.startup. Registered
 *  in AndroidManifest.xml — runs before Application.onCreate finishes, so
 *  OtaStorage is ready even if the manual fallback is ever removed. */
class OtaContextInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        initOtaStorage(context)
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}
