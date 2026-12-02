package io.github.ito2takumi.lexiconquest.pronunciation

import kotlin.math.min

/**
 * Stricter scores computed in the app, because Azure's scores run high (SPEC 7.5).
 * A phoneme heard as a different phoneme (N-best top) is capped; a word is as good as its weakest phoneme.
 */
object StrictScore {
    const val MISMATCH_CAP = 60.0

    /** Same phoneme? Compared as ARPAbet (SPEC 7.3), or as raw symbols when either is not in the table */
    fun samePhoneme(a: String, b: String): Boolean {
        val x = Phonemes.toArpabet(a)
        val y = Phonemes.toArpabet(b)
        return if (x != null && y != null) x == y else a == b
    }

    /** The phoneme Azure heard instead of the expected one, or null if it heard the expected one */
    fun misheardAs(p: PhonemeScore): String? {
        val top = p.nBest.firstOrNull()?.first ?: return null
        return if (samePhoneme(top, p.phoneme)) null else top
    }

    fun phoneme(p: PhonemeScore): Double =
        if (misheardAs(p) != null) min(p.accuracy, MISMATCH_CAP) else p.accuracy

    fun word(w: WordScore): Double =
        if (w.phonemes.isEmpty()) w.accuracy else w.phonemes.minOf { phoneme(it) }

    /** Mean over the reference words (inserted words excluded) */
    fun overall(r: AssessmentResult): Double {
        val ws = r.words.filter { it.errorType != "Insertion" }
        return if (ws.isEmpty()) 0.0 else ws.sumOf { word(it) } / ws.size
    }
}
