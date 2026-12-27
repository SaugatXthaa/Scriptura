package com.scriptura.metropulse.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/* Platform plumbing for in-app OTA updates.
 *
 * Android — downloads the release APK to app storage, verifies its signature
 * against the running app's own signer and hands it to the system installer.
 * iOS — downloads the release IPA INTO the app (no Safari, no GitHub page)
 * and hands the finished file to the sideload tool through the iOS share
 * sheet (AltStore / SideStore register as .ipa handlers; "Save to Files"
 * covers Sideloadly / xtool from a PC). Unsigned dev IPAs cannot install
 * themselves in-app, so the share-sheet hand-off is the real OTA path. */

/** GETs a text resource over HTTPS, or null on failure. [readTimeoutMs]
 *  controls the socket read timeout — multi-MB songbook JSON files need far
 *  more headroom on slow mobile networks than small API calls. */
expect suspend fun httpGetString(url: String, readTimeoutMs: Int): String?

/** POSTs [body] (UTF-8 text, usually JSON) to [url] and returns the response
 *  body text, or null on failure. Used by the tuner's AI agent client
 *  (OpenAI-compatible chat-completions endpoints). */
expect suspend fun httpPostString(
    url: String,
    body: String,
    contentType: String = "application/json",
    bearerToken: String? = null,
    readTimeoutMs: Int = 30_000,
): String?

/**
 * Installs the update.
 * Android — downloads [apkUrl] to app storage and opens the system installer;
 * when it is null the [releaseUrl] page opens in the browser instead.
 * iOS — downloads [ipaUrl] in-app and presents the share sheet with the
 * finished IPA (hand-off to AltStore / SideStore / Files); when it is null
 * the [releaseUrl] page opens in Safari.
 * Returns null on success, or a human-readable error message.
 */
expect suspend fun performUpdateInstall(releaseUrl: String, apkUrl: String?, ipaUrl: String?): String?

/** Opens a URL in the platform browser. */
expect fun openInBrowser(url: String)

/* ── Download feedback shared by both platform installers ──
 * Compose state so the update UI (settings sheet, OTA card) renders live
 * progress without any polling. Written only by the platform actuals from
 * their download loops; [UpdateCenter] resets it around each install. */

/** Fraction (0.0..1.0) of the update package already downloaded, or null
 *  when no download is running (or the server did not report a length). */
var updateDownloadProgress by mutableStateOf<Double?>(null)
    private set

internal fun reportUpdateDownloadProgress(value: Double?) {
    updateDownloadProgress = value
}

/** One-line human hint describing what JUST happened after a successful
 *  install tap (Android: "confirm the system dialog"; iOS: "pick your
 *  sideload tool in the share sheet"). Null when nothing was installed yet. */
var updateInstallHint by mutableStateOf<String?>(null)
    private set

internal fun reportUpdateInstallHint(value: String?) {
    updateInstallHint = value
}
