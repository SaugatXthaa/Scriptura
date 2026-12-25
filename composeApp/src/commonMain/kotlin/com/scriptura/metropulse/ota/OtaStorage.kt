package com.scriptura.metropulse.ota

/** Multiplatform atomic storage contract for the OTA channel.
 *
 *  Sideload & LiveContainer safe: on Android the bundle lives in
 *  `Context.filesDir` (the app sandbox) and the version in SharedPreferences;
 *  on iOS the bundle lives strictly inside `NSDocumentDirectory` (resolved
 *  through `NSFileManager`) and the version in `NSUserDefaults` — the exact
 *  locations a sideloaded .ipa and a LiveContainer guest keep across launches.
 *
 *  Atomic & crash-safe: writers must never leave a half-written file in
 *  place of the active bundle (Android: `.tmp` + rename; iOS:
 *  `atomically = true`). Readers must never throw — every failure degrades
 *  to the safe default (null / 0 / false) so a corrupted cache can never
 *  break the app; the caller falls back to the embedded bundle. */
expect object OtaStorage {
    /** The cached OTA bundle JSON, or null when absent/unreadable. */
    fun readCachedBundle(): String?

    /** Atomic write of the full bundle JSON. Returns false when persistence
     *  failed — the caller keeps the previously active bundle. */
    fun writeCachedBundleAtomic(json: String): Boolean

    /** Version of the last successfully persisted bundle (0 = none ever). */
    fun readSavedVersion(): Int

    /** Records the version AFTER a bundle was persisted successfully. */
    fun writeSavedVersion(version: Int)

    /** Clears the cached bundle AND the saved version ("Reset to Built-in"). */
    fun clearCache()
}
