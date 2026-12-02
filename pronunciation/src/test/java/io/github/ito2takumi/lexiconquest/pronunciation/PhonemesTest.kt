package io.github.ito2takumi.lexiconquest.pronunciation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhonemesTest {
    @Test
    fun confirmedDeviceOutputMapsBack() {
        // "very" = v ɛ ɹ i, "world" = w ɝ l d (seen on a real device)
        assertEquals(listOf("V", "EH", "R", "IY"), listOf("v", "ɛ", "ɹ", "i").map(Phonemes::toArpabet))
        assertEquals(listOf("W", "ER", "L", "D"), listOf("w", "ɝ", "l", "d").map(Phonemes::toArpabet))
    }

    @Test
    fun variantsMapToTheSamePhoneme() {
        assertEquals("AH", Phonemes.toArpabet("ə"))
        assertEquals("AH", Phonemes.toArpabet("ʌ"))
        assertEquals("ER", Phonemes.toArpabet("ɚ"))
        assertEquals("ER", Phonemes.toArpabet("ɜː"))
        assertEquals("R", Phonemes.toArpabet("r"))
        assertEquals("G", Phonemes.toArpabet("g"))
        assertEquals("IY", Phonemes.toArpabet("iː"))
    }

    @Test
    fun everyArpabetRoundTrips() {
        Phonemes.ARPABET_TO_AZURE.forEach { (arpa, ipa) -> assertEquals(arpa, Phonemes.toArpabet(ipa)) }
        assertEquals(39, Phonemes.ARPABET_TO_AZURE.size)
    }

    @Test
    fun unknownSymbolIsNull() {
        assertNull(Phonemes.toArpabet("ʔ"))
    }
}
