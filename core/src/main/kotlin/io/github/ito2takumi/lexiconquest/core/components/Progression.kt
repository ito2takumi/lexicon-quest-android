package io.github.ito2takumi.lexiconquest.core.components

/** Level unlocking and checkpoint passing (SPEC 6.2). */
object Progression {
    const val MAX_COMPLETIONS = 5

    fun isLevelOpen(level: Int, passedCheckpoints: Set<Int>): Boolean = level == 1 || (level - 1) in passedCheckpoints

    /** Passing level L's checkpoint passes all levels 1..L (skipping ahead) */
    fun levelsPassedBy(level: Int): Set<Int> = (1..level).toSet()

    fun nextCompletions(current: Int): Int = minOf(MAX_COMPLETIONS, current + 1)
}
