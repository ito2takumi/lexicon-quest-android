package io.github.ito2takumi.lexiconquest.pronunciation

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.random.Random

/** A word for phoneme practice with its phonemes (ARPAbet without stress) (SPEC 7.5.1) */
data class PracticeWord(val word: String, val phones: List<String>) {
    /** IPA as Azure writes it, for display ("" if the phonemes are unknown) */
    val ipa: String get() = phones.joinToString("") { Phonemes.ARPABET_TO_AZURE[it] ?: it }
}

/** Two words that differ only in one phoneme: [a] has [pa], [b] has [pb] */
data class MinimalPair(val a: String, val b: String, val pa: String, val pb: String)

class PracticeWordList(val words: List<PracticeWord>, val pairs: List<MinimalPair>) {
    private val byWord = words.associateBy { it.word }

    /** The word with its phonemes, or with none when it is not in the list (a word typed in Word practice) */
    fun lookup(word: String): PracticeWord = byWord[word.lowercase()] ?: PracticeWord(word.lowercase(), emptyList())

    companion object {
        fun parse(json: String): PracticeWordList {
            val root = Json.parseToJsonElement(json).jsonObject
            val words = root["words"]!!.jsonArray.map { e ->
                val o = e.jsonObject
                PracticeWord(o["w"]!!.jsonPrimitive.content, o["p"]!!.jsonArray.map { it.jsonPrimitive.content })
            }
            val pairs = root["pairs"]!!.jsonArray.map { e ->
                val o = e.jsonObject
                fun f(k: String) = o[k]!!.jsonPrimitive.content
                MinimalPair(f("a"), f("b"), f("pa"), f("pb"))
            }
            return PracticeWordList(words, pairs)
        }

        /** Read assets/practice_words.json of this module (call off the main thread) */
        fun load(context: Context): PracticeWordList =
            context.assets.open("practice_words.json").bufferedReader(Charsets.UTF_8).use { parse(it.readText()) }
    }
}

/** Progress of a word the learner got wrong (SPEC 7.5, 7.5.1) */
enum class ItemState { LEARNING, CHECK7, CHECK30, DONE }

data class PracticeItem(
    val word: String,
    val arpabet: String,
    val passes: Int,
    val state: ItemState,
    /** When the next check is due (epoch millis); 0 while learning */
    val dueAt: Long,
    val updatedAt: Long,
)

/** Mastery rules (SPEC 7.5): 90+ twice in total, then checks after 7 and 30 days */
object Mastery {
    const val PASS = 90.0
    const val REQUIRED_PASSES = 2
    const val DAY_MS = 86_400_000L

    /**
     * The item after one scored try of [word]. A word with no item that scores 90+ is not a mistake: null.
     * A fail in any check (or after mastery) sends the word back to learning with no passes.
     */
    fun apply(item: PracticeItem?, word: String, arpabet: String, score: Double, now: Long): PracticeItem? {
        val pass = score >= PASS
        if (item == null) {
            return if (pass) null else PracticeItem(word, arpabet, 0, ItemState.LEARNING, 0, now)
        }
        if (!pass) {
            // Learning keeps its passes (in total, not in a row); a failed check or relapse starts over
            return if (item.state == ItemState.LEARNING) item.copy(updatedAt = now)
            else item.copy(passes = 0, state = ItemState.LEARNING, dueAt = 0, updatedAt = now)
        }
        val due = now >= item.dueAt
        return when (item.state) {
            ItemState.LEARNING -> {
                val passes = item.passes + 1
                if (passes >= REQUIRED_PASSES) item.copy(passes = passes, state = ItemState.CHECK7, dueAt = now + 7 * DAY_MS, updatedAt = now)
                else item.copy(passes = passes, updatedAt = now)
            }
            ItemState.CHECK7 -> if (due) item.copy(state = ItemState.CHECK30, dueAt = now + 30 * DAY_MS, updatedAt = now) else item.copy(updatedAt = now)
            ItemState.CHECK30 -> if (due) item.copy(state = ItemState.DONE, dueAt = 0, updatedAt = now) else item.copy(updatedAt = now)
            ItemState.DONE -> item.copy(updatedAt = now)
        }
    }
}

/** Why a word is in the set (SPEC 7.5.1) */
enum class Slot { CHECK, LEARNING, INITIAL, MEDIAL, FINAL, PAIR }

data class DrillCard(val word: PracticeWord, val target: String, val slot: Slot, val pairWith: String? = null)

object Drill {
    const val MAX_CARDS = 8
    const val MAX_CHECKS = 3
    const val MAX_LEARNING = 3

    /** Positions of [target] in the word: initial, medial and/or final */
    fun positions(phones: List<String>, target: String): Set<Slot> = phones.indices.filter { phones[it] == target }.map {
        when (it) {
            0 -> Slot.INITIAL
            phones.lastIndex -> Slot.FINAL
            else -> Slot.MEDIAL
        }
    }.toSet()

    /**
     * One set for [target] (SPEC 7.5.1): due checks, then learning words of the target, then one new word per
     * position, then one minimal pair (with [confusedWith] first, if given). No word twice, at most [MAX_CARDS].
     * New words are taken from those not yet practiced ([practiced]) when possible.
     */
    fun buildSet(
        list: PracticeWordList,
        target: String,
        items: List<PracticeItem>,
        now: Long,
        confusedWith: String?,
        practiced: Set<String>,
        random: Random = Random.Default,
    ): List<DrillCard> {
        val cards = ArrayList<DrillCard>()
        val used = HashSet<String>()
        fun add(c: DrillCard) {
            if (cards.size < MAX_CARDS && used.add(c.word.word)) cards += c
        }
        items.filter { (it.state == ItemState.CHECK7 || it.state == ItemState.CHECK30) && it.dueAt <= now }
            .sortedBy { it.dueAt }.take(MAX_CHECKS)
            .forEach { add(DrillCard(list.lookup(it.word), it.arpabet, Slot.CHECK)) }
        items.filter { it.state == ItemState.LEARNING && it.arpabet == target }
            .sortedBy { it.updatedAt }.take(MAX_LEARNING)
            .forEach { add(DrillCard(list.lookup(it.word), target, Slot.LEARNING)) }
        val tracked = items.map { it.word }.toSet()
        for (slot in listOf(Slot.INITIAL, Slot.MEDIAL, Slot.FINAL)) {
            val candidates = list.words.filter { it.word !in used && it.word !in tracked && slot in positions(it.phones, target) }
            val fresh = candidates.filter { it.word !in practiced }
            (fresh.ifEmpty { candidates }).randomOrNull(random)?.let { add(DrillCard(it, target, slot)) }
        }
        val pairs = list.pairs.filter { (it.pa == target || it.pb == target) && it.a !in used && it.b !in used }
        val preferred = confusedWith?.let { c -> pairs.filter { it.pa == c || it.pb == c } }.orEmpty()
        (preferred.ifEmpty { pairs }).randomOrNull(random)?.let { p ->
            val (mine, other) = if (p.pa == target) p.a to p.b else p.b to p.a
            if (cards.size <= MAX_CARDS - 2) {
                add(DrillCard(list.lookup(mine), target, Slot.PAIR, pairWith = other))
                add(DrillCard(list.lookup(other), if (p.pa == target) p.pb else p.pa, Slot.PAIR, pairWith = mine))
            }
        }
        return cards
    }
}
