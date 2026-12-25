package com.chordlib.data

import com.chordlib.model.ChordEntry
import com.chordlib.model.ChordId
import com.chordlib.model.Instrument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import com.scriptura.metropulse.core.bundledTextAsset

/** All chords of all instruments, decoded from the bundled JSON (the exact output of the source engine).
 *
 * Integrated build note: the standalone zip read these files through compose
 * resources (`Res.readBytes`); inside MetroPulse the same four files ship
 * through the app's proven bundled-asset pipeline instead (`bundledTextAsset`
 * — Android assets / iOS app bundle), the exact mechanism the tuner samples,
 * the offline bible packs and the songbook already use on both platforms.
 * Same bytes, same relative layout: chords/chords_<instrument>.json. */
class ChordLibrary(private val chords: Map<Instrument, Map<ChordId, ChordEntry>>) {
    fun chord(instrument: Instrument, rootPitchClass: Int, quality: String): ChordEntry =
        chords.getValue(instrument).getValue(ChordId(rootPitchClass, quality))

    fun all(instrument: Instrument): Collection<ChordEntry> = chords.getValue(instrument).values

    companion object {
        /** null only when the bundle is broken (a packaging failure) — callers stay on their loading state. */
        suspend fun load(): ChordLibrary? {
            val files = Instrument.entries.associateWith {
                bundledTextAsset("chords/chords_${it.name.lowercase()}.json")
            }
            if (files.values.any { it == null }) return null
            return withContext(Dispatchers.Default) {
                ChordLibrary(files.mapValues { (_, bytes) ->
                    Json.decodeFromString(ListSerializer(ChordEntry.serializer()), bytes!!)
                        .associateBy { ChordId(it.rootPitchClass, it.quality) }
                })
            }
        }
    }
}
