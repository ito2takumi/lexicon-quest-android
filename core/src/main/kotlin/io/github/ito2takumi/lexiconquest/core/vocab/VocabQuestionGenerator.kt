package io.github.ito2takumi.lexiconquest.core.vocab

import io.github.ito2takumi.lexiconquest.core.quiz.QuizQuestion
import kotlin.random.Random

/** Vocabulary question types (SPEC 6.3). */
enum class VocabQuestionType {
    /** word -> meaning */
    WORD_TO_MEANING,
    /** definition -> word */
    DEFINITION_TO_WORD,
    /** fill the blank in the example */
    CLOZE,
    /** context pack: closest paraphrase */
    PARAPHRASE,
}

data class VocabQuestion(
    val type: VocabQuestionType,
    val word: VocabWord,
    /** Main prompt text (word, definition, blanked example, the context sentence) */
    val prompt: String,
    override val options: List<String>,
    override val correct: String,
    val context: ContextItem? = null,
) : QuizQuestion {
    override val reviewKey: String get() = word.reviewKey
}

/**
 * Builds vocabulary questions. Same as the Web version's vq: distractors come first from the same pack's words,
 * then from all words. [extraWords] are words the user added to the word bank.
 */
class VocabQuestionGenerator(
    private val data: VocabData,
    private val extraWords: List<VocabWord> = emptyList(),
    private val random: Random = Random.Default,
) {
    private val allWords: List<VocabWord> = data.words + extraWords
    private val byId: Map<String, VocabWord> = allWords.associateBy { it.id }

    fun word(id: String): VocabWord? = byId[id]

    fun make(word: VocabWord, packWords: List<VocabWord>, type: VocabQuestionType? = null): VocabQuestion {
        val ctx = data.contextByWordId[word.id]
        if (ctx != null && (type == null || type == VocabQuestionType.PARAPHRASE)) {
            return VocabQuestion(VocabQuestionType.PARAPHRASE, word, ctx.sentence,
                (listOf(ctx.correct) + ctx.distractors).shuffled(random), ctx.correct, ctx)
        }
        val pool = packWords.filter { it.id != word.id }.shuffled(random) +
            allWords.filter { it.id != word.id }.shuffled(random)
        fun opts(correct: String, get: (VocabWord) -> String): List<String> =
            (listOf(correct) + pool.asSequence().map(get).filter { it.isNotBlank() && it != correct }.distinct().take(3))
                .shuffled(random)
        val types = buildList {
            add(VocabQuestionType.WORD_TO_MEANING)
            add(VocabQuestionType.DEFINITION_TO_WORD)
            if (word.example != null) add(VocabQuestionType.CLOZE)
        }
        val t = type?.takeIf { it in types } ?: types.random(random)
        return when (t) {
            VocabQuestionType.WORD_TO_MEANING ->
                VocabQuestion(t, word, word.headword, opts(word.definition) { it.definition }, word.definition)
            VocabQuestionType.DEFINITION_TO_WORD ->
                VocabQuestion(t, word, word.definition, opts(word.headword) { it.headword }, word.headword)
            else ->
                VocabQuestion(VocabQuestionType.CLOZE, word, blankOut(word.example!!),
                    opts(word.headword) { it.headword }, word.headword)
        }
    }

    /** Pack lesson: each word twice (context packs: once) */
    fun packLesson(lessonWordIds: List<String>, packWordIds: List<String>, isContext: Boolean): List<VocabQuestion> {
        val ws = lessonWordIds.mapNotNull { byId[it] }
        val packWords = packWordIds.mapNotNull { byId[it] }
        val items = if (isContext) ws.shuffled(random) else ws.shuffled(random) + ws.shuffled(random)
        return items.map { make(it, packWords) }
    }

    /** Review: due "wd:" keys, up to 12, in the given order */
    fun review(dueKeys: List<String>): List<VocabQuestion> =
        dueKeys.asSequence().mapNotNull { byId[it.removePrefix("wd:")] }.take(REVIEW_QUESTIONS)
            .map { make(it, emptyList()) }.toList()

    companion object {
        const val REVIEW_QUESTIONS = 12
    }
}
