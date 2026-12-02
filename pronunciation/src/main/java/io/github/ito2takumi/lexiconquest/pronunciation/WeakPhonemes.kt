package io.github.ito2takumi.lexiconquest.pronunciation

import kotlin.math.min

/** One saved phoneme score (SPEC 7.2.1), as read back for the weak-sound list */
data class PhonemeSample(
    val arpabet: String,
    val word: String,
    val azure: String,
    val accuracy: Double,
    /** The phoneme heard instead ("" when the expected one was heard) */
    val heard: String,
    val at: Long,
) {
    /** The strict score (SPEC 7.5): capped when another phoneme was heard */
    val strict: Double get() = if (heard.isNotEmpty()) min(accuracy, StrictScore.MISMATCH_CAP) else accuracy
}

/** Weak-sound figures of one phoneme (SPEC 7.4-2, 7.5) */
data class PhonemeStat(
    val arpabet: String,
    /** Mean strict score of the latest [WeakPhonemes.WINDOW] samples */
    val recentAvg: Double,
    /** Mean of the [WeakPhonemes.WINDOW] samples before those, or null if there are none yet */
    val previousAvg: Double?,
    val recentCount: Int,
    val isWeak: Boolean,
    /** Phonemes heard instead in the recent samples, most frequent first */
    val confusions: List<Pair<String, Int>>,
    /** Latest mistakes (strict score below the threshold), newest first */
    val recentErrors: List<PhonemeSample>,
) {
    /** IPA as Azure writes it, for display */
    val ipa: String get() = Phonemes.ARPABET_TO_AZURE[arpabet] ?: arpabet
}

object WeakPhonemes {
    const val WINDOW = 10
    const val THRESHOLD = 90.0
    const val MAX_ERRORS = 5

    /**
     * Figures for each phoneme, given its samples newest first (up to 2 x [WINDOW] are used).
     * Sorted worst first; phonemes with no samples are left out.
     */
    fun stats(samplesByPhoneme: Map<String, List<PhonemeSample>>): List<PhonemeStat> =
        samplesByPhoneme.mapNotNull { (arpa, samples) ->
            if (samples.isEmpty()) return@mapNotNull null
            val recent = samples.take(WINDOW)
            val previous = samples.drop(WINDOW).take(WINDOW)
            val avg = recent.sumOf { it.strict } / recent.size
            PhonemeStat(
                arpabet = arpa,
                recentAvg = avg,
                previousAvg = if (previous.isEmpty()) null else previous.sumOf { it.strict } / previous.size,
                recentCount = recent.size,
                isWeak = avg < THRESHOLD,
                confusions = recent.filter { it.heard.isNotEmpty() }.groupingBy { it.heard }.eachCount()
                    .entries.sortedByDescending { it.value }.map { it.key to it.value },
                recentErrors = samples.filter { it.strict < THRESHOLD }.take(MAX_ERRORS),
            )
        }.sortedBy { it.recentAvg }

    /** ARPAbet symbols of the weak phonemes */
    fun weakSet(stats: List<PhonemeStat>): Set<String> = stats.filter { it.isWeak }.map { it.arpabet }.toSet()
}
