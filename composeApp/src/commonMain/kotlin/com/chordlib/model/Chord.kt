package com.chordlib.model

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonContentPolymorphicSerializer
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
enum class Instrument(val label: String) {
    @SerialName("guitar") GUITAR("Guitar"),
    @SerialName("bass") BASS("Bass"),
    @SerialName("ukulele") UKULELE("Ukulele"),
    @SerialName("piano") PIANO("Piano"),
}

sealed interface Voicing {
    val id: String
    val label: String
    val midiNotes: List<Int>
    val difficulty: Int

    /** Notes in the order they are strummed (string order on fretted instruments). */
    val playOrder: List<Int>
}

@Serializable
data class Barre(val fret: Int, val fromString: Int, val toString: Int, val finger: Int)

@Serializable
data class FretboardVoicing(
    override val id: String,
    override val label: String,
    val position: Int,
    val fretSpan: Int,
    /** Per string: -1 muted, 0 open, >0 absolute fret. */
    val frets: List<Int>,
    /** Per string: 0 none/open, 1 index .. 4 pinky. */
    val fingers: List<Int>,
    val rootString: Int,
    val barre: Barre?,
    override val midiNotes: List<Int>,
    val strumMidi: List<Int>,
    override val difficulty: Int,
    val inversion: Boolean,
    val stretch: Int,
) : Voicing {
    override val playOrder: List<Int> get() = strumMidi
}

/** A piano finger: 1..5, or the left hand (serialized as "L"). */
@Serializable(with = PianoFingerSerializer::class)
data class PianoFinger(val number: Int) {
    val text: String get() = if (number == 0) "L" else number.toString()

    companion object {
        val LEFT_HAND = PianoFinger(0)
    }
}

object PianoFingerSerializer : KSerializer<PianoFinger> {
    override val descriptor = PrimitiveSerialDescriptor("PianoFinger", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): PianoFinger {
        val raw = (decoder as JsonDecoder).decodeJsonElement().jsonPrimitive.content
        return if (raw == "L") PianoFinger.LEFT_HAND else PianoFinger(raw.toInt())
    }

    override fun serialize(encoder: Encoder, value: PianoFinger) {
        val element = if (value.number == 0) JsonPrimitive("L") else JsonPrimitive(value.number)
        (encoder as JsonEncoder).encodeJsonElement(element)
    }
}

@Serializable
data class PianoVoicing(
    override val id: String,
    override val label: String,
    override val midiNotes: List<Int>,
    val rootMidi: Int,
    val fingers: List<PianoFinger>,
    val leftHand: Boolean,
    override val difficulty: Int,
) : Voicing {
    override val playOrder: List<Int> get() = midiNotes
}

object VoicingSerializer : JsonContentPolymorphicSerializer<Voicing>(Voicing::class) {
    override fun selectDeserializer(element: JsonElement): DeserializationStrategy<Voicing> =
        if ("rootMidi" in element.jsonObject) PianoVoicing.serializer() else FretboardVoicing.serializer()
}

@Serializable
data class ChordEntry(
    val instrument: Instrument,
    val root: String,
    val rootPitchClass: Int,
    val quality: String,
    val displayName: String,
    val intervals: List<String>,
    val voicings: List<@Serializable(with = VoicingSerializer::class) Voicing>,
)
