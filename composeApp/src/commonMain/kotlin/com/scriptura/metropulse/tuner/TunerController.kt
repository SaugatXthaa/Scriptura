package com.scriptura.metropulse.tuner

import com.scriptura.metropulse.audio.MicSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.TimeSource

/* Tuner brain — the same detection pipeline as the web TunerView: 30 Hz
 * detection (not every frame), 70/30 cents smoothing, ±5-cent streak lock,
 * manual string lock wins over auto nearest-string detection. UI state is
 * published through a StateFlow so the Compose UI re-renders ~15×/s instead
 * of every display frame (no pumping, no flicker). */

data class TunerState(
    val listening: Boolean = false,
    val detectedFreq: Double? = null,
    val cents: Int? = null,
    val targetIdx: Int? = null,
    val inTune: Boolean = false,
    val error: String? = null,
)

class TunerController(private val mic: MicSource) {

    private val _state = MutableStateFlow(TunerState())
    val state: StateFlow<TunerState> = _state

    /** target frequencies for the current tuning, index-aligned with the pegs */
    var targetFreqs: List<Double> = emptyList()
    /** locked string (peg tap) or null for AUTO */
    var manualIdx: Int? = null

    private var smoothCents: Double? = null
    private var prevTarget: Int? = null
    private var streak = 0
    private var lastDetect = TimeSource.Monotonic.markNow()
    private var lastUi = TimeSource.Monotonic.markNow()
    private var hadFreq = false
    private var running = false

    init {
        mic.onFrame = { frame, rate -> onMicFrame(frame, rate) }
    }

    fun start() {
        if (running) return
        val ok = mic.start { msg ->
            _state.value = _state.value.copy(listening = false, error = msg)
        }
        if (ok) {
            running = true
            smoothCents = null
            prevTarget = null
            streak = 0
            hadFreq = false
            _state.value = _state.value.copy(listening = true, error = null)
        }
    }

    fun stop() {
        if (!running) return
        running = false
        mic.stop()
        _state.value = _state.value.copy(
            listening = false, detectedFreq = null, cents = null, targetIdx = null, inTune = false,
        )
    }

    fun resetForNewTargets() {
        smoothCents = null
        prevTarget = null
    }

    private fun onMicFrame(frame: FloatArray, rate: Int) {
        if (lastDetect.elapsedNow().inWholeMilliseconds < 33) return
        lastDetect = TimeSource.Monotonic.markNow()

        var rms = 0.0
        for (i in frame.indices) {
            val v = frame[i].toDouble()
            rms += v * v
        }
        rms = kotlin.math.sqrt(rms / frame.size)

        val freq = autoCorrelate(frame, rate)
        if (freq > 0 && freq < 2000) {
            hadFreq = true
            val targets = targetFreqs
            if (targets.isEmpty()) return
            val idx = manualIdx?.takeIf { it < targets.size } ?: run {
                var closest = 0
                var minDiff = Double.MAX_VALUE
                targets.forEachIndexed { i, tf ->
                    val diff = abs(centsBetween(freq, tf))
                    if (diff < minDiff) { minDiff = diff; closest = i }
                }
                closest
            }
            val tf = targets.getOrNull(idx) ?: return
            val rawCents = centsBetween(freq, tf).roundToInt()
            smoothCents = when {
                prevTarget != idx -> { prevTarget = idx; rawCents.toDouble() }
                smoothCents == null -> rawCents.toDouble()
                else -> smoothCents!! * 0.7 + rawCents * 0.3
            }
            streak = if (abs(rawCents) <= 5 && rms > 0.02) streak + 1 else 0

            if (lastUi.elapsedNow().inWholeMilliseconds >= 66) {
                lastUi = TimeSource.Monotonic.markNow()
                val s = _state.value
                val centsUi = smoothCents!!.roundToInt()
                val inTuneUi = streak > 8
                _state.value = s.copy(
                    detectedFreq = freq,
                    cents = if (s.cents == centsUi) s.cents else centsUi,
                    targetIdx = idx,
                    inTune = if (s.inTune == inTuneUi) s.inTune else inTuneUi,
                )
            }
        } else {
            streak = 0
            if (lastUi.elapsedNow().inWholeMilliseconds >= 66) {
                lastUi = TimeSource.Monotonic.markNow()
                val s = _state.value
                _state.value = s.copy(
                    inTune = false,
                    detectedFreq = if (hadFreq) null else s.detectedFreq,
                )
                hadFreq = false
            }
        }
    }
}
