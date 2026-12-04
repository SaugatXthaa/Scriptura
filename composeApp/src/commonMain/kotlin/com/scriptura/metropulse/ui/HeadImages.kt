package com.scriptura.metropulse.ui

import androidx.compose.ui.graphics.ImageBitmap
import com.scriptura.metropulse.headdata.HeadData
import org.jetbrains.skia.Image
import org.jetbrains.skia.toComposeImageBitmap

/* Guitar-heads artwork loader — decodes the exact same base64 PNG data the
 * web app uses (see tools/generate-head-assets.mjs) into ImageBitmaps.
 * Keys: gibson_guitar_{0..5,base}, gibson_bass_{0..3,base}, head_<inst>. */

object HeadImages {
    private val cache = mutableMapOf<String, ImageBitmap>()

    fun has(key: String): Boolean = HeadData.data.containsKey(key)

    fun bitmap(key: String): ImageBitmap? {
        cache[key]?.let { return it }
        val b64 = HeadData.data[key] ?: return null
        return try {
            val bytes = decodeBase64(b64)
            val bmp = Image.makeFromEncoded(bytes).toComposeImageBitmap()
            cache[key] = bmp
            bmp
        } catch (_: Exception) {
            null
        }
    }

    fun aspect(key: String): Double {
        val bmp = bitmap(key) ?: return 0.55
        return bmp.width.toDouble() / bmp.height.toDouble()
    }
}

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
