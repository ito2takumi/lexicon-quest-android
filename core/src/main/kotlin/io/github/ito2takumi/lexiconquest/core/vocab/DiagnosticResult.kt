package io.github.ito2takumi.lexiconquest.core.vocab

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64

/** One diagnostic answer. answer = "c" correct / "u" don't know / the wordId of the wrong choice (SPEC 6.3) */
data class DiagnosticAnswer(val wordId: String, val stage: Int, val answer: String) {
    val correct: Boolean get() = answer == "c"
}

/** A diagnostic result (SPEC 5.5, 6.3). source = "html" | "legacy" */
data class DiagnosticResult(
    val sessionId: String,
    val source: String,
    val takenAt: String?,
    val finished: Boolean,
    /** Domain ID -> weak / normal / strong. Empty if stage 1 was not finished or for the Web version's result */
    val domainLevels: Map<String, String>,
    val answers: List<DiagnosticAnswer>,
) {
    /** Missed and "don't know" words (in answer order) */
    val missedWordIds: List<String> get() = answers.filter { !it.correct }.map { it.wordId }

    /** Stage 1 correct count per domain (the Web version's results count all answers as stage 1) */
    fun stage1Correct(domainOf: (String) -> String?): Map<String, Int> =
        answers.filter { it.stage == 1 && it.correct }.groupingBy { domainOf(it.wordId) ?: "" }.eachCount()

    fun stage1Asked(domainOf: (String) -> String?): Map<String, Int> =
        answers.filter { it.stage == 1 }.groupingBy { domainOf(it.wordId) ?: "" }.eachCount()

    companion object {
        const val PREFIX = "LQD2."
        private val json = Json { ignoreUnknownKeys = true }

        /** Read the result string from the diagnostic HTML. Throws IllegalArgumentException if it is not valid */
        fun parse(text: String): DiagnosticResult {
            val t = text.trim().filterNot { it.isWhitespace() }
            require(t.startsWith(PREFIX)) { "The result must start with $PREFIX" }
            val bytes = try {
                Base64.getDecoder().decode(t.removePrefix(PREFIX))
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("The result text is damaged (not valid base64)", e)
            }
            val obj: JsonObject = try {
                json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
            } catch (e: Exception) {
                throw IllegalArgumentException("The result text is damaged (not valid JSON)", e)
            }
            require(obj["v"]?.jsonPrimitive?.intOrNull == 2) { "Unsupported result version" }
            val sessionId = obj["sessionId"]?.jsonPrimitive?.contentOrNull
            require(!sessionId.isNullOrBlank()) { "The result has no session ID" }
            val levels = (obj["domainLevels"] as? JsonObject)?.mapValues { it.value.jsonPrimitive.content } ?: emptyMap()
            val answers = (obj["answers"] as? JsonArray ?: JsonArray(emptyList())).map { el ->
                val a = el.jsonArray
                require(a.size == 3) { "Invalid answer format" }
                val stage = a[1].jsonPrimitive.intOrNull
                require(stage == 1 || stage == 2) { "Invalid stage" }
                DiagnosticAnswer(a[0].jsonPrimitive.content, stage, a[2].jsonPrimitive.content)
            }
            return DiagnosticResult(
                sessionId = sessionId,
                source = "html",
                takenAt = obj["takenAt"]?.jsonPrimitive?.contentOrNull,
                finished = obj["finished"]?.jsonPrimitive?.booleanOrNull ?: false,
                domainLevels = levels,
                answers = answers,
            )
        }
    }
}
