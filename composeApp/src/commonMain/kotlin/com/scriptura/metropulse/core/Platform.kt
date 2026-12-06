package com.scriptura.metropulse.core

/* Wall-clock epoch milliseconds (needed for the daily-verse rotation).
 * Kept as an expect/actual because commonMain has no clock API. */
expect fun epochMillis(): Long

/** Opens the OS settings page for this app (used when the microphone was
 *  permanently denied — the tuner can then deep-link the user to the toggle). */
expect fun openAppSettings()

/** Keeps the screen awake while reading (Settings → Always On Display).
 *  Android: FLAG_KEEP_SCREEN_ON on the activity window; iOS: idleTimerDisabled. */
expect fun setKeepScreenAwake(awake: Boolean)

/** Day of year (1..366) computed from the UTC epoch — pure Kotlin civil-date
 *  algorithm (Howard Hinnant's civil_from_days), no platform calendar APIs.
 *  All arithmetic in Int: z >= 719468 for any date since 1970, so plain
 *  division is equivalent to floor division here. */
fun dayOfYearUtc(): Int {
    val ms = epochMillis()
    var days = ms / 86_400_000L
    if (ms < 0L && ms % 86_400_000L != 0L) days -= 1L // floor semantics pre-1970
    val z = (days + 719_468L).toInt()
    val era = z / 146_097
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val y = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    val leap = (y % 4 == 0 && y % 100 != 0) || y % 400 == 0
    val cum = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    var doyOfYear = cum[m - 1] + d
    if (m > 2 && leap) doyOfYear += 1
    return doyOfYear
}

/** Weekday index with Sunday = 0 … Saturday = 6 (UTC, pure Kotlin).
 *  Epoch day 0 (1970-01-01) was a Thursday → index 4. */
fun weekdayIndexUtc(): Int {
    val days = epochMillis() / 86_400_000L
    val idx = ((days + 4) % 7).toInt()
    return if (idx < 0) idx + 7 else idx
}

