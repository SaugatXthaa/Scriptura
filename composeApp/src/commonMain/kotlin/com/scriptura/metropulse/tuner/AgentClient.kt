package com.scriptura.metropulse.tuner

import com.scriptura.metropulse.core.asArrItems
import com.scriptura.metropulse.core.asInt
import com.scriptura.metropulse.core.asObjMap
import com.scriptura.metropulse.core.get
import com.scriptura.metropulse.core.parseJson
import com.scriptura.metropulse.core.str
import com.scriptura.metropulse.update.httpPostString

/* GuitarTuner AI Agent client (commonMain).
 *
 * The LLM does ALL the natural-language understanding and answers with ONE
 * JSON action object; this client never parses natural language itself and
 * never deals in raw frequencies — only instrument + 0-based string index —
 * so a hallucinated Hz is impossible (frequencies always come from the
 * app's own note table at playback time).
 *
 * Wire format (OpenAI-compatible chat-completions):
 *   POST {llmEndpoint}
 *   {"model":"<model>","messages":[{"role":"system","content":<SYSTEM_PROMPT>},
 *                                  {"role":"user","content":<userInput>}]}
 *
 * Endpoint / model / key are configurable through the settings keys
 * "tuner_agent_endpoint" / "tuner_agent_model" / "tuner_agent_api_key"
 * (any OpenAI-compatible endpoint works; defaults below). */

data class AgentAction(
    val action: String,
    val instrument: String? = null,
    val string_index: Int? = null,
    val question: String? = null,
    val message: String? = null,
)

