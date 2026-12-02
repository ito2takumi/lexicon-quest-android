package io.github.ito2takumi.lexiconquest.pronunciation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StrictScoreTest {
    private fun p(ph: String, acc: Double, vararg nb: Pair<String, Double>) = PhonemeScore(ph, acc, nb.toList())

    @Test
    fun misheardPhonemeIsCapped() {
        assertEquals(60.0, StrictScore.phoneme(p("ɹ", 85.0, "l" to 90.0, "ɹ" to 85.0)), 0.0)
        assertEquals(40.0, StrictScore.phoneme(p("ɹ", 40.0, "l" to 90.0)), 0.0)
        assertEquals(85.0, StrictScore.phoneme(p("ɹ", 85.0, "ɹ" to 85.0)), 0.0)
        assertEquals(85.0, StrictScore.phoneme(p("ɹ", 85.0)), 0.0) // no N-best
    }

    @Test
    fun spellingVariantsOfTheSamePhonemeAreNotErrors() {
        assertNull(StrictScore.misheardAs(p("ʌ", 80.0, "ə" to 82.0)))
        assertNull(StrictScore.misheardAs(p("ɝ", 80.0, "ɚ" to 82.0)))
        assertEquals("ʔ", StrictScore.misheardAs(p("t", 80.0, "ʔ" to 82.0)))
    }

    @Test
    fun wordIsItsWeakestPhoneme() {
        val w = WordScore("very", 88.0, "None", listOf(p("v", 95.0), p("ɛ", 92.0, "ɛ" to 92.0), p("ɹ", 85.0, "l" to 86.0), p("i", 97.0)))
        assertEquals(60.0, StrictScore.word(w), 0.0)
        assertEquals(30.0, StrictScore.word(WordScore("the", 30.0, "Omission", emptyList())), 0.0)
    }

    @Test
    fun overallSkipsInsertions() {
        val r = AssessmentResult(
            "", 0.0, 0.0, 0.0, 0.0,
            listOf(
                WordScore("a", 90.0, "None", listOf(p("ə", 90.0))),
                WordScore("b", 70.0, "None", listOf(p("b", 70.0))),
                WordScore("uh", 0.0, "Insertion", emptyList()),
            ),
            durationSec = 1.0,
        )
        assertEquals(80.0, StrictScore.overall(r), 0.0)
    }
}
