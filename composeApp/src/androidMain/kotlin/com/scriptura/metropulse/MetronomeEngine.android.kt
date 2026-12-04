package com.scriptura.metropulse

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.scriptura.metropulse.audio.MetronomeConfig
import com.scriptura.metropulse.audio.MetronomeEngine
import com.scriptura.metropulse.audio.SAMPLE_RATE
import com.scriptura.metropulse.audio.renderBeatPcm16
import com.scriptura.metropulse.core.ClickType
import kotlin.concurrent.thread
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/* Android metronome — a continuously-streamed AudioTrack. A writer thread
 * keeps a sample-domain timeline: silence until the next beat, then the
 * synthesized hit rendered at that exact position. Sample-accurate, no drift,
 * and independent of UI frame rate (which is what makes 144 Hz displays
 * smooth without touching audio timing). */
actual class MetronomeEngine actual constructor() {

    private val _playing = MutableStateFlow(false)
    actual val playing: StateFlow<Boolean> = _playing

    private val _beat = MutableStateFlow(-1)
    actual val beat: StateFlow<Int> = _beat

    @Volatile private var config = MetronomeConfig()
    private var track: AudioTrack? = null
    @Volatile private var stopped = true
    private var writer: Thread? = null
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private fun buildTrack(bufferBytes: Int): AudioTrack =
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(bufferBytes)
            .build()

    private fun minBufBytes(): Int = AudioTrack.getMinBufferSize(
        SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
    ).coerceAtLeast(8192)

    actual fun start(config: MetronomeConfig) {
        stop()
        this.config = config
        val bufferBytes = minBufBytes() * 2
        val t = buildTrack(bufferBytes)
        t.play()
        track = t
        stopped = false
        _playing.value = true
        _beat.value = 0

        writer = thread(name = "metronome-writer") {
            var cursor = 0L            // absolute sample position written into the stream
            var beatIndex = 0
            var nextBeat = (0.12 * SAMPLE_RATE).toLong()
            val writeBuf = ShortArray(2048)

            fun notifyBeat(inBar: Int) {
                // the visual should land when the playback head reaches the sound:
                // latency = samples written but not yet played
                val played = try { track?.playbackHeadPosition?.toLong() ?: cursor } catch (_: Exception) { cursor }
                val latencySamples = (cursor - played).coerceIn(0, SAMPLE_RATE.toLong())
                val delayMs = (latencySamples * 1000.0 / SAMPLE_RATE).toLong().coerceIn(0, 400)
                scope.launch {
                    delay(delayMs)
                    if (!stopped) _beat.value = inBar
                }
            }

            while (!stopped) {
                val interval = 60.0 / config.bpm * SAMPLE_RATE
                // silence up to the beat position
                while (!stopped && cursor < nextBeat) {
                    val n = min(2048, (nextBeat - cursor).toInt())
                    java.util.Arrays.fill(writeBuf, 0, n, 0.toShort())
                    val written = track?.write(writeBuf, 0, n) ?: break
                    if (written <= 0) { Thread.sleep(10); continue }
                    cursor += written
                }
                if (stopped) break

                // the hit, written at the exact beat position
                val inBar = beatIndex % config.beats
                val accent = config.accentFirst && inBar == 0
                val hit = renderBeatPcm16(config.type, accent, config.volume, config.eqOn, config.eq, config.stickF)
                var hitPos = 0
                var beatPosted = false
                while (!stopped && hitPos < hit.size) {
                    val n = min(2048, hit.size - hitPos)
                    val written = track?.write(hit, hitPos, n) ?: break
                    if (written <= 0) { Thread.sleep(10); continue }
                    if (!beatPosted) { notifyBeat(inBar); beatPosted = true }
                    hitPos += written
                    cursor += written
                }
                beatIndex++
                nextBeat += interval.toLong()
            }
        }.also { writer = it }
    }

    actual fun stop() {
        stopped = true
        writer?.let { try { it.join(200) } catch (_: InterruptedException) {} }
        writer = null
        track?.let { try { it.pause(); it.flush(); it.release() } catch (_: Exception) {} }
        track = null
        _playing.value = false
        _beat.value = -1
    }

    actual fun update(config: MetronomeConfig) {
        this.config = config
        // bpm / sounds apply live: the writer loop reads `config` every iteration
    }

    actual fun preview(type: ClickType, config: MetronomeConfig) {
        val pcm = renderBeatPcm16(type, false, config.volume, config.eqOn, config.eq, config.stickF)
        val t = buildTrack(minBufBytes().coerceAtLeast(pcm.size * 2))
        t.play()
        t.write(pcm, 0, pcm.size)
        scope.launch {
            delay(500)
            try { t.release() } catch (_: Exception) {}
        }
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
        val t = buildTrack(minBufBytes().coerceAtLeast(pcm.size * 2))
        t.play()
        t.write(pcm, 0, pcm.size)
        scope.launch {
            delay((durS * 1000).toLong() + 200)
            try { t.release() } catch (_: Exception) {}
        }
    }
}
