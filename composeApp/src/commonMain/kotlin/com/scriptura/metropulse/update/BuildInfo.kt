package com.scriptura.metropulse.update

/* Build fingerprint used by the in-app OTA updater. CI overwrites BUILD_ID
 * with dev-<run_number>-<short_sha> before compiling; locally built binaries
 * stay "local". Two different IDs = an update is available. */
object BuildInfo {
    const val VERSION_NAME = "1.0.0"
    const val BUILD_ID = "local"
}
