package io.github.ito2takumi.lexiconquest.pronunciation

import org.junit.Assert.assertEquals
import org.junit.Test

/** Reading Azure's JSON (made-up response in the same shape) */
class AssessmentParseTest {
    private val json = """
        {"RecognitionStatus":"Success","DisplayText":"Think.","NBest":[{"Display":"Think.",
         "PronunciationAssessment":{"AccuracyScore":72.0,"FluencyScore":100.0,"CompletenessScore":100.0,"PronScore":80.5},
         "Words":[{"Word":"think","PronunciationAssessment":{"AccuracyScore":72.0,"ErrorType":"Mispronunciation"},
           "Phonemes":[
             {"Phoneme":"θ","PronunciationAssessment":{"AccuracyScore":31.0,
               "NBestPhonemes":[{"Phoneme":"s","Score":88.0},{"Phoneme":"θ","Score":31.0}]}},
             {"Phoneme":"ɪ","PronunciationAssessment":{"AccuracyScore":95.0}},
             {"Phoneme":"ŋ","PronunciationAssessment":{"AccuracyScore":90.0}},
             {"Phoneme":"k","PronunciationAssessment":{"AccuracyScore":98.0}}]}]}]}
    """.trimIndent()

    @Test
    fun parsesScoresWordsPhonemesAndNBest() {
        val r = PronunciationAssessor.parse(json, 1.2)
        assertEquals("Think.", r.recognizedText)
        assertEquals(80.5, r.pronunciation, 0.001)
        assertEquals(72.0, r.accuracy, 0.001)
        val w = r.words.single()
        assertEquals("Mispronunciation", w.errorType)
        assertEquals(listOf("θ", "ɪ", "ŋ", "k"), w.phonemes.map { it.phoneme })
        assertEquals("s" to 88.0, w.phonemes[0].nBest.first())
        assertEquals(1.2, r.durationSec, 0.001)
    }

    @Test
    fun missingFieldsDefaultToZero() {
        val r = PronunciationAssessor.parse("""{"NBest":[{"Display":"x"}]}""", 0.0)
        assertEquals(0.0, r.accuracy, 0.0)
        assertEquals(emptyList<WordScore>(), r.words)
    }

    @Test
    fun azureConfigRequiresBothValues() {
        assertEquals(false, AzureConfig("", "japaneast").isSet)
        assertEquals(true, AzureConfig("k", "japaneast").isSet)
    }
}
