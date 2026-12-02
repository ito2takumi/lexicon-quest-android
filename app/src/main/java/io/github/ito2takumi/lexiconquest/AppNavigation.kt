package io.github.ito2takumi.lexiconquest

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.ito2takumi.lexiconquest.core.vocab.PackEntry
import io.github.ito2takumi.lexiconquest.pronunciation.PronunciationScreen
import io.github.ito2takumi.lexiconquest.pronunciation.PronunciationViewModel
import io.github.ito2takumi.lexiconquest.feature.components.ComponentsHomeScreen
import io.github.ito2takumi.lexiconquest.feature.components.ComponentsHomeViewModel
import io.github.ito2takumi.lexiconquest.feature.components.GlossaryScreen
import io.github.ito2takumi.lexiconquest.feature.components.GlossaryViewModel
import io.github.ito2takumi.lexiconquest.feature.components.LessonRequest
import io.github.ito2takumi.lexiconquest.feature.components.LessonScreen
import io.github.ito2takumi.lexiconquest.feature.components.LessonViewModel
import io.github.ito2takumi.lexiconquest.feature.rewards.BackupScreen
import io.github.ito2takumi.lexiconquest.feature.rewards.BackupViewModel
import io.github.ito2takumi.lexiconquest.feature.rewards.RewardsScreen
import io.github.ito2takumi.lexiconquest.feature.rewards.RewardsViewModel
import io.github.ito2takumi.lexiconquest.feature.vocab.DiagnosticImportScreen
import io.github.ito2takumi.lexiconquest.feature.vocab.DiagnosticImportViewModel
import io.github.ito2takumi.lexiconquest.feature.vocab.PackScreen
import io.github.ito2takumi.lexiconquest.feature.vocab.StudyScreen
import io.github.ito2takumi.lexiconquest.feature.vocab.VocabDataViewModel
import io.github.ito2takumi.lexiconquest.feature.vocab.VocabHomeScreen
import io.github.ito2takumi.lexiconquest.feature.vocab.VocabHomeViewModel
import io.github.ito2takumi.lexiconquest.feature.vocab.VocabLessonRequest
import io.github.ito2takumi.lexiconquest.feature.vocab.VocabLessonScreen
import io.github.ito2takumi.lexiconquest.feature.vocab.VocabLessonViewModel
import io.github.ito2takumi.lexiconquest.feature.vocab.WordBankScreen
import io.github.ito2takumi.lexiconquest.feature.vocab.WordBankViewModel

/** Screens. A simple back stack (a navigation library will be considered once there are more screens). */
sealed interface Route {
    data object Hub : Route
    data object Components : Route
    data object Glossary : Route

    /** [id] differs on every start, so each try gets its own ViewModel */
    data class Lesson(val request: LessonRequest, val id: Long) : Route

    data object Vocab : Route
    data class VocabPack(val pack: PackEntry) : Route
    data class VocabStudy(val pack: PackEntry, val lessonIndex: Int) : Route
    data class VocabLesson(val request: VocabLessonRequest, val id: Long) : Route
    data object WordBank : Route
    data object Diagnostic : Route
    data object Licenses : Route
    data object Rewards : Route
    data object Backup : Route
    data object Pronunciation : Route
}

