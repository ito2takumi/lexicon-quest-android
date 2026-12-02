package io.github.ito2takumi.lexiconquest.pronunciation

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A practice passage (SPEC 5.4) */
data class Passage(
    val id: String,
    val title: String,
    val topic: String,
    val genre: String,
    val text: String,
    val wordCount: Int,
    val phonemeCoverage: Map<String, Int>,
)

object Passages {
    fun parse(json: String): List<Passage> = Json.parseToJsonElement(json).jsonArray.map { e ->
        val o = e.jsonObject
        Passage(
            id = o["id"]!!.jsonPrimitive.content,
            title = o["title"]!!.jsonPrimitive.content,
            topic = o["topic"]!!.jsonPrimitive.content,
            genre = o["genre"]!!.jsonPrimitive.content,
            text = o["text"]!!.jsonPrimitive.content,
            wordCount = o["wordCount"]!!.jsonPrimitive.int,
            phonemeCoverage = o["phonemeCoverage"]!!.jsonObject.mapValues { it.value.jsonPrimitive.int },
        )
    }

    /** Read assets/passages.json of this module (call off the main thread) */
    fun load(context: Context): List<Passage> =
        context.assets.open("passages.json").bufferedReader(Charsets.UTF_8).use { parse(it.readText()) }

    /**
     * The next passage (SPEC 7.6): the most occurrences of the weak phonemes first, then the fewest scored
     * attempts, then file order. Never [avoid] (the one on screen) unless it is the only one.
     */
    fun pickNext(passages: List<Passage>, attemptsByText: Map<String, Int>, avoid: String?, weak: Set<String> = emptySet()): Passage? {
        val pool = passages.filter { it.id != avoid }.ifEmpty { passages }
        return pool.sortedWith(
            compareByDescending<Passage> { p -> weak.sumOf { p.phonemeCoverage[it] ?: 0 } }
                .thenBy { attemptsByText[it.text] ?: 0 },
        ).firstOrNull()
    }
}
