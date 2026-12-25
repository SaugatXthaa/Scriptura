@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.scriptura.metropulse.ota

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.writeToFile

/* MetroPulse In-App OTA — iOS storage + HTTP engine.
 *
 * Sideload & LiveContainer safe: the bundle lives STRICTLY inside
 * NSDocumentDirectory (resolved per-app through NSFileManager, so each app
 * sandbox / LiveContainer guest reads its own copy) and the version integer
 * lives in NSUserDefaults.standardUserDefaults — both survive across
 * launches and across LiveContainer guest sessions.
 *
 * Crash-safe: the write is the app's proven atomic pattern — the UTF-8
 * encoded data is written with NSData.writeToFile(atomically = true), where
 * iOS stages the data in an auxiliary file and renames it into place, so an
 * interrupted download can never corrupt the active bundle. Every read is
 * failure-soft (null/0) and falls back to the embedded bundle.
 *
 * Every Foundation call below mirrors the EXACT patterns already shipping
 * in this codebase (core/FileCache.ios.kt, core/CrashBox.ios.kt,
 * KotlinMain.kt) — no unproven interop surface. */

@OptIn(ExperimentalForeignApi::class)
actual object OtaStorage {
    private const val BUNDLE_FILE_NAME = "ota_active_bundle.json"
    private const val KEY_SAVED_VERSION = "metropulse.ota.saved_version"

    private fun documentsDirectoryPath(): String? = runCatching {
        NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
            .firstOrNull() as? String
    }.getOrNull()

    private fun bundlePath(): String? =
        documentsDirectoryPath()?.trimEnd('/') + "/" + BUNDLE_FILE_NAME

    actual fun readCachedBundle(): String? = runCatching {
        val path = bundlePath() ?: return null
        if (NSFileManager.defaultManager.fileExistsAtPath(path)) {
            val data = NSData.create(contentsOfFile = path) ?: return null
            NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
        } else {
            null
        }
    }.getOrNull()

    /** Atomic UTF-8 write: `atomically = true` makes iOS write the data to
     *  an auxiliary file first and rename it over the target, so the active
     *  bundle on disk is never a partial file. */
    actual fun writeCachedBundleAtomic(json: String): Boolean = runCatching {
        val path = bundlePath() ?: return false
        NSString.create(string = json)
            .dataUsingEncoding(NSUTF8StringEncoding)
            ?.writeToFile(path, atomically = true)
            ?: false
    }.getOrDefault(false)

    actual fun readSavedVersion(): Int = runCatching {
        NSUserDefaults.standardUserDefaults
            .stringForKey(KEY_SAVED_VERSION)?.toIntOrNull() ?: 0
    }.getOrDefault(0)

    actual fun writeSavedVersion(version: Int) {
        runCatching {
            // setObject(String) — the same interop shape KotlinMain.kt already
            // ships for its heartbeat/stage records (setObject(value, "key")).
            NSUserDefaults.standardUserDefaults.setObject(version.toString(), KEY_SAVED_VERSION)
        }
    }

    actual fun clearCache() {
        runCatching {
            bundlePath()?.let { NSFileManager.defaultManager.removeItemAtPath(it, null) }
        }
        runCatching {
            NSUserDefaults.standardUserDefaults.removeObjectForKey(KEY_SAVED_VERSION)
        }
    }
}

internal actual fun otaHttpClientEngine(): HttpClientEngine = Darwin.create { }
