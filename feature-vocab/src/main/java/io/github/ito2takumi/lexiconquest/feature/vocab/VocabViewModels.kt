package io.github.ito2takumi.lexiconquest.feature.vocab

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.ito2takumi.lexiconquest.core.quiz.Lesson
import io.github.ito2takumi.lexiconquest.core.quiz.LessonMode
import io.github.ito2takumi.lexiconquest.core.quiz.LessonState
import io.github.ito2takumi.lexiconquest.core.quiz.LessonStatus
import io.github.ito2takumi.lexiconquest.core.quiz.ReviewEffect
import io.github.ito2takumi.lexiconquest.core.srs.ReviewState
import io.github.ito2takumi.lexiconquest.core.srs.SpacedRepetition
import io.github.ito2takumi.lexiconquest.core.vocab.DiagnosticResult
import io.github.ito2takumi.lexiconquest.core.vocab.PackEntry
import io.github.ito2takumi.lexiconquest.core.vocab.VocabData
import io.github.ito2takumi.lexiconquest.core.vocab.VocabPlanner
import io.github.ito2takumi.lexiconquest.core.vocab.VocabQuestion
import io.github.ito2takumi.lexiconquest.core.vocab.VocabQuestionGenerator
import io.github.ito2takumi.lexiconquest.core.vocab.VocabWord
import io.github.ito2takumi.lexiconquest.data.ContentRepository
import io.github.ito2takumi.lexiconquest.data.DiagnosticImport
import io.github.ito2takumi.lexiconquest.data.LessonReward
import io.github.ito2takumi.lexiconquest.data.ProgressRepository
import io.github.ito2takumi.lexiconquest.data.VocabRepository
import io.github.ito2takumi.lexiconquest.data.asUserWord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The repositories Vocabulary Lab uses (created by the app's AppContainer) */
class VocabDeps(val content: ContentRepository, val progress: ProgressRepository, val vocab: VocabRepository)

/** Per-domain diagnostic summary */
data class DomainScore(val domain: String, val name: String, val correct: Int, val asked: Int,
                       val stage1Correct: Int, val stage1Asked: Int, val level: String?)

fun summarize(data: VocabData, r: DiagnosticResult): List<DomainScore> {
    val domainOf: (String) -> String? = { data.wordById[it]?.domain }
    val weak = VocabPlanner.weakDomains(data, r)
    return data.domains.map { d ->
        val all = r.answers.filter { domainOf(it.wordId) == d.id }
        val s1 = all.filter { it.stage == 1 }
        DomainScore(d.id, d.name, all.count { it.correct }, all.size, s1.count { it.correct }, s1.size,
            r.domainLevels[d.id] ?: if (d.id in weak) "weak" else null)
    }.filter { it.asked > 0 }.sortedWith(compareBy({ it.stage1Correct }, { -it.stage1Asked }))
}

// ---------- Vocabulary Lab home ----------

data class VocabHomeState(
    val data: VocabData,
    val packs: List<PackEntry>,
    val donePackLessons: Set<String>,
    val diagnostic: DiagnosticResult?,
    val dueReviewCount: Int,
    val wordBankCount: Int,
)

class VocabHomeViewModel(deps: VocabDeps) : ViewModel() {
    val state: StateFlow<VocabHomeState?> = combine(
        flow { emit(deps.content.vocab()) },
        deps.vocab.latestDiagnostic,
        deps.vocab.donePackLessons,
        deps.vocab.wordBank,
        deps.progress.progress,
    ) { data, diag, done, bank, p ->
        VocabHomeState(
            data = data,
            packs = VocabPlanner.packList(data, diag),
            donePackLessons = done,
            diagnostic = diag,
            dueReviewCount = SpacedRepetition.dueList(p.reviews, "wd:", deps.progress.today()).size,
            wordBankCount = bank.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        fun factory(deps: VocabDeps): ViewModelProvider.Factory = viewModelFactory { initializer { VocabHomeViewModel(deps) } }
    }
}

// ---------- Vocabulary data (study cards etc.) ----------

class VocabDataViewModel(deps: VocabDeps) : ViewModel() {
    /** Built-in words plus user-added words */
    val words: StateFlow<Map<String, VocabWord>?> = combine(flow { emit(deps.content.vocab()) }, deps.vocab.wordBank) { d, bank ->
        d.wordById + bank.filter { it.wordId !in d.wordById }.associate { it.wordId to it.asUserWord() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        fun factory(deps: VocabDeps): ViewModelProvider.Factory = viewModelFactory { initializer { VocabDataViewModel(deps) } }
    }
}

// ---------- Word bank ----------

data class WordBankRow(val word: VocabWord, val stage: Int)

data class WordBankState(val rows: List<WordBankRow>, val total: Int, val due: Int, val learned: Int)

class WordBankViewModel(private val deps: VocabDeps) : ViewModel() {
    val state: StateFlow<WordBankState?> = combine(
        flow { emit(deps.content.vocab()) }, deps.vocab.wordBank, deps.progress.progress,
    ) { data, bank, p ->
        val byId = bank.associateBy { it.wordId }
        val ordered = VocabPlanner.wordBankOrder(bank.map { it.wordId }, p.reviews)
        WordBankState(
            rows = ordered.map { id ->
                val w = data.wordById[id] ?: byId.getValue(id).asUserWord()
                WordBankRow(w, p.reviews["wd:$id"]?.stage ?: 0)
            },
            total = bank.size,
            due = SpacedRepetition.dueList(p.reviews, "wd:", deps.progress.today()).size,
            learned = bank.count { (p.reviews["wd:${it.wordId}"]?.stage ?: 0) >= SpacedRepetition.DONE_STAGE },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Manual add. The meaning is required; the example must contain the word (otherwise it is not saved) */
    fun add(headword: String, definition: String, example: String) {
        if (headword.isBlank() || definition.isBlank()) return
        viewModelScope.launch { deps.vocab.addUserWord(headword, definition, example.ifBlank { null }) }
    }

    companion object {
        fun factory(deps: VocabDeps): ViewModelProvider.Factory = viewModelFactory { initializer { WordBankViewModel(deps) } }
    }
}

// ---------- Diagnostic import ----------

sealed interface ImportState {
    data object Idle : ImportState
    data class Error(val message: String) : ImportState
    data class Done(val outcome: DiagnosticImport, val result: DiagnosticResult, val scores: List<DomainScore>) : ImportState
}

class DiagnosticImportViewModel(private val deps: VocabDeps) : ViewModel() {
    private val _state = MutableStateFlow<ImportState>(ImportState.Idle)
    val state: StateFlow<ImportState> = _state.asStateFlow()

    /** Latest saved result (for the summary) */
    val latest: StateFlow<Pair<DiagnosticResult, List<DomainScore>>?> =
        combine(flow { emit(deps.content.vocab()) }, deps.vocab.latestDiagnostic) { d, r -> r?.let { it to summarize(d, it) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun import(text: String) {
        val result = try {
            DiagnosticResult.parse(text)
        } catch (e: IllegalArgumentException) {
            _state.value = ImportState.Error(e.message ?: "This text is not a valid result.")
            return
        }
        viewModelScope.launch {
            val data = deps.content.vocab()
            val outcome = deps.vocab.importDiagnostic(result) { data.wordById[it] }
            _state.value = ImportState.Done(outcome, result, summarize(data, result))
        }
    }

    companion object {
        fun factory(deps: VocabDeps): ViewModelProvider.Factory =
            viewModelFactory { initializer { DiagnosticImportViewModel(deps) } }
    }
}

// ---------- Vocabulary lesson (pack lesson / review) ----------

/** Pack lesson ([pack] and [lessonIndex]) or review (pack = null) */
data class VocabLessonRequest(val pack: PackEntry?, val lessonIndex: Int = 0)

sealed interface VocabLessonUiState {
    data object Loading : VocabLessonUiState
    data object Empty : VocabLessonUiState
    data class Active(val title: String, val lesson: LessonState<VocabQuestion>, val reward: LessonReward? = null) :
        VocabLessonUiState
}

class VocabLessonViewModel(private val deps: VocabDeps, private val request: VocabLessonRequest) : ViewModel() {
    private val _state = MutableStateFlow<VocabLessonUiState>(VocabLessonUiState.Loading)
    val state: StateFlow<VocabLessonUiState> = _state.asStateFlow()
    private val writes = Mutex()
    private val mode = if (request.pack == null) LessonMode.REVIEW else LessonMode.LESSON

    init {
        viewModelScope.launch {
            val data = deps.content.vocab()
            val userWords = deps.vocab.wordBank.first().filter { it.wordId !in data.wordById }.map { it.asUserWord() }
            val gen = VocabQuestionGenerator(data, userWords)
            val pack = request.pack
            val (title, qs) = if (pack == null) {
                val reviews: Map<String, ReviewState> = deps.progress.progress.first().reviews
                "Vocabulary Review" to gen.review(SpacedRepetition.dueList(reviews, "wd:", deps.progress.today()))
            } else {
                "${pack.title} · Lesson ${request.lessonIndex + 1}" to
                    gen.packLesson(pack.lessonWords(request.lessonIndex), pack.wordIds, pack.section == "context")
            }
            _state.value = if (qs.isEmpty()) VocabLessonUiState.Empty else VocabLessonUiState.Active(title, Lesson.start(mode, qs))
        }
    }

    fun select(i: Int) = _state.update { s -> if (s is VocabLessonUiState.Active) s.copy(lesson = Lesson.select(s.lesson, i)) else s }

    fun check() {
        val s = _state.value as? VocabLessonUiState.Active ?: return
        val (next, effect) = Lesson.check(s.lesson)
        _state.value = s.copy(lesson = next)
        if (effect != null) {
            val word = s.lesson.current.question.word
            viewModelScope.launch {
                writes.withLock {
                    deps.progress.applyReviewEffect(effect)
                    // Words met for the first time in a quiz also go into the word bank (SPEC 6.3)
                    if (effect is ReviewEffect.Expose) deps.vocab.addToWordBank(word)
                }
            }
        }
    }

    fun next() {
        val s = _state.value as? VocabLessonUiState.Active ?: return
        val next = Lesson.next(s.lesson)
        _state.value = s.copy(lesson = next)
        if (next.status == LessonStatus.COMPLETED && s.lesson.status != LessonStatus.COMPLETED) {
            viewModelScope.launch {
                val reward = writes.withLock {
                    deps.progress.completeLesson(mode, next.hearts,
                        packLesson = request.pack?.let { it.id to request.lessonIndex })
                }
                _state.update { st -> if (st is VocabLessonUiState.Active) st.copy(reward = reward) else st }
            }
        }
    }

    companion object {
        fun factory(deps: VocabDeps, request: VocabLessonRequest): ViewModelProvider.Factory =
            viewModelFactory { initializer { VocabLessonViewModel(deps, request) } }
    }
}
