package com.scriptura.metropulse.maps

/* ── My Location — real GPS on both platforms ────────────────────────────
 * Android: LocationManager (GPS + network) via the app context; runtime
 * permission requested with the Compose permission launcher.
 * iOS: CLLocationManager with when-in-use authorization (Info.plist string).
 * Updates feed the canvas blue dot and the voice-guidance position check. */

expect class MapLocationProvider() {
    /** True when the platform location permission is already granted. */
    fun hasPermission(): Boolean

    /** Asks the user for location permission (no-op when granted). */
    fun requestPermission(onResult: (granted: Boolean) -> Unit)

    /** Starts ~1 Hz location updates; safe to call repeatedly. */
    fun start(onUpdate: (lat: Double, lng: Double, accuracyM: Double, headingDeg: Double) -> Unit)

    fun stop()
}

/* ── Voice guidance TTS ────────────────────────────────────────────────── */

expect class MapTts() {
    fun speak(text: String)
    fun stop()
    fun shutdown()
}

/* ── Turn-by-turn voice guidance ───────────────────────────────────────── */

/** One frame of navigation state for the native HUD. */
data class NavInfo(
    val instruction: String,
    val distanceToStepM: Double,
    val remainingM: Double,
    val arrived: Boolean,
)

class VoiceGuidance(private val tts: MapTts) {

    private var steps: List<RouteStep> = emptyList()
    private var nextIdx = 0
    private var announcedFinal = false

    fun begin(route: MapRoute) {
        steps = route.steps.filter { it.lng != 0.0 || it.lat != 0.0 }
        nextIdx = 0
        announcedFinal = false
        if (steps.isNotEmpty()) {
            speak("Starting route. ${steps.first().instruction}")
        } else {
            speak("Route started. ${formatDistance(route.distanceM)}, about ${formatDuration(route.durationS)}.")
        }
    }

    /** Called on every location fix while navigating. */
    fun onLocation(lat: Double, lng: Double, route: MapRoute?) {
        if (steps.isEmpty()) return
        if (nextIdx >= steps.size) {
            if (!announcedFinal) {
                announcedFinal = true
                speak("You have arrived at your destination.")
            }
            return
        }
        val next = steps[nextIdx]
        val d = haversineM(lat, lng, next.lat, next.lng)
        when {
            d < 45.0 -> {
                speak(next.instruction)
                nextIdx++
            }
            d < 220.0 && !nextAnnounced -> {
                nextAnnounced = true
                speak("In ${formatDistance(d)}, ${next.instruction}")
            }
            d > 400.0 && nextIdx + 1 < steps.size &&
                haversineM(lat, lng, steps[nextIdx + 1].lat, steps[nextIdx + 1].lng) < d -> {
                /* the fix skipped past the maneuver (sparse updates) — advance */
                nextIdx++
                nextAnnounced = false
            }
        }
    }

    private var nextAnnounced = false

    /** Live turn-by-turn state for the native navigation HUD: the upcoming
     *  instruction, how far to it, and how far remains to the destination
     *  (sum of the not-yet-passed steps). Null before any fix or after the
     *  last step. */
    fun navInfo(lat: Double, lng: Double, route: MapRoute?): NavInfo? {
        if (steps.isEmpty()) return null
        if (nextIdx >= steps.size) {
            return NavInfo(
                instruction = "You have arrived at your destination",
                distanceToStepM = 0.0,
                remainingM = 0.0,
                arrived = true,
            )
        }
        val next = steps[nextIdx]
        val d = haversineM(lat, lng, next.lat, next.lng)
        var remaining = 0.0
        for (i in nextIdx until steps.size) remaining += steps[i].distanceM
        return NavInfo(
            instruction = next.instruction,
            distanceToStepM = d,
            remainingM = remaining,
            arrived = false,
        )
    }

    fun stop() {
        nextAnnounced = false
        steps = emptyList()
        nextIdx = 0
        announcedFinal = false
        tts.stop()
    }

    private var muted = false

    /** Silences voice announcements (navigation HUD speaker toggle). */
    fun mute() { muted = true }

    fun unmute() { muted = false }

    private fun speak(text: String) {
        if (!muted) runCatching { tts.speak(text) }
    }
}

/** Great-circle distance in meters. */
fun haversineM(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val r = 6371000.0
    val p1 = lat1 * (kotlin.math.PI / 180)
    val p2 = lat2 * (kotlin.math.PI / 180)
    val dp = (lat2 - lat1) * (kotlin.math.PI / 180)
    val dl = (lng2 - lng1) * (kotlin.math.PI / 180)
    val a = kotlin.math.sin(dp / 2) * kotlin.math.sin(dp / 2) +
        kotlin.math.cos(p1) * kotlin.math.cos(p2) * kotlin.math.sin(dl / 2) * kotlin.math.sin(dl / 2)
    return 2 * r * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
}
