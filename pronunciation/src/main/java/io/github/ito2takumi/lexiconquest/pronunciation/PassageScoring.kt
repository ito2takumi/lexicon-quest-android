package io.github.ito2takumi.lexiconquest.pronunciation

/**
 * Combines the segment results of a passage (SPEC 7.2.2). Azure compares each segment with the whole
 * reference text, so its Omission marks are dropped and the words are aligned with the reference here.
 */
object PassageScoring {
    private val WORD = Regex("[A-Za-z']+")

    fun referenceWords(text: String): List<String> =
        WORD.findAll(text).map { it.value.trim('\'') }.filter { it.isNotEmpty() }.toList()

    private fun norm(w: String) = w.lowercase().filter { it.isLetter() || it == '\'' }.trim('\'')

    /**
     * Reference order, one entry per reference word (recognized: its scores; missing: Omission with 0),
     * with unmatched recognized words placed where they were spoken as Insertion. Longest common subsequence.
     */
    fun align(reference: List<String>, spoken: List<WordScore>): List<WordScore> {
        val heard = spoken.filter { it.errorType != "Omission" }
        val a = reference.map(::norm)
        val b = heard.map { norm(it.word) }
        val n = a.size
        val m = b.size
        val lcs = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) {
            lcs[i][j] = if (a[i] == b[j]) lcs[i + 1][j + 1] + 1 else maxOf(lcs[i + 1][j], lcs[i][j + 1])
        }
        val out = ArrayList<WordScore>(n + m)
        var i = 0
        var j = 0
        while (i < n || j < m) {
            when {
                i < n && j < m && a[i] == b[j] -> {
                    out += heard[j].copy(word = reference[i], errorType = if (heard[j].errorType == "Insertion") "None" else heard[j].errorType)
                    i++; j++
                }
                j < m && (i == n || lcs[i][j + 1] >= lcs[i + 1][j]) -> {
                    out += heard[j].copy(errorType = "Insertion")
                    j++
                }
                else -> {
                    out += WordScore(reference[i], 0.0, "Omission", emptyList())
                    i++
                }
            }
        }
        return out
    }

    /** One result for the whole passage. Azure's overall scores are averaged, weighted by each segment's word count */
    fun combine(referenceText: String, segments: List<AssessmentResult>, recordedSec: Double): AssessmentResult {
        val words = align(referenceWords(referenceText), segments.flatMap { it.words })
        val weights = segments.map { s -> s.words.count { it.errorType != "Omission" && it.errorType != "Insertion" }.coerceAtLeast(1) }
        val total = weights.sum().toDouble()
        fun avg(f: (AssessmentResult) -> Double) = segments.indices.sumOf { f(segments[it]) * weights[it] } / total
        val refCount = words.count { it.errorType != "Insertion" }
        val spokenCount = words.count { it.errorType != "Insertion" && it.errorType != "Omission" }
        return AssessmentResult(
            recognizedText = segments.joinToString(" ") { it.recognizedText },
            accuracy = avg { it.accuracy },
            fluency = avg { it.fluency },
            // Completeness from the alignment: share of the reference words that were spoken
            completeness = if (refCount == 0) 0.0 else 100.0 * spokenCount / refCount,
            pronunciation = avg { it.pronunciation },
            words = words,
            durationSec = segments.sumOf { it.durationSec },
            recordedSec = recordedSec,
        )
    }
}
