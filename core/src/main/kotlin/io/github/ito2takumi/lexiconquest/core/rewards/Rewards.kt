package io.github.ito2takumi.lexiconquest.core.rewards

/** The streak part of UserStats (SPEC 5.5, 6.5). */
data class StreakState(
    val streak: Int = 0,
    val best: Int = 0,
    val lastActiveDay: Int? = null,
    val freezeCount: Int = 0,
    val grantedFreezeKeys: Set<String> = emptySet(),
)

object Streak {
    const val MAX_FREEZES = 2
    val FREEZE_THRESHOLDS = intArrayOf(7, 30, 100)

    /** Update when a lesson is completed. */
    fun onLessonComplete(s: StreakState, today: Int): StreakState {
        var st = s
        if (st.lastActiveDay != today) {
            val g = st.lastActiveDay?.let { today - it } ?: 9
            st = when {
                g == 1 -> st.copy(streak = st.streak + 1)
                g == 2 && st.freezeCount > 0 -> st.copy(streak = st.streak + 1, freezeCount = st.freezeCount - 1)
                else -> st.copy(streak = 1)
            }.copy(lastActiveDay = today)
        }
        st = st.copy(best = maxOf(st.best, st.streak))
        return grantFreezes(st)
    }

    private fun grantFreezes(s: StreakState): StreakState {
        var st = s
        for (n in FREEZE_THRESHOLDS) {
            val key = "st$n"
            if (st.best >= n && key !in st.grantedFreezeKeys) {
                st = st.copy(
                    grantedFreezeKeys = st.grantedFreezeKeys + key,
                    freezeCount = minOf(MAX_FREEZES, st.freezeCount + 1),
                )
            }
        }
        return st
    }

    /** Streak to display. 0 if it has already been broken. */
    fun display(s: StreakState, today: Int): Int {
        val last = s.lastActiveDay ?: return 0
        val g = today - last
        return if (g <= 1 || (g == 2 && s.freezeCount > 0)) s.streak else 0
    }
}

object Xp {
    const val CHECKPOINT = 30

    fun lesson(heartsLeft: Int): Int = 10 + heartsLeft * 2
}
