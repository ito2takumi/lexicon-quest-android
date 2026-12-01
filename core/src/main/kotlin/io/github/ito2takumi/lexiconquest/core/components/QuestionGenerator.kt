package io.github.ito2takumi.lexiconquest.core.components

import io.github.ito2takumi.lexiconquest.core.quiz.QuizQuestion
import kotlin.random.Random

/** The 6 question types (SPEC 6.2). */
enum class QuestionType {
    /** 0: element -> meaning */
    ELEMENT_TO_MEANING,
    /** 1: meaning -> element */
    MEANING_TO_ELEMENT,
    /** 2: word with the element blanked (with its gloss) -> element */
    COMPLETE_WORD,
    /** 3: word -> meaning */
    WORD_TO_MEANING,
    /** 4: meaning -> word */
    MEANING_TO_WORD,
    /** 5: "Which word contains an element meaning ...?" -> word */
    WORD_WITH_ELEMENT_MEANING,
}

data class Question(
    val type: QuestionType,
    val element: Element,
    val example: Example,
    /** Main prompt text (element, meaning, blanked word, word, ...) */
    val prompt: String,
    /** Supporting text (only the gloss for COMPLETE_WORD) */
    val hint: String?,
    override val options: List<String>,
    override val correct: String,
) : QuizQuestion {
    override val reviewKey: String get() = element.reviewKey
}

class QuestionGenerator(private val data: ComponentsData, private val random: Random = Random.Default) {

    /**
     * Distractor candidates: other elements of the same kind and level, excluding those whose meaning
     * starts with the same 3 characters. If fewer than 3, add same kind at other levels, then any kind
     * (a fallback to avoid running short; it does not happen with the current data).
     */
    fun distractorPool(el: Element): List<Element> {
        val level = data.levelOf(el.id)
        fun ok(x: Element) = x.id != el.id && x.meaning.take(3) != el.meaning.take(3)
        val primary = data.elements.filter { ok(it) && it.kind == el.kind && data.levelOf(it.id) == level }
            .shuffled(random)
        if (primary.size >= 3) return primary
        val sameKind = data.elements.filter { ok(it) && it.kind == el.kind && it !in primary }.shuffled(random)
        val any = data.elements.filter { ok(it) && it !in primary && it !in sameKind }.shuffled(random)
        return primary + sameKind + any
    }

    fun make(el: Element, type: QuestionType = QuestionType.entries.random(random)): Question {
        val pool = distractorPool(el)
        val ex = el.examples.random(random)
        val poolWords = pool.flatMap { it.examples }.shuffled(random)
        fun opts(correct: String, candidates: List<String>): List<String> =
            (listOf(correct) + candidates.filter { it != correct }.distinct().take(3)).shuffled(random)

        return when (type) {
            QuestionType.ELEMENT_TO_MEANING ->
                Question(type, el, ex, el.label, null, opts(el.meaning, pool.map { it.meaning }), el.meaning)
            QuestionType.MEANING_TO_ELEMENT ->
                Question(type, el, ex, el.meaning, null, opts(el.label, pool.map { it.label }), el.label)
            QuestionType.COMPLETE_WORD ->
                Question(type, el, ex, ex.blanked, ex.gloss, opts(el.label, pool.map { it.label }), el.label)
            QuestionType.WORD_TO_MEANING ->
                Question(type, el, ex, ex.word, null, opts(ex.gloss, poolWords.map { it.gloss }), ex.gloss)
            QuestionType.MEANING_TO_WORD ->
                Question(type, el, ex, ex.gloss, null, opts(ex.word, poolWords.map { it.word }), ex.word)
            QuestionType.WORD_WITH_ELEMENT_MEANING ->
                Question(type, el, ex, el.meaning, null, opts(ex.word, poolWords.map { it.word }), ex.word)
        }
    }

    /** Unit lesson: shuffle all the unit's elements twice over and use the first 12 (SPEC 6.2). */
    fun unitLesson(unit: ComponentUnit): List<Question> =
        twoRounds(data.elementsOf(unit), UNIT_QUESTIONS).map { make(it) }

    /** Checkpoint: 20 questions from all the level's elements. */
    fun checkpoint(level: Int): List<Question> =
        twoRounds(data.unitsOfLevel(level).flatMap { data.elementsOf(it) }, CHECKPOINT_QUESTIONS).map { make(it) }

    /** Review: due "el:" keys, up to 12, in the given order. Unknown IDs are skipped. */
    fun review(dueKeys: List<String>): List<Question> =
        dueKeys.asSequence()
            .mapNotNull { data.elementById[it.removePrefix("el:")] }
            .take(REVIEW_QUESTIONS)
            .map { make(it) }
            .toList()

    private fun twoRounds(els: List<Element>, n: Int): List<Element> =
        (els.shuffled(random) + els.shuffled(random)).take(n)

    companion object {
        const val UNIT_QUESTIONS = 12
        const val CHECKPOINT_QUESTIONS = 20
        const val REVIEW_QUESTIONS = 12
    }
}
