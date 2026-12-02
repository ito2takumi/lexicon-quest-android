package io.github.ito2takumi.lexiconquest.pronunciation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class DrillTest {
    private val day = Mastery.DAY_MS

    private fun item(state: ItemState, passes: Int = 0, dueAt: Long = 0, word: String = "ship", arpa: String = "IH", updatedAt: Long = 0) =
        PracticeItem(word, arpa, passes, state, dueAt, updatedAt)

    @Test
    fun aFirstGoodTryIsNotTracked() {
        assertNull(Mastery.apply(null, "ship", "IH", 95.0, 0))
        assertEquals(ItemState.LEARNING, Mastery.apply(null, "ship", "IH", 70.0, 0)!!.state)
    }

    @Test
    fun twoPassesInTotalNotInARow() {
        var it = Mastery.apply(null, "ship", "IH", 60.0, 0)!!
        it = Mastery.apply(it, "ship", "IH", 92.0, 1)!!
        assertEquals(1, it.passes)
        it = Mastery.apply(it, "ship", "IH", 50.0, 2)!! // a fail while learning keeps the passes
        assertEquals(1, it.passes)
        it = Mastery.apply(it, "ship", "IH", 90.0, 3)!!
        assertEquals(ItemState.CHECK7, it.state)
        assertEquals(3 + 7 * day, it.dueAt)
    }

    @Test
    fun checksAfter7And30DaysThenDone() {
        var it = item(ItemState.CHECK7, passes = 2, dueAt = 10)
        assertEquals(ItemState.CHECK7, Mastery.apply(it, "ship", "IH", 95.0, 5)!!.state) // too early: no change
        it = Mastery.apply(it, "ship", "IH", 95.0, 10)!!
        assertEquals(ItemState.CHECK30, it.state)
        assertEquals(10 + 30 * day, it.dueAt)
        it = Mastery.apply(it, "ship", "IH", 95.0, 10 + 30 * day)!!
        assertEquals(ItemState.DONE, it.state)
    }

    @Test
    fun aFailedCheckGoesBackToLearning() {
        val it = Mastery.apply(item(ItemState.CHECK30, passes = 2, dueAt = 10), "ship", "IH", 80.0, 20)!!
        assertEquals(ItemState.LEARNING, it.state)
        assertEquals(0, it.passes)
        assertEquals(0, it.dueAt)
    }

    @Test
    fun positionsOfThePhoneme() {
        assertEquals(setOf(Slot.INITIAL, Slot.FINAL), Drill.positions(listOf("TH", "IH", "TH"), "TH"))
        assertEquals(setOf(Slot.MEDIAL), Drill.positions(listOf("M", "AW", "TH", "S"), "TH"))
    }

    private val list = PracticeWordList(
        listOf(
            PracticeWord("think", listOf("TH", "IH", "NG", "K")),
            PracticeWord("thin", listOf("TH", "IH", "N")),
            PracticeWord("method", listOf("M", "EH", "TH", "AH", "D")),
            PracticeWord("path", listOf("P", "AE", "TH")),
            PracticeWord("sink", listOf("S", "IH", "NG", "K")),
            PracticeWord("ship", listOf("SH", "IH", "P")),
        ),
        listOf(MinimalPair("think", "sink", "TH", "S")),
    )

    @Test
    fun setOrderChecksLearningPositionsPair() {
        val items = listOf(
            item(ItemState.CHECK7, dueAt = 5, word = "ship", arpa = "IH"),
            item(ItemState.CHECK7, dueAt = 99, word = "path", arpa = "TH"), // not due yet
            item(ItemState.LEARNING, word = "method", arpa = "TH"),
        )
        val set = Drill.buildSet(list, "TH", items, now = 10, confusedWith = "S", practiced = setOf("thin"), random = Random(1))
        assertEquals(listOf(Slot.CHECK, Slot.LEARNING), set.take(2).map { it.slot })
        assertEquals(listOf("ship", "method"), set.take(2).map { it.word.word })
        // tracked words (path) are not offered as new words; the not-yet-practiced "think" is chosen over "thin"
        val initial = set.single { it.slot == Slot.INITIAL }
        assertEquals("think", initial.word.word)
        assertTrue(set.none { it.slot == Slot.FINAL }) // "path" is tracked, so no final-position word is left
        // think is used already, so its pair cannot be added
        assertTrue(set.none { it.slot == Slot.PAIR })
        assertEquals(set.size, set.map { it.word.word }.toSet().size)
    }

    @Test
    fun minimalPairAddsBothWords() {
        val set = Drill.buildSet(PracticeWordList(list.words.filter { it.word == "think" }, list.pairs),
            "S", emptyList(), 0, "TH", emptySet(), Random(2))
        val pair = set.filter { it.slot == Slot.PAIR }
        assertEquals(listOf("sink" to "S", "think" to "TH"), pair.map { it.word.word to it.target }.sortedBy { it.first })
    }

    @Test
    fun parsesTheBundledList() {
        val l = PracticeWordList.parse(File("src/main/assets/practice_words.json").readText())
        assertTrue(l.words.size > 1000)
        assertEquals(listOf("TH", "IH", "NG", "K"), l.lookup("Think").phones)
        assertEquals("θɪŋk", l.lookup("think").ipa)
        assertTrue(l.pairs.any { it.a == "ship" && it.b == "sheep" })
    }
}
