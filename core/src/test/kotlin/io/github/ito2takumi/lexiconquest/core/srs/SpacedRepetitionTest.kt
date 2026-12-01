package io.github.ito2takumi.lexiconquest.core.srs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpacedRepetitionTest {
    private val sr = SpacedRepetition

    @Test
    fun exposeRegistersNewKey() {
        assertEquals(ReviewState(100, 0, 101), sr.expose(null, 100))
    }

    @Test
    fun exposeIgnoresKeyInProgress() {
        assertNull(sr.expose(ReviewState(90, 3, 105), 100))
    }

    @Test
    fun exposeRestartsFinishedKey() {
        assertEquals(ReviewState(100, 0, 101), sr.expose(ReviewState(50, 5, 70), 100))
    }

    @Test
    fun reviewCorrectOnTimeFollowsOffsets() {
        // Registered on day 100 -> due 101. Answered correctly on day 101: stage 1, due = max(100+2, 101+2-1) = 102
        val s1 = sr.reviewCorrect(ReviewState(100, 0, 101), 101)!!
        assertEquals(ReviewState(100, 1, 102), s1)
        // Day 102: stage 2, due = max(100+4, 102+4-2) = 104
        val s2 = sr.reviewCorrect(s1, 102)!!
        assertEquals(ReviewState(100, 2, 104), s2)
    }

    @Test
    fun reviewCorrectLateUsesTodayBasedInterval() {
        // Stage 2 answered late on day 120: due = max(100+7, 120+7-4) = 123
        assertEquals(ReviewState(100, 3, 123), sr.reviewCorrect(ReviewState(100, 2, 104), 120))
    }

    @Test
    fun reviewCorrectToStageFiveLeavesReview() {
        val done = sr.reviewCorrect(ReviewState(100, 4, 112), 112)!!
        assertEquals(5, done.stage)
        assertEquals(emptyList<String>(), sr.dueList(mapOf("el:x" to done), "el:", 999))
        assertNull(sr.reviewCorrect(done, 120))
    }

    @Test
    fun reviewCorrectOnUnknownKeyDoesNothing() {
        assertNull(sr.reviewCorrect(null, 100))
    }

    @Test
    fun dueListFiltersSortsByDueThenStage() {
        val items = mapOf(
            "el:a" to ReviewState(1, 2, 10),
            "el:b" to ReviewState(1, 0, 8),
            "el:c" to ReviewState(1, 1, 10),
            "el:d" to ReviewState(1, 0, 11), // not due yet
            "wd:e" to ReviewState(1, 0, 5), // different kind
        )
        assertEquals(listOf("el:b", "el:c", "el:a"), sr.dueList(items, "el:", 10))
        assertEquals(listOf("wd:e"), sr.dueList(items, "wd:", 10))
    }
}
