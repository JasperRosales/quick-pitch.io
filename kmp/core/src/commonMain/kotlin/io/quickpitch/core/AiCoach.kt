package io.quickpitch.core

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.math.roundToInt

class CoachException(message: String, val badKey: Boolean = false) : Exception(message)

object GeminiKey {
    /** Where Google shows people their own keys. */
    const val PAGE = "https://aistudio.google.com/apikey"

    // Newer keys start with AQ, older ones with AIza.
    private val shape = Regex("""AIza[\w-]{35}|AQ\.[\w.-]{20,}""")

    fun find(text: String?): String? = text?.let { shape.find(it)?.value }
}

/** Optional second opinion from Gemini, using the speaker's own key. Only the transcript is sent, never audio. */
class AiCoach(private val http: Http) {
    suspend fun review(session: Session, key: String): AiFeedback {
        val reply = send("generateContent", key, request(session))
        return parse(reply.body) ?: throw CoachException("Gemini's answer couldn't be read. Try again.")
    }

    /** Makes sure Google accepts a key. Counting tokens is free, so this uses up none of the speaker's answers. */
    suspend fun check(key: String) {
        send("countTokens", key, """{"contents":[{"parts":[{"text":"Hello"}]}]}""")
    }

    private suspend fun send(action: String, key: String, body: String): HttpReply {
        val reply = try {
            http.postJson("$MODEL:$action", mapOf("x-goog-api-key" to key.trim()), body)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) { // A failed fetch isn't an Exception in the browser.
            throw CoachException("Couldn't reach Gemini. Check your connection and try again.")
        }
        if (reply.status == 200) return reply
        throw when {
            "location is not supported" in reply.body -> CoachException("Google doesn't offer Gemini keys in your country yet.")
            reply.status in listOf(400, 401, 403) -> CoachException("Gemini didn't accept your key. Connect it again in Settings.", badKey = true)
            reply.status == 429 -> CoachException("Gemini's limit is used up for now. Try again in a minute.")
            else -> CoachException("Gemini couldn't answer (error ${reply.status}). Try again.")
        }
    }

    internal fun request(session: Session): String {
        val mode = Modes.byId(session.take.modeId)
        val categories = categories(mode)
        val metrics = session.feedback.metrics
        val prompt = buildString {
            appendLine("You are an expert ${mode.name.lowercase()} pitch coach for students. Be encouraging but honest, and quote the speaker when it helps.")
            appendLine("The transcript came from speech recognition, so ignore missing punctuation and odd single words.")
            appendLine()
            appendLine("Topic: ${session.take.topic}")
            session.take.stance?.let { appendLine("Side argued: $it") }
            appendLine("Time: ${clock(session.take.elapsedSec.roundToInt())} of ${clock(session.take.targetSec)}, ${metrics.wpm} words a minute, ${metrics.fillerTotal} filler words")
            appendLine("Expected parts: ${mode.sections.joinToString { it.name }}")
            appendLine()
            appendLine("Score each category from 1 to 10 with 2 specific sentences of feedback: ${categories.joinToString()}.")
            appendLine("Then write a short overall summary that ends with the single most useful change.")
            appendLine()
            appendLine("Transcript:")
            append(session.take.words.joinToString(" ") { it.text })
        }
        return buildJsonObject {
            putJsonArray("contents") { addJsonObject { putJsonArray("parts") { addJsonObject { put("text", prompt) } } } }
            putJsonObject("generationConfig") {
                put("temperature", 0.7)
                put("responseMimeType", "application/json")
                put("responseSchema", schema(categories))
            }
        }.toString()
    }

    private fun schema(categories: List<String>) = buildJsonObject {
        put("type", "OBJECT")
        putJsonObject("properties") {
            putJsonObject("scores") {
                put("type", "ARRAY")
                putJsonObject("items") {
                    put("type", "OBJECT")
                    putJsonObject("properties") {
                        putJsonObject("category") {
                            put("type", "STRING")
                            putJsonArray("enum") { categories.forEach { add(it) } }
                        }
                        putJsonObject("score") { put("type", "INTEGER") }
                        putJsonObject("feedback") { put("type", "STRING") }
                    }
                    putJsonArray("required") { add("category"); add("score"); add("feedback") }
                }
            }
            putJsonObject("summary") { put("type", "STRING") }
        }
        putJsonArray("required") { add("scores"); add("summary") }
    }

    internal fun parse(body: String): AiFeedback? = runCatching {
        val text = json.parseToJsonElement(body).jsonObject["candidates"]!!.jsonArray.first().jsonObject["content"]!!
            .jsonObject["parts"]!!.jsonArray.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("")
        val answer = json.parseToJsonElement(text.substring(text.indexOf('{'), text.lastIndexOf('}') + 1)).jsonObject
        val scores = (answer["scores"] as? JsonArray).orEmpty().mapNotNull { item ->
            val score = item as? JsonObject ?: return@mapNotNull null
            Score(
                name = score["category"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                value = score["score"]?.jsonPrimitive?.doubleOrNull?.roundToInt()?.coerceIn(1, 10),
                finding = score["feedback"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }
        AiFeedback(scores, answer["summary"]?.jsonPrimitive?.contentOrNull.orEmpty()).takeIf { scores.isNotEmpty() || it.summary.isNotBlank() }
    }.getOrNull()

    private fun categories(mode: Mode): List<String> = when (mode.id) {
        "debate" -> listOf("Clarity", "Argument", "Evidence", "Rebuttal", "Delivery")
        "academic" -> listOf("Clarity", "Method", "Findings", "Significance", "Delivery")
        "interview" -> listOf("Clarity", "Relevance", "Ownership", "Result", "Delivery")
        "story" -> listOf("Clarity", "Emotion", "Detail", "Meaning", "Delivery")
        else -> listOf("Clarity", "Persuasiveness", "Market Fit", "Feasibility", "Delivery")
    }

    private companion object {
        const val MODEL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest"
    }
}