@Composable
fun AppNavigation(container: AppContainer) {
    val stack = remember { mutableStateListOf<Route>(Route.Hub) }
    var nextId by rememberSaveable { mutableLongStateOf(0L) }
    fun lesson(request: LessonRequest) = Route.Lesson(request, nextId++)
    fun vocabLesson(request: VocabLessonRequest) = Route.VocabLesson(request, nextId++)
    fun push(r: Route) = stack.add(r)
    fun pop() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
    BackHandler(enabled = stack.size > 1) { pop() }
    val deps = container.vocabDeps
    // ViewModels shared across several screens (kept for the Activity's lifetime)
    val vocabHome: VocabHomeViewModel = viewModel(key = "vocabHome", factory = VocabHomeViewModel.factory(deps))
    val vocabData: VocabDataViewModel = viewModel(key = "vocabData", factory = VocabDataViewModel.factory(deps))

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            when (val route = stack.last()) {
                Route.Hub -> HubScreen(
                    progress = container.progress,
                    onOpenComponents = { push(Route.Components) },
                    onOpenVocab = { push(Route.Vocab) },
                    onOpenRewards = { push(Route.Rewards) },
                    onOpenPronunciation = { push(Route.Pronunciation) },
                    onOpenBackup = { push(Route.Backup) },
                    onOpenLicenses = { push(Route.Licenses) },
                )
                Route.Components -> Column {
                    HubHeader(container.progress, onTitleClick = { pop() }, onRewards = { push(Route.Rewards) })
                    ComponentsHomeScreen(
                        viewModel = viewModel(
                            key = "components",
                            factory = ComponentsHomeViewModel.factory(container.content, container.progress),
                        ),
                        onStartLesson = { push(lesson(it)) },
                        onOpenGlossary = { push(Route.Glossary) },
                    )
                }
                Route.Glossary -> GlossaryScreen(
                    viewModel = viewModel(key = "glossary", factory = GlossaryViewModel.factory(container.content)),
                    onBack = { pop() },
                )
                is Route.Lesson -> LessonScreen(
                    viewModel = viewModel(
                        key = "lesson-${route.id}",
                        factory = LessonViewModel.factory(container.content, container.progress, route.request),
                    ),
                    onClose = { pop() },
                    onRetry = {
                        pop()
                        push(lesson(route.request))
                    },
                    onOpenGlossary = { push(Route.Glossary) },
                )
                Route.Vocab -> Column {
                    HubHeader(container.progress, onTitleClick = { pop() }, onRewards = { push(Route.Rewards) })
                    VocabHomeScreen(
                        viewModel = vocabHome,
                        onOpenPack = { push(Route.VocabPack(it)) },
                        onReview = { push(vocabLesson(VocabLessonRequest(null))) },
                        onWordBank = { push(Route.WordBank) },
                        onDiagnostic = { push(Route.Diagnostic) },
                    )
                }
                is Route.VocabPack -> PackScreen(
                    pack = route.pack, homeViewModel = vocabHome, dataViewModel = vocabData,
                    onStudy = { push(Route.VocabStudy(route.pack, it)) },
                    onBack = { pop() },
                )
                is Route.VocabStudy -> StudyScreen(
                    pack = route.pack, lessonIndex = route.lessonIndex, dataViewModel = vocabData,
                    onStartQuiz = {
                        pop()
                        push(vocabLesson(VocabLessonRequest(route.pack, route.lessonIndex)))
                    },
                    onBack = { pop() },
                )
                is Route.VocabLesson -> VocabLessonScreen(
                    viewModel = viewModel(key = "vocabLesson-${route.id}", factory = VocabLessonViewModel.factory(deps, route.request)),
                    onClose = { pop() },
                    onRetry = {
                        pop()
                        val pack = route.request.pack
                        if (pack != null) push(Route.VocabStudy(pack, route.request.lessonIndex))
                        else push(vocabLesson(route.request))
                    },
                )
                Route.WordBank -> WordBankScreen(
                    viewModel = viewModel(key = "wordBank", factory = WordBankViewModel.factory(deps)),
                    onReview = { push(vocabLesson(VocabLessonRequest(null))) },
                    onBack = { pop() },
                )
                Route.Diagnostic -> DiagnosticImportScreen(
                    viewModel = viewModel(key = "diagnostic", factory = DiagnosticImportViewModel.factory(deps)),
                    onBack = { pop() },
                )
                Route.Licenses -> LicensesScreen(container.content, onBack = { pop() })
                Route.Pronunciation -> PronunciationScreen(
                    viewModel = viewModel(key = "pronunciation", factory = PronunciationViewModel.factory(container.azure, container.pronunciationDb, LocalContext.current)),
                    onBack = { pop() },
                )
                Route.Rewards -> RewardsScreen(
                    viewModel = viewModel(key = "rewards", factory = RewardsViewModel.factory(container.progress)),
                    onBack = { pop() },
                )
                Route.Backup -> BackupScreen(
                    viewModel = viewModel(key = "backup", factory = BackupViewModel.factory(container.content, container.backup)),
                    onBack = { pop() },
                )
            }
        }
    }
}