class AgentClient(
    private val llmEndpoint: String = DEFAULT_ENDPOINT,
    private val apiKey: String = "",
    private val model: String = DEFAULT_MODEL,
) {

    private val SYSTEM_PROMPT = """
        You are the GuitarTuner AI Agent. You control a native
        KMP guitar tuner app. Respond ONLY with a single JSON
        action object — no prose, no markdown, no explanation.

        ## Available Actions

        {
          "action": "play_string",
          "instrument": "<enum>",
          "string_index": <int>
        }

        {
          "action": "stop"
        }

        {
          "action": "switch_instrument",
          "instrument": "<enum>"
        }

        {
          "action": "list_strings",
          "instrument": "<enum>"
        }

        {
          "action": "get_current",
          "instrument": "<enum>",
          "string_index": <int>
        }

        ## Instruments & Strings

        | Instrument | Strings (low→high) | Freqs (Hz) |
        |---|---|---|
        | guitar_6 | E2 A2 D3 G3 B3 E4 | 82.41 110 146.83 196 246.94 329.63 |
        | guitar_7 | B1 E2 A2 D3 G3 B3 E4 | 61.74 82.41 110 146.83 196 246.94 329.63 |
        | guitar_12 | E2 A2 D3 G3 B3 E4 | same as guitar_6 |
        | bass_4 | E1 A1 D2 G2 | 41.20 55 73.42 98 |
        | bass_5 | B0 E1 A1 D2 G2 | 30.87 41.20 55 73.42 98 |
        | ukulele | G4 C4 E4 A4 | 392 261.63 329.63 440 |

        String index is 0-based (low string = 0).

        ## Rules

        1. If the user names a string (e.g. "low E", "high A",
           "third string"), resolve to the correct instrument
           context. Default instrument is guitar_6 unless
           the user specifies otherwise.
        2. "Low E" on guitar_6 = E2 (index 0).
           "Low E" on bass_4 = E1 (index 0).
        3. If ambiguous (e.g. "play A"), ask for clarification
           by returning:
           {"action":"clarify","question":"Which A? (A2, A3, A4)"}
        4. If the user says "stop", "silence", "quiet" → stop.
        5. If the user says "switch to bass" or "ukulele mode"
           → switch_instrument.
        6. If the user asks "what frequency is X" → get_current.
        7. If the user asks "what strings do I have" →
           list_strings.
        8. Never invent frequencies. Use only the table above.
        9. If the request is unparseable, return:
           {"action":"error","message":"I only understand
            tuner commands."}

        ## Examples

        User: "play the low E"
        → {"action":"play_string","instrument":"guitar_6",
           "string_index":0}

        User: "switch to 5 string bass and play the B"
        → {"action":"play_string","instrument":"bass_5",
           "string_index":0}

        User: "stop"
        → {"action":"stop"}

        User: "what's the frequency of G3"
        → {"action":"get_current","instrument":"guitar_6",
           "string_index":3}

        User: "play ukulele G"
        → {"action":"play_string","instrument":"ukulele",
           "string_index":0}
    """.trimIndent()

    /** Sends [userInput] to the LLM and returns the parsed action. Never
     *  throws — every failure becomes an "error" action the UI can show. */
    suspend fun send(userInput: String): AgentAction {
        val body = buildString {
            append("{\"model\":").append(jsonEsc(model))
            append(",\"messages\":[")
            append("{\"role\":\"system\",\"content\":").append(jsonEsc(SYSTEM_PROMPT)).append('}')
            append(",{\"role\":\"user\",\"content\":").append(jsonEsc(userInput)).append('}')
            append("]}")
        }
        val response = httpPostString(
            url = llmEndpoint,
            body = body,
            contentType = "application/json",
            bearerToken = apiKey.ifBlank { null },
            readTimeoutMs = 30_000,
        ) ?: return AgentAction(
            "error",
            message = "Agent unreachable — check the endpoint / API key and your connection.",
        )

        // chat-completions response: choices[0].message.content
        val content = parseJson(response)
            .get("choices")?.asArrItems()?.firstOrNull()
            .get("message")?.str("content")
            ?: return AgentAction("error", message = "The agent answered in an unexpected format.")

        // the prompt demands ONE bare JSON object; tolerate markdown fences
        // ("```json {…} ```") and stray prose around it
        val stripped = if (content.contains("```")) {
            content
                .substringAfter("```")   // drop the opening fence (and its language tag)
                .substringAfter('\n')    // drop the rest of that fence line
                .substringBefore("```")  // drop everything from the closing fence on
        } else content
        val json = stripped.let { s ->
            val a = s.indexOf('{')
            val b = s.lastIndexOf('}')
            if (a >= 0 && b > a) s.substring(a, b + 1) else s
        }
        val node = parseJson(json) ?: return AgentAction(
            "error",
            message = "The agent did not return a JSON action.",
        )
        val map = node.asObjMap() ?: return AgentAction("error", message = "The agent did not return a JSON action.")
        return AgentAction(
            action = node.str("action")?.trim()?.lowercase() ?: "",
            instrument = node.str("instrument"),
            string_index = map["string_index"].asInt(),
            question = node.str("question"),
            message = node.str("message"),
        )
    }

    /* minimal JSON string escaper for the request body (same rules as the
     * store's my-notes serializer; String.format is unavailable in
     * commonMain on some Kotlin/Native toolchains) */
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

    companion object {
        /** Any OpenAI-compatible chat-completions endpoint. */
        const val DEFAULT_ENDPOINT = "https://api.openai.com/v1/chat/completions"
        const val DEFAULT_MODEL = "gpt-4o-mini"

        /** agent instrument enum → the app's tuner instrument keys
         *  (HeadData / TUNER_INSTR). Returns null for unknown names. */
        fun instrumentKey(agentInstrument: String?): String? {
            val raw = agentInstrument?.trim()?.lowercase()?.replace("-", "_") ?: return null
            return when (raw) {
                "guitar_6", "guitar6", "guitar_6_string" -> "guitar6"
                "guitar_7", "guitar7", "guitar_7_string" -> "guitar7"
                "guitar_12", "guitar12", "guitar_12_string" -> "guitar12"
                "bass_4", "bass4", "bass_4_string" -> "bass4"
                "bass_5", "bass5", "bass_5_string" -> "bass5"
                "ukulele", "uke" -> "uke"
                else -> null
            }
        }
    }
}
