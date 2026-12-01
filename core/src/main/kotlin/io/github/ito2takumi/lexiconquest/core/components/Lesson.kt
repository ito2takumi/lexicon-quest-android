package io.github.ito2takumi.lexiconquest.core.components

enum class LessonMode { UNIT, CHECKPOINT, REVIEW }

enum class LessonStatus { IN_PROGRESS, COMPLETED, FAILED }

data class LessonSlot(val question: Question, val isRetry: Boolean)

/** Change to the review state caused by answering. */
sealed interface ReviewEffect {
    val key: String

    /** Register (expose) */
    data class Expose(override val key: String) : ReviewEffect

    /** Correct answer in a review (advance the stage) */
    data class ReviewCorrect(override val key: String) : ReviewEffect
}

/** State of one lesson. Kept immutable; Lesson's functions return a new state. */
data class LessonState(
    val mode: LessonMode,
    val slots: List<LessonSlot>,
    val startHearts: Int,
    val hearts: Int,
    val index: Int = 0,
    val correctCount: Int = 0,
    val selected: Int? = null,
    /** null = not checked yet, true = correct, false = wrong */
    val answeredCorrectly: Boolean? = null,
    val status: LessonStatus = LessonStatus.IN_PROGRESS,
    /** Number of questions at the start (retries not counted) */
    val initialCount: Int = slots.size,
) {
    val current: LessonSlot get() = slots[index]
    val progress: Float get() = if (slots.isEmpty()) 1f else index.toFloat() / slots.size

    /** Accuracy on the result screen (same formula as the Web version) */
    val accuracyPercent: Int
        get() = Math.round(initialCount * 100f / (initialCount + startHearts - hearts))
}

/** Lesson progression rules (SPEC 6.2, 6.4). */
object Lesson {
    const val HEARTS = 5
    const val CHECKPOINT_HEARTS = 4

    fun start(mode: LessonMode, questions: List<Question>): LessonState {
        require(questions.isNotEmpty()) { "no questions" }
        val h = if (mode == LessonMode.CHECKPOINT) CHECKPOINT_HEARTS else HEARTS
        return LessonState(mode, questions.map { LessonSlot(it, isRetry = false) }, startHearts = h, hearts = h)
    }

    fun select(s: LessonState, option: Int): LessonState =
        if (s.answeredCorrectly != null || s.status != LessonStatus.IN_PROGRESS) s else s.copy(selected = option)

    /** "Check". Returns the new state and the change to the review state (null if none). */
    fun check(s: LessonState): Pair<LessonState, ReviewEffect?> {
        val sel = s.selected
        if (sel == null || s.answeredCorrectly != null || s.status != LessonStatus.IN_PROGRESS) return s to null
        val slot = s.current
        val ok = slot.question.options[sel] == slot.question.correct
        val effect: ReviewEffect? = when {
            slot.isRetry -> null
            s.mode == LessonMode.REVIEW -> if (ok) ReviewEffect.ReviewCorrect(slot.question.reviewKey) else null
            else -> ReviewEffect.Expose(slot.question.reviewKey)
        }
        if (ok) return s.copy(answeredCorrectly = true, correctCount = s.correctCount + 1) to effect
        // Wrong: lose a heart. Outside checkpoints, re-ask it once at the end
        val slots = if (!slot.isRetry && s.mode != LessonMode.CHECKPOINT) s.slots + slot.copy(isRetry = true) else s.slots
        return s.copy(answeredCorrectly = false, hearts = s.hearts - 1, slots = slots) to effect
    }

    /** "Next". Fails if hearts are 0; completes after the last question. */
    fun next(s: LessonState): LessonState {
        if (s.answeredCorrectly == null || s.status != LessonStatus.IN_PROGRESS) return s
        if (s.hearts <= 0) return s.copy(status = LessonStatus.FAILED)
        val i = s.index + 1
        return if (i >= s.slots.size) {
            s.copy(index = s.slots.size - 1, status = LessonStatus.COMPLETED)
        } else {
            s.copy(index = i, selected = null, answeredCorrectly = null)
        }
    }
}

/** Level unlocking and checkpoint passing (SPEC 6.2). */
object Progression {
    const val MAX_COMPLETIONS = 5

    fun isLevelOpen(level: Int, passedCheckpoints: Set<Int>): Boolean = level == 1 || (level - 1) in passedCheckpoints

    /** Passing level L's checkpoint passes all levels 1..L (skipping ahead) */
    fun levelsPassedBy(level: Int): Set<Int> = (1..level).toSet()

    fun nextCompletions(current: Int): Int = minOf(MAX_COMPLETIONS, current + 1)
}
