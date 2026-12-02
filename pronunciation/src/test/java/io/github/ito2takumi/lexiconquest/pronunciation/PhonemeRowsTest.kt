package io.github.ito2takumi.lexiconquest.pronunciation

import org.junit.Assert.assertEquals
import org.junit.Test

class PhonemeRowsTest {
    private val result = AssessmentResult(
        recognizedText = "Very uh.", accuracy = 80.0, fluency = 90.0, completeness = 100.0, pronunciation = 85.0,
        words = listOf(
            WordScore("Very", 80.0, "None", listOf(
                PhonemeScore("v", 95.0, listOf("v" to 95.0)),
                PhonemeScore("ɛ", 90.0, emptyList()),
                PhonemeScore("ɹ", 40.0, listOf("l" to 70.0, "ɹ" to 40.0)),
                PhonemeScore("ʔ", 88.0, emptyList()),
            )),
            WordScore("uh", 0.0, "Insertion", listOf(PhonemeScore("ʌ", 0.0, emptyList()))),
        ),
        durationSec = 0.8, recordedSec = 2.5,
    )

    @Test
    fun rowsKeepPositionMappingAndHeardPhoneme() {
        val rows = PronunciationStore.phonemeRows(result, attemptId = 7, at = 1000)
        assertEquals(4, rows.size) // the inserted word is skipped
        assertEquals(listOf("very"), rows.map { it.word }.distinct())
        assertEquals(listOf(0, 1, 2, 3), rows.map { it.index })
        assertEquals(listOf("V", "EH", "R", ""), rows.map { it.arpabet }) // ʔ is not in the table
        assertEquals(listOf("", "", "l", ""), rows.map { it.heard })
        assertEquals(setOf(7L), rows.map { it.attemptId }.toSet())
    }

    @Test
    fun onlyAudioThatReachedAzureCounts() {
        assertEquals(true, AssessmentException(AssessmentException.Kind.NO_SPEECH, "", 3.0).countsTowardLimit)
        assertEquals(false, AssessmentException(AssessmentException.Kind.AUTH, "", 3.0).countsTowardLimit)
        assertEquals(false, AssessmentException(AssessmentException.Kind.NOT_CONFIGURED, "").countsTowardLimit)
    }
}
