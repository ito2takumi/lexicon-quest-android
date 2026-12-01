package io.github.ito2takumi.lexiconquest.feature.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.ito2takumi.lexiconquest.core.components.ComponentsData
import io.github.ito2takumi.lexiconquest.core.quiz.Lesson
import io.github.ito2takumi.lexiconquest.core.quiz.LessonMode
import io.github.ito2takumi.lexiconquest.core.quiz.LessonState
import io.github.ito2takumi.lexiconquest.core.quiz.LessonStatus
import io.github.ito2takumi.lexiconquest.core.components.Question
import io.github.ito2takumi.lexiconquest.core.components.QuestionGenerator
import io.github.ito2takumi.lexiconquest.core.srs.SpacedRepetition
import io.github.ito2takumi.lexiconquest.data.ContentRepository
import io.github.ito2takumi.lexiconquest.data.LessonReward
import io.github.ito2takumi.lexiconquest.data.ProgressRepository
import io.github.ito2takumi.lexiconquest.data.ProgressSnapshot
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

/** Which lesson to start. */
data class LessonRequest(val mode: LessonMode, val unitId: String? = null, val level: Int? = null)

// ---------- Word Components home (level and unit list) ----------

data class ComponentsHomeState(
    val data: ComponentsData,
    val progress: ProgressSnapshot,
    val dueReviewCount: Int,
)

class ComponentsHomeViewModel(content: ContentRepository, progress: ProgressRepository) : ViewModel() {
    val state: StateFlow<ComponentsHomeState?> =
        combine(flow { emit(content.components()) }, progress.progress) { data, p ->
            ComponentsHomeState(data, p, SpacedRepetition.dueList(p.reviews, "el:", progress.today()).size)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        fun factory(content: ContentRepository, progress: ProgressRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { ComponentsHomeViewModel(content, progress) } }
    }
}

// ---------- Glossary ----------

class GlossaryViewModel(content: ContentRepository) : ViewModel() {
    val data: StateFlow<ComponentsData?> =
        flow { emit(content.components()) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    companion object {
        fun factory(content: ContentRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { GlossaryViewModel(content) } }
    }
}

// ---------- Lesson ----------

sealed interface LessonUiState {
    data object Loading : LessonUiState
    /** No questions to ask (e.g. nothing due for review) */
    data object Empty : LessonUiState
    data class Active(
        val title: String,
        val lesson: LessonState<Question>,
        /** Set once saving at completion is done */
        val reward: LessonReward? = null,
    ) : LessonUiState
}

class LessonViewModel(
    private val content: ContentRepository,
    private val progress: ProgressRepository,
    private val request: LessonRequest,
) : ViewModel() {
    private val _state = MutableStateFlow<LessonUiState>(LessonUiState.Loading)
    val state: StateFlow<LessonUiState> = _state.asStateFlow()

    /** Save in the order answered (FIFO) */
    private val writes = Mutex()

    init {
        viewModelScope.launch { start() }
    }

    private suspend fun start() {
        val data = content.components()
        val gen = QuestionGenerator(data)
        val (title, questions) = when (request.mode) {
            LessonMode.LESSON -> {
                val unit = data.units.first { it.id == request.unitId }
                unit.title to gen.unitLesson(unit)
            }
            LessonMode.CHECKPOINT -> {
                val level = requireNotNull(request.level)
                "Level $level checkpoint" to gen.checkpoint(level)
            }
            LessonMode.REVIEW -> {
                val snap = progress.progress.first()
                "Component Review" to gen.review(SpacedRepetition.dueList(snap.reviews, "el:", progress.today()))
            }
        }
        _state.value = if (questions.isEmpty()) {
            LessonUiState.Empty
        } else {
            LessonUiState.Active(title, Lesson.start(request.mode, questions))
        }
    }

    private inline fun updateLesson(f: (LessonState<Question>) -> LessonState<Question>) {
        _state.update { s -> if (s is LessonUiState.Active) s.copy(lesson = f(s.lesson)) else s }
    }

    fun select(option: Int) = updateLesson { Lesson.select(it, option) }

    fun check() {
        val s = _state.value as? LessonUiState.Active ?: return
        val (next, effect) = Lesson.check(s.lesson)
        _state.value = s.copy(lesson = next)
        if (effect != null) viewModelScope.launch { writes.withLock { progress.applyReviewEffect(effect) } }
    }

    fun next() {
        val s = _state.value as? LessonUiState.Active ?: return
        val next = Lesson.next(s.lesson)
        _state.value = s.copy(lesson = next)
        if (next.status == LessonStatus.COMPLETED && s.lesson.status != LessonStatus.COMPLETED) {
            viewModelScope.launch {
                val reward = writes.withLock {
                    progress.completeLesson(request.mode, next.hearts, request.unitId, request.level)
                }
                _state.update { st -> if (st is LessonUiState.Active) st.copy(reward = reward) else st }
            }
        }
    }

    companion object {
        fun factory(
            content: ContentRepository,
            progress: ProgressRepository,
            request: LessonRequest,
        ): ViewModelProvider.Factory = viewModelFactory { initializer { LessonViewModel(content, progress, request) } }
    }
}
