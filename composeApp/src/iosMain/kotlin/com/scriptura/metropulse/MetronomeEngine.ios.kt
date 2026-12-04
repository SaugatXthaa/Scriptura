package com.scriptura.metropulse

import com.scriptura.metropulse.audio.MetronomeConfig
import com.scriptura.metropulse.audio.MetronomeEngine
import com.scriptura.metropulse.audio.SAMPLE_RATE
import com.scriptura.metropulse.audio.renderBeatPcm16
import com.scriptura.metropulse.core.ClickType
import kotlin.concurrent.Volatile
import kotlin.concurrent.thread
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioCommonFormat
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNode
import platform.AVFAudio.AVAudioPlayerNodeBufferOptions

/* iOS metronome — AVAudioEngine + a queued AVAudioPlayerNode. The scheduler
 * thread renders the common synth hits into PCM buffers and keeps the queue
 * fed by watching player.currentFrame (sample-domain backlog), so timing is
 * sample-accurate and completely decoupled from the UI frame rate. */
actual class MetronomeEngine actual constructor() {

    private val _playing = MutableStateFlow(false)
    actual val playing: StateFlow<Boolean> = _playing

    private val _beat = MutableStateFlow(-1)
    actual val beat: StateFlow<Int> = _beat

    @Volatile private var config = MetronomeConfig()
    @Volatile private var stopped = true
    private var worker: Thread? = null
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val engine = AVAudioEngine()
    private val player = AVAudioPlayerNode()
    private val format = AVAudioFormat(
        commonFormat = AVAudioCommonFormat.AVAudioCommonFormatPCMFloat32,
        sampleRate = SAMPLE_RATE.toDouble(),
        channels = 1u,
        interleaved = false,
    )!!

    init {
        engine.attachNode(player)
        engine.connectNode(player, engine.mainMixerNode, format)
    }

    private fun pcmToBuffer(pcm: ShortArray): AVAudioPCMBuffer? {
        val frames = pcm.size
        if (frames <= 0) return null
        val buf = AVAudioPCMBuffer(format, frames.toUInt()) ?: return null
        buf.frameLength = frames.toUInt()
        val ch = buf.floatChannelData?.get(0)?.value ?: return null
        for (i in 0 until frames) ch[i] = pcm[i] / 32768f
        return buf
    }

    private fun ensureRunning(): Boolean = try {
        if (!engine.isRunning) engine.start()
        if (!player.isPlaying) player.play()
        true
    } catch (_: Exception) {
        false
    }

    actual fun start(config: MetronomeConfig) {
        stop()
        this.config = config
        if (!ensureRunning()) {
            _playing.value = false
            return
        }
        stopped = false
        _playing.value = true
        _beat.value = 0

        worker = thread(name = "metronome-scheduler") {
            var scheduledTotal = 0L
            var beatIndex = 0
            while (!stopped) {
                val intervalS = 60.0 / config.bpm
                val intervalSamples = (intervalS * SAMPLE_RATE).toLong()
                // keep the queue shallow: wait until backlog < 1.5 beats
                while (!stopped) {
                    val current = try { player.currentFrame } catch (_: Exception) { scheduledTotal }
                    if (scheduledTotal - current < intervalSamples * 1.5) break
                    Thread.sleep(10)
                }
                if (stopped) break

                val inBar = beatIndex % config.beats
                val accent = config.accentFirst && inBar == 0
                val pcm = renderBeatPcm16(config.type, accent, config.volume, config.eqOn, config.eq, config.stickF)
                val frames = pcm.size.toLong()
                val buf = pcmToBuffer(pcm) ?: continue
                // pad the buffer to exactly one beat so back-to-back scheduling self-paces
                val padded = if (frames < intervalSamples) {
                    val p2 = ShortArray(intervalSamples.toInt())
                    pcm.copyInto(p2)
                    pcmToBuffer(p2)
                } else buf
                try {
                    player.scheduleBuffer(
                        padded,
                        atTime = null,
                        options = AVAudioPlayerNodeBufferOptions.AVAudioPlayerNodeBufferInterrupts,
                        completionHandler = null,
                    )
                } catch (_: Exception) {
                    break
                }
                val beatStart = scheduledTotal
                scheduledTotal += padded.frameLength.toLong()
                // visual lands when the playback head reaches this hit
                val current = try { player.currentFrame } catch (_: Exception) { beatStart }
                val delayMs = ((beatStart - current) * 1000.0 / SAMPLE_RATE).toLong().coerceIn(0, 1000)
                scope.launch {
                    delay(delayMs)
                    if (!stopped) _beat.value = inBar
                }
                beatIndex++
            }
        }.also { worker = it }
    }

    actual fun stop() {
        stopped = true
        worker?.let { try { it.join(300) } catch (_: InterruptedException) {} }
        worker = null
        try { player.stop() } catch (_: Exception) {}
        try { engine.stop() } catch (_: Exception) {}
        _playing.value = false
        _beat.value = -1
    }

    actual fun update(config: MetronomeConfig) {
        this.config = config
    }

    actual fun preview(type: ClickType, config: MetronomeConfig) {
        val pcm = renderBeatPcm16(type, false, config.volume, config.eqOn, config.eq, config.stickF)
        val buf = pcmToBuffer(pcm) ?: return
        if (!ensureRunning()) return
        try {
            player.scheduleBuffer(
                buf,
                atTime = null,
                options = AVAudioPlayerNodeBufferOptions.AVAudioPlayerNodeBufferInterrupts,
                completionHandler = null,
            )
        } catch (_: Exception) {}
    }

    actual fun playReferenceTone(freqHz: Double) {
        val durS = 1.8
        val n = (SAMPLE_RATE * durS).toInt()
        val pcm = ShortArray(n)
        for (i in 0 until n) {
            val t = i / SAMPLE_RATE.toDouble()
            val attack = if (t < 0.02) t / 0.02 else 1.0
            val decay = if (t > durS - 0.1) (durS - t) / 0.1 else 1.0
            val v = sin(2.0 * Math.PI * freqHz * t) * 0.35 +
                sin(2.0 * Math.PI * freqHz * 2 * t) * 0.18
            pcm[i] = (v * attack * decay * 32767 * 0.8).toInt().toShort()
        }
        val buf = pcmToBuffer(pcm) ?: return
        if (!ensureRunning()) return
        try {
            player.scheduleBuffer(
                buf,
                atTime = null,
                options = AVAudioPlayerNodeBufferOptions.AVAudioPlayerNodeBufferInterrupts,
                completionHandler = null,
            )
        } catch (_: Exception) {}
    }
}
