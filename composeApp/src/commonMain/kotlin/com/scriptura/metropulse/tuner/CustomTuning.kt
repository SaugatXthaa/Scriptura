package com.scriptura.metropulse.tuner

import com.scriptura.metropulse.core.SettingsStore
import com.scriptura.metropulse.core.parseJson
import com.scriptura.metropulse.core.asArrItems
import com.scriptura.metropulse.core.asObjMap
import com.scriptura.metropulse.core.asStr
import com.scriptura.metropulse.core.asInt

/* CustomTuning — a user-created tuning (Custom Tuning Builder): per-string
 * MIDI integers derived from a base preset through +/− semitone edits, saved
 * under a name in persistent storage (SettingsStore — the app's existing
 * SharedPreferences / NSUserDefaults KV, so no new dependency is introduced).
 *
 * The wire format is a JSON array in the "tuner_custom_tunings_v1" key:
 *   [{"id":"custom_…","inst":"guitar6","name":"My Drop C","midi":[36,43,48,53,57,62]}]
 * Encoding/decoding lives in [CustomTuningCodec] as pure functions so
 * commonTest can pin the round-trip without a platform KV store. */

data class CustomTuning(
    val id: String,
    val inst: String,
    val name: String,
    /** open-string MIDI notes, same string order as the catalog */
    val midi: List<Int>,
) {
    companion object {
        const val ID_PREFIX = "custom:"
        const val STORE_KEY = "tuner_custom_tunings_v1"
    }
}

object CustomTuningCodec {

    fun toJson(list: List<CustomTuning>): String =
        list.joinToString(",", "[", "]") { t ->
            """{"id":${jsonEsc(t.id)},"inst":${jsonEsc(t.inst)},"name":${jsonEsc(t.name)},"midi":${t.midi.joinToString(",", "[", "]")}}"""
        }

    fun fromJson(text: String): List<CustomTuning> {
        val arr = parseJson(text)?.asArrItems() ?: return emptyList()
        return arr.mapNotNull { node ->
            val m = node.asObjMap() ?: return@mapNotNull null
            val id = m["id"].asStr() ?: return@mapNotNull null
            val inst = m["inst"].asStr() ?: return@mapNotNull null
            val name = m["name"].asStr() ?: return@mapNotNull null
            val midi = m["midi"].asArrItems()?.mapNotNull { it.asInt() } ?: return@mapNotNull null
            if (midi.isEmpty()) return@mapNotNull null
            CustomTuning(id, inst, name, midi)
        }
    }

    /** minimal JSON string escaping (control chars + quote + backslash) —
     *  the same discipline ScripturaStore applies to user-typed content */
    private fun jsonEsc(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) when (c) {
            '"' -> sb.append("\\\"")
            '\\' -> sb.append("\\\\")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            else -> if (c.code < 32) sb.append("\\u").append(c.code.toString(16).padStart(4, '0')) else sb.append(c)
        }
        return sb.append('"').toString()
    }
}

/* CustomTuningStore — persistence façade over the app KV store. */
class CustomTuningStore(private val kv: SettingsStore) {

    fun load(): List<CustomTuning> =
        kv.getString(CustomTuning.STORE_KEY)?.let { CustomTuningCodec.fromJson(it) } ?: emptyList()

    fun save(list: List<CustomTuning>) {
        kv.putString(CustomTuning.STORE_KEY, CustomTuningCodec.toJson(list))
    }
}
