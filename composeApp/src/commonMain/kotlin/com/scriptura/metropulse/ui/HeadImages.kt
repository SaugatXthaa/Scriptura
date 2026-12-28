package com.scriptura.metropulse.ui

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import com.scriptura.metropulse.headdata.HeadArtIndex
import com.scriptura.metropulse.headdata.HeadData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/* Guitar-heads artwork loader — decodes the exact same base64 image data the
 * original web app uses (gibsonTunerImages.js + headstockImages.js, carried
 * verbatim in HeadData.kt) into ImageBitmaps.
 * Keys: gibson_guitar_{0..5,base}, gibson_bass_{0..3,base}, head_<inst>.
 * Decoding itself is platform-specific (BitmapFactory on Android, Skia on
 * iOS) because skiko is not on the Android classpath in Compose Multiplatform.
 *
 * ── SPEED (user: "pill bar is too slow when selecting any section") ──
 * The old loader decoded SYNCHRONOUSLY on the calling (UI) thread and touched
 * HeadData during composition: the tuner screen's first frame force-created a
 * 3.27 MB object (every base64 string literal loads at map init) and then
 * decoded up to 7 WebPs inline — hundreds of ms of main-thread stall that
 * landed in the SAME frame as the pill bar's highlight. The loader is now a
 * background cache:
 *   • key checks (has) and layout aspect ratios (aspect) answer instantly
 *     from the few-byte HeadArtIndex table — HeadData is never touched by
 *     composition anymore;
 *   • bitmap() returns the cached bitmap, or null while a background decode
 *     (Dispatchers.Default, deduplicated) is in flight; the snapshot-state
 *     cache makes every reading composable re-render the moment it lands.
 * The heads layout is pixel-exact from the FIRST frame because the artwork
 * box sizes come from HeadArtIndex.aspects, not from the decoded pixels.
 * Memory is unchanged vs the old behavior: the same keys are decoded (only
 * earlier — warmUp), the cache never evicts, exactly like before. */

object HeadImages {
    /* decoded artwork cache — snapshot state so composables that read
     * bitmap() subscribe and re-render when a background decode lands */
    private val cache = mutableStateMapOf<String, ImageBitmap>()

    /* one background worker pool for decodes — the UI thread NEVER decodes */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val inflight = mutableSetOf<String>()

    fun has(key: String): Boolean = HeadArtIndex.keys.contains(key)

    /* artwork canvas aspect (width/height) from the generated index — the
     * heads section sizes its boxes with this, so the calibrated layout is
     * correct before the pixels exist */
    fun aspect(key: String): Double = HeadArtIndex.aspects[key] ?: 0.55

    /** The cached bitmap, or null while the decode is in flight (it was then
     *  scheduled in the background; readers recompose automatically when the
     *  bitmap arrives). Never decodes on the calling thread. */
    fun bitmap(key: String): ImageBitmap? {
        cache[key]?.let { return it }
        schedule(key)
        return null
    }

    private fun schedule(key: String) {
        if (!HeadArtIndex.keys.contains(key)) return
        if (inflight.contains(key)) return
        scope.launch {
            var mine = false
            mutex.withLock { if (inflight.add(key)) mine = true }
            if (!mine) return@launch
            try {
                val b64 = HeadData.data[key] ?: return@launch
                // HeadData values are full data: URIs ("data:image/webp;base64,....").
                // Everything before the comma is NOT image data — and since letters
                // like d/a/t/a/i/m/g/e/w/b/p are all legal base64 characters, the old
                // decoder happily turned the URI prefix into 15 bytes of garbage that
                // broke the WEBP magic header, so every head fell back to the drawn
                // placeholder. Strip the prefix before decoding.
                val raw = if (b64.contains(";base64,")) b64.substringAfter(";base64,") else b64
                decodeImageBytes(decodeBase64(raw))?.let { cache[key] = it }
            } catch (_: Exception) {
                // a broken image must never take the app down — the drawn
                // fallback renders, same as the old failure path
            } finally {
                mutex.withLock { inflight.remove(key) }
            }
        }
    }

    /** Warm the cache in the background (base key first, then overlays) —
     *  called at app start and when the tuner / instrument picker compose so
     *  the artwork is ready before the user sees it. */
    fun warmUp(keys: List<String>) {
        keys.forEach { schedule(it) }
    }
}

/* Platform image decoder: WebP (and PNG/JPEG) bytes → ImageBitmap. */
expect fun decodeImageBytes(bytes: ByteArray): ImageBitmap?

/* Small, dependency-free base64 decoder (avoids platform API differences). */
internal fun decodeBase64(input: String): ByteArray {
    val T = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    val rev = IntArray(128) { -1 }
    for (i in T.indices) rev[T[i].code] = i
    val out = ArrayList<Byte>(input.length / 4 * 3)
    var acc = 0
    var bits = 0
    for (ch in input) {
        if (ch == '=' || ch == '\n' || ch == '\r' || ch == ' ') continue
        val v = rev[ch.code]
        if (v < 0) continue
        acc = (acc shl 6) or v
        bits += 6
        if (bits >= 8) {
            bits -= 8
            out.add(((acc shr bits) and 0xFF).toByte())
        }
    }
    return out.toByteArray()
}
