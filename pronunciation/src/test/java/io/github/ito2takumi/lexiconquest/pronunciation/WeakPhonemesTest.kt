package io.github.ito2takumi.lexiconquest.pronunciation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeakPhonemesTest {
    private fun s(acc: Double, heard: String = "", word: String = "red", at: Long = 0) =
        PhonemeSample("R", word, "ɹ", acc, heard, at)

    @Test
    fun strictScoreCapsMisheardSamples() {
        assertEquals(60.0, s(95.0, heard = "l").strict, 0.0)
        assertEquals(95.0, s(95.0).strict, 0.0)
    }

    @Test
    fun recentWindowDecidesWeakness() {
        // newest first: 10 recent samples averaging 70, 10 older ones at 100
        val samples = List(5) { s(60.0, heard = "l") } + List(5) { s(80.0) } + List(10) { s(100.0) }
        val st = WeakPhonemes.stats(mapOf("R" to samples)).single()
        assertEquals(70.0, st.recentAvg, 0.001)
        assertEquals(100.0, st.previousAvg!!, 0.001)
        assertTrue(st.isWeak)
        assertEquals(listOf("l" to 5), st.confusions)
        assertEquals(5, st.recentErrors.size)
        assertEquals("ɹ", st.ipa)
    }

    @Test
    fun goodPhonemeIsNotWeakAndHasNoPrevious() {
        val st = WeakPhonemes.stats(mapOf("R" to List(3) { s(90.0) })).single()
        assertFalse(st.isWeak)
        assertNull(st.previousAvg)
        assertEquals(3, st.recentCount)
    }

    @Test
    fun sortedWorstFirstAndEmptyLeftOut() {
        val stats = WeakPhonemes.stats(mapOf(
            "R" to listOf(s(90.0)),
            "TH" to listOf(PhonemeSample("TH", "think", "θ", 40.0, "s", 0)),
            "V" to emptyList(),
        ))
        assertEquals(listOf("TH", "R"), stats.map { it.arpabet })
        assertEquals(setOf("TH"), WeakPhonemes.weakSet(stats))
    }
}
