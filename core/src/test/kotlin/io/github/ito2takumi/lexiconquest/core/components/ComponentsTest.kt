package io.github.ito2takumi.lexiconquest.core.components

import io.github.ito2takumi.lexiconquest.core.quiz.Lesson
import io.github.ito2takumi.lexiconquest.core.quiz.LessonMode
import io.github.ito2takumi.lexiconquest.core.quiz.LessonState
import io.github.ito2takumi.lexiconquest.core.quiz.LessonStatus
import io.github.ito2takumi.lexiconquest.core.quiz.ReviewEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class ComponentsTest {
    private val data: ComponentsData =
        ComponentsData.parse(File("../app/src/main/assets/components.json").readText())

    @Test
    fun loadsGeneratedData() {
        assertEquals(6, data.levels.size)
        assertEquals(221, data.elements.size)
        assertEquals(data.elements.size, data.unitOfElement.size)
    }

    @Test
    fun everyExampleHasIpa() {
        val missing = data.elements.flatMap { it.examples }.filter { it.ipa.isNullOrBlank() }.map { it.word }
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun blankedReplacesBracketedPart() {
        assertEquals("＿＿＿biotic", Example("antibiotic", "[anti]biotic", "x").blanked)
    }

    @Test
    fun distractorsFollowSameKindSameLevelRule() {
        val gen = QuestionGenerator(data, Random(1))
        for (el in data.elements) {
            val pool = gen.distractorPool(el)
            assertTrue("${el.id}: too few distractors", pool.size >= 3)
            val level = data.levelOf(el.id)
            for (x in pool.take(3)) {
                assertTrue(x.id != el.id)
                assertTrue(x.meaning.take(3) != el.meaning.take(3))
                assertEquals("${el.id} vs ${x.id}", el.kind, x.kind)
                assertEquals("${el.id} vs ${x.id}", level, data.levelOf(x.id))
            }
        }
    }

    @Test
    fun everyQuestionTypeHasFourDistinctOptionsIncludingCorrect() {
        val gen = QuestionGenerator(data, Random(7))
        for (el in data.elements) for (t in QuestionType.entries) {
            val q = gen.make(el, t)
            assertEquals("${el.id} $t", 4, q.options.size)
            assertEquals(4, q.options.toSet().size)
            assertTrue(q.correct in q.options)
        }
    }

    @Test
    fun unitLessonHas12QuestionsFromTheUnit() {
        val unit = data.units.first()
        val qs = QuestionGenerator(data, Random(3)).unitLesson(unit)
        assertEquals(12, qs.size)
        assertTrue(qs.all { it.element.id in unit.elementIds })
    }

    @Test
    fun checkpointHas20QuestionsFromTheLevel() {
        val qs = QuestionGenerator(data, Random(3)).checkpoint(2)
        assertEquals(20, qs.size)
        assertTrue(qs.all { data.levelOf(it.element.id) == 2 })
    }

    @Test
    fun reviewSkipsUnknownKeysAndCapsAt12() {
        val keys = listOf("el:nope") + data.elements.take(20).map { it.reviewKey }
        val qs = QuestionGenerator(data, Random(3)).review(keys)
        assertEquals(12, qs.size)
        assertEquals(data.elements[0].id, qs[0].element.id)
    }

    // --- Lesson progression ---

    private fun questions(n: Int) = QuestionGenerator(data, Random(5)).let { g ->
        data.elements.take(n).map { g.make(it, QuestionType.ELEMENT_TO_MEANING) }
    }

    private fun answer(s: LessonState<Question>, correct: Boolean): Pair<LessonState<Question>, ReviewEffect?> {
        val q = s.current.question
        val i = q.options.indexOfFirst { (it == q.correct) == correct }
        return Lesson.check(Lesson.select(s, i))
    }

    @Test
    fun wrongAnswerLosesHeartAndIsRetriedOnceAtEnd() {
        var s = Lesson.start(LessonMode.LESSON, questions(2))
        val (s1, e1) = answer(s, correct = false)
        assertEquals(4, s1.hearts)
        assertEquals(3, s1.slots.size)
        assertTrue(s1.slots.last().isRetry)
        assertEquals(ReviewEffect.Expose(s.current.question.reviewKey), e1) // registered even when wrong
        s = Lesson.next(s1)
        s = Lesson.next(answer(s, true).first)
        // The retry question: wrong again does not add another, and no review effect
        val (s3, e3) = answer(s, correct = false)
        assertEquals(3, s3.slots.size)
        assertNull(e3)
        assertEquals(LessonStatus.COMPLETED, Lesson.next(s3).status)
    }

    @Test
    fun checkpointHasFourHeartsAndNoRetry() {
        val s = Lesson.start(LessonMode.CHECKPOINT, questions(3))
        assertEquals(4, s.hearts)
        val (s1, _) = answer(s, correct = false)
        assertEquals(3, s1.slots.size)
    }

    @Test
    fun runningOutOfHeartsFails() {
        var s = Lesson.start(LessonMode.CHECKPOINT, questions(10))
        repeat(4) {
            s = answer(s, correct = false).first
            if (it < 3) s = Lesson.next(s)
        }
        assertEquals(0, s.hearts)
        assertEquals(LessonStatus.FAILED, Lesson.next(s).status)
    }

    @Test
    fun reviewAdvancesOnlyOnCorrect() {
        val s = Lesson.start(LessonMode.REVIEW, questions(2))
        val (_, eOk) = answer(s, correct = true)
        assertEquals(ReviewEffect.ReviewCorrect(s.current.question.reviewKey), eOk)
        val (sNg, eNg) = answer(s, correct = false)
        assertNull(eNg)
        assertEquals(3, sNg.slots.size) // reviews also re-ask wrong answers (same as the Web version)
    }

    @Test
    fun cannotCheckWithoutSelectionOrTwice() {
        val s = Lesson.start(LessonMode.LESSON, questions(1))
        assertEquals(s to null, Lesson.check(s))
        val (s1, _) = answer(s, true)
        assertEquals(s1 to null, Lesson.check(s1))
        assertFalse(Lesson.next(s) != s) // cannot advance before checking
    }

    @Test
    fun progression() {
        assertTrue(Progression.isLevelOpen(1, emptySet()))
        assertFalse(Progression.isLevelOpen(3, setOf(1)))
        assertTrue(Progression.isLevelOpen(3, setOf(2)))
        assertEquals(setOf(1, 2, 3), Progression.levelsPassedBy(3))
        assertEquals(5, Progression.nextCompletions(5))
    }
}
