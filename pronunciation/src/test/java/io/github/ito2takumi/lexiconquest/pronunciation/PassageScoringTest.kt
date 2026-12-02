package io.github.ito2takumi.lexiconquest.pronunciation

import org.junit.Assert.assertEquals
import org.junit.Test

class PassageScoringTest {
    private fun w(word: String, acc: Double = 90.0, type: String = "None") =
        WordScore(word, acc, type, listOf(PhonemeScore("ə", acc, emptyList())))

    private fun seg(vararg ws: WordScore, acc: Double = 80.0) =
        AssessmentResult(ws.joinToString(" ") { it.word }, acc, acc, 50.0, acc, ws.toList(), durationSec = 1.0)

    @Test
    fun referenceWordsIgnorePunctuation() {
        assertEquals(listOf("Let's", "meet", "at", "ten"), PassageScoring.referenceWords("Let's meet, at ten."))
    }

    @Test
    fun missingWordsBecomeOmissionsAndExtrasInsertions() {
        val out = PassageScoring.align(
            listOf("The", "cat", "sat", "down"),
            // Azure's own Omission marks (from comparing a segment with the whole text) are ignored
            listOf(w("the"), w("um", type = "Insertion"), w("cat"), w("down"), w("again", 0.0, "Omission")),
        )
        assertEquals(listOf("The", "um", "cat", "sat", "down"), out.map { it.word })
        assertEquals(listOf("None", "Insertion", "None", "Omission", "None"), out.map { it.errorType })
        assertEquals(0.0, out[3].accuracy, 0.0)
    }

    @Test
    fun aWordAzureCalledInsertionIsKeptWhenItMatches() {
        val out = PassageScoring.align(listOf("a", "b"), listOf(w("a"), w("b", type = "Insertion")))
        assertEquals(listOf("None", "None"), out.map { it.errorType })
    }

    @Test
    fun combineWeightsSegmentsByWordCount() {
        val r = PassageScoring.combine(
            "one two three four",
            listOf(seg(w("one"), acc = 60.0), seg(w("two"), w("three"), w("four"), acc = 100.0)),
            recordedSec = 5.0,
        )
        assertEquals(90.0, r.accuracy, 0.001) // (60*1 + 100*3) / 4
        assertEquals(100.0, r.completeness, 0.001)
        assertEquals(4, r.words.size)
        assertEquals(5.0, r.recordedSec, 0.0)
        assertEquals(2.0, r.durationSec, 0.0)
    }

    @Test
    fun completenessCountsOmissions() {
        val r = PassageScoring.combine("one two three four", listOf(seg(w("one"), w("four"))), 3.0)
        assertEquals(50.0, r.completeness, 0.001)
    }
}
