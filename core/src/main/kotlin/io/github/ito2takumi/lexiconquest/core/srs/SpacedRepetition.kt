package io.github.ito2takumi.lexiconquest.core.srs

/** Review state of one key. Days are local-date epoch days (SPEC 5.5). */
data class ReviewState(val exposedDay: Int, val stage: Int, val dueDay: Int)

/** Spaced repetition (SPEC 6.4). Same as the Web version's expose / revDone / dueList. */
object SpacedRepetition {
    val OFFSETS = intArrayOf(1, 2, 4, 7, 12)
    const val DONE_STAGE = 5

    /** Register. Returns the new state if it changes, or null if it does not. */
    fun expose(current: ReviewState?, today: Int): ReviewState? {
        if (current != null && current.stage < DONE_STAGE) return null
        return ReviewState(exposedDay = today, stage = 0, dueDay = today + OFFSETS[0])
    }

    /** Correct answer in a review. Returns the new state if it changes, or null if it does not. */
    fun reviewCorrect(current: ReviewState?, today: Int): ReviewState? {
        if (current == null || current.stage >= DONE_STAGE) return null
        val c = current.stage
        val n = c + 1
        if (n >= DONE_STAGE) return current.copy(stage = n)
        val due = maxOf(current.exposedDay + OFFSETS[n], today + OFFSETS[n] - OFFSETS[c])
        return current.copy(stage = n, dueDay = due)
    }

    /** Keys that start with [prefix] ("el:" / "wd:") and are due, earliest first, then by lower stage. */
    fun dueList(items: Map<String, ReviewState>, prefix: String, today: Int): List<String> =
        items.entries
            .filter { (k, v) -> k.startsWith(prefix) && v.stage < DONE_STAGE && v.dueDay <= today }
            .sortedWith(compareBy({ it.value.dueDay }, { it.value.stage }))
            .map { it.key }
}
