package com.chordlib.data

import com.chordlib.model.ChordEntry
import com.chordlib.model.ChordId
import com.chordlib.model.Instrument
import com.scriptura.metropulse.core.bundledTextAsset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/** Decodes the bundled chord JSON once and shares it across every screen that
 *  needs voicings (the chord library section and the Songs tab's chord popup).
 *  A failed load (broken bundle) is not memoized so a later attempt can still
 *  succeed. Writes are serialised by the mutex; the unlocked fast-path read is
 *  a benign stale-reference check on a reference-type field.
 *
 *  In-App OTA: [otaOverrideJson] (set by the OTA layer when a bundle with a
 *  chord payload is active) hot-swaps the library — [getActive] merges the
 *  remote entries per instrument ON TOP of the bundled data, so an instrument
 *  missing from the payload keeps its bundled chords. A malformed payload can
 *  never break anything: it is ignored and callers get the bundled library.
 *  With no override, [getActive] behaves exactly like the pre-OTA [get]. */
object ChordLibCache {
    /** Raw OTA chord payload: `{"guitar":[…],"bass":[…]}` (same entry shape as
     *  the bundled chords_*.json). Null/blank = bundled data only. Backed by
     *  Compose snapshot state (thread-safe) so screens keyed on it hot-swap
     *  the library live. */
    var otaOverrideJson: String? by mutableStateOf(null)

    private var cached: ChordLibrary? = null
    private var cachedOverride: Pair<String, ChordLibrary>? = null
    private val mutex = Mutex()

    /** The bundled library (pre-OTA behavior, unchanged). */
    suspend fun get(): ChordLibrary? {
        cached?.let { return it }
        return mutex.withLock {
            cached ?: ChordLibrary.load()?.also { cached = it }
        }
    }

    /** The library screens should render: OTA-merged when a payload is
     *  active, bundled otherwise. */
    suspend fun getActive(): ChordLibrary? {
        val json = otaOverrideJson?.takeIf { it.isNotBlank() } ?: return get()
        cachedOverride?.takeIf { it.first == json }?.second?.let { return it }
        return mutex.withLock {
            cachedOverride?.takeIf { it.first == json }?.second
                ?: buildOverride(json)?.also { cachedOverride = json to it }
                ?: get()
        }
    }

    /** Builds the merged library: for every instrument the OTA list when the
     *  payload carries a non-empty one, otherwise the bundled JSON. Decoded
     *  off the main thread; any decode failure → null → bundled library. */
    private suspend fun buildOverride(json: String): ChordLibrary? = withContext(Dispatchers.Default) {
        try {
            val ota = Json.decodeFromString<Map<String, List<ChordEntry>>>(json)
            val bundled = Instrument.entries.associateWith { instrument ->
                bundledTextAsset("chords/chords_${instrument.name.lowercase()}.json")
            }
            if (bundled.values.any { it == null }) return@withContext null
            val entries = Instrument.entries.associateWith { instrument ->
                val remote = ota[instrument.name.lowercase()]?.takeIf { it.isNotEmpty() }
                val list = remote
                    ?: Json.decodeFromString(ListSerializer(ChordEntry.serializer()), bundled[instrument]!!)
                list.associateBy { ChordId(it.rootPitchClass, it.quality) }
            }
            ChordLibrary(entries)
        } catch (_: Throwable) {
            null
        }
    }
}
