package io.github.ito2takumi.lexiconquest.core.rewards

import org.junit.Assert.assertEquals
import org.junit.Test

class RewardsTest {
    @Test
    fun firstLessonStartsStreak() {
        val s = Streak.onLessonComplete(StreakState(), 100)
        assertEquals(StreakState(streak = 1, best = 1, lastActiveDay = 100), s)
    }

    @Test
    fun sameDayDoesNotChangeStreak() {
        val s = StreakState(streak = 3, best = 3, lastActiveDay = 100)
        assertEquals(s, Streak.onLessonComplete(s, 100))
    }

    @Test
    fun nextDayIncrements() {
        val s = Streak.onLessonComplete(StreakState(streak = 3, best = 3, lastActiveDay = 99), 100)
        assertEquals(4, s.streak)
        assertEquals(4, s.best)
    }

    @Test
    fun gapOfTwoWithFreezeUsesFreeze() {
        val s = Streak.onLessonComplete(StreakState(streak = 3, best = 5, lastActiveDay = 98, freezeCount = 1), 100)
        assertEquals(4, s.streak)
        assertEquals(0, s.freezeCount)
    }

    @Test
    fun gapOfTwoWithoutFreezeResets() {
        val s = Streak.onLessonComplete(StreakState(streak = 3, best = 5, lastActiveDay = 98), 100)
        assertEquals(1, s.streak)
        assertEquals(5, s.best)
    }

    @Test
    fun gapOfThreeResetsEvenWithFreeze() {
        val s = Streak.onLessonComplete(StreakState(streak = 3, best = 5, lastActiveDay = 97, freezeCount = 2), 100)
        assertEquals(1, s.streak)
        assertEquals(2, s.freezeCount)
    }

    @Test
    fun freezeGrantedOnceAtThresholdAndCapped() {
        val s = Streak.onLessonComplete(StreakState(streak = 6, best = 6, lastActiveDay = 99, freezeCount = 2), 100)
        assertEquals(7, s.best)
        assertEquals(setOf("st7"), s.grantedFreezeKeys)
        assertEquals(2, s.freezeCount) // capped at 2
        val again = Streak.onLessonComplete(s.copy(freezeCount = 0), 101)
        assertEquals(0, again.freezeCount) // st7 is not granted twice
    }

    @Test
    fun displayStreakRules() {
        val s = StreakState(streak = 5, best = 5, lastActiveDay = 100)
        assertEquals(5, Streak.display(s, 100))
        assertEquals(5, Streak.display(s, 101))
        assertEquals(0, Streak.display(s, 102))
        assertEquals(5, Streak.display(s.copy(freezeCount = 1), 102))
        assertEquals(0, Streak.display(s.copy(freezeCount = 1), 103))
        assertEquals(0, Streak.display(StreakState(), 100))
    }

    @Test
    fun xp() {
        assertEquals(20, Xp.lesson(5))
        assertEquals(10, Xp.lesson(0))
        assertEquals(30, Xp.CHECKPOINT)
    }
}
