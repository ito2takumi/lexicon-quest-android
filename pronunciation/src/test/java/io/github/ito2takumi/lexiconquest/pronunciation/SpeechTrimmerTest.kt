package io.github.ito2takumi.lexiconquest.pronunciation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class SpeechTrimmerTest {
    private val rnd = Random(1)

    /** Room noise (about 50 RMS) */
    private fun quiet(ms: Int) = ShortArray(16 * ms) { (rnd.nextInt(-85, 86)).toShort() }

    /** A 200 Hz tone standing in for a voice */
    private fun voice(ms: Int) = ShortArray(16 * ms) { (5000 * sin(2 * PI * 200 * it / 16_000.0)).toInt().toShort() }

    /** Feed in 20 ms frames until the trimmer stops; returns the number of frames fed */
    private fun SpeechTrimmer.run(vararg parts: ShortArray): Int {
        val all = parts.reduce { a, b -> a + b }
        var n = 0
        all.toList().chunked(frameSamples).forEach { c ->
            if (!done) { feed(c.toShortArray()); n++ }
        }
        return n
    }

    @Test
    fun cutsSilenceAndKeepsPadding() {
        val t = SpeechTrimmer()
        val fed = t.run(quiet(1000), voice(1000), quiet(2000))
        assertTrue(t.done)
        // stops 0.8 s after the voice ends: 1000 + 1000 + 800 ms = 140 frames
        assertEquals(140, fed)
        // 1 s of voice + 0.24 s before + 0.24 s after
        assertEquals(16 * 1480, t.trimmed()!!.size)
    }

    @Test
    fun shortPauseInsidePhraseIsKept() {
        val t = SpeechTrimmer()
        t.run(quiet(500), voice(400), quiet(500), voice(400), quiet(1500))
        assertEquals(16 * (400 + 500 + 400 + 480), t.trimmed()!!.size)
    }

    @Test
    fun noSpeechSendsNothing() {
        val t = SpeechTrimmer()
        val fed = t.run(quiet(8000))
        assertTrue(t.done)
        assertEquals(300, fed) // stops after 6 s
        assertFalse(t.heardSpeech)
        assertNull(t.trimmed())
    }

    @Test
    fun aClickIsNotSpeech() {
        val t = SpeechTrimmer()
        t.run(quiet(500), voice(40), quiet(500))
        assertFalse(t.heardSpeech)
    }

    @Test
    fun passageShortensLongPausesOnly() {
        val t = SpeechTrimmer.forPassage()
        // pause of 2 s -> 0.3 s; pause of 0.4 s is kept
        t.run(quiet(500), voice(1000), quiet(2000), voice(1000), quiet(400), voice(500), quiet(4000))
        assertEquals(16 * (240 + 1000 + 300 + 1000 + 400 + 500 + 240), t.trimmed()!!.size)
    }

    @Test
    fun passageWaitsThreeSecondsOfSilence() {
        val t = SpeechTrimmer.forPassage()
        val fed = t.run(quiet(500), voice(1000), quiet(2500), voice(500), quiet(5000))
        // 500 + 1000 + 2500 + 500 + 3000 ms
        assertEquals(375, fed)
    }

    @Test
    fun stopButtonEndsRecording() {
        val t = SpeechTrimmer.forPassage()
        t.run(quiet(500), voice(500))
        assertFalse(t.done)
        t.requestStop()
        t.feed(quiet(20))
        assertTrue(t.done)
        assertEquals(16 * (240 + 500 + 20), t.trimmed()!!.size)
    }

    @Test
    fun stopsAtTheLengthLimit() {
        val t = SpeechTrimmer()
        val fed = t.run(quiet(200), voice(20_000))
        assertEquals(750, fed) // 15 s
    }
}

class PcmBytesTest {
    @Test
    fun littleEndian16Bit() {
        val b = PronunciationAssessor.toLittleEndian(shortArrayOf(0x1234, -2))
        assertEquals(listOf(0x34, 0x12, 0xfe, 0xff), b.map { it.toInt() and 0xff })
    }
}
