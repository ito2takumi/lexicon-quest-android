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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.ito2takumi.lexiconquest.feature.components.ComponentsHomeScreen
import io.github.ito2takumi.lexiconquest.feature.components.ComponentsHomeViewModel
import io.github.ito2takumi.lexiconquest.feature.components.GlossaryScreen
import io.github.ito2takumi.lexiconquest.feature.components.GlossaryViewModel
import io.github.ito2takumi.lexiconquest.feature.components.LessonRequest
import io.github.ito2takumi.lexiconquest.feature.components.LessonScreen
import io.github.ito2takumi.lexiconquest.feature.components.LessonViewModel

/** Screens. A simple back stack (a navigation library will be considered once there are more screens). */
sealed interface Route {
    data object Hub : Route
    data object Components : Route
    data object Glossary : Route

    /** [id] differs on every start, so each try gets its own ViewModel */
    data class Lesson(val request: LessonRequest, val id: Long) : Route
}

@Composable
fun AppNavigation(container: AppContainer) {
    val stack = remember { mutableStateListOf<Route>(Route.Hub) }
    var nextLessonId by rememberSaveable { mutableLongStateOf(0L) }
    fun lesson(request: LessonRequest) = Route.Lesson(request, nextLessonId++)
    fun push(r: Route) = stack.add(r)
    fun pop() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
    BackHandler(enabled = stack.size > 1) { pop() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            when (val route = stack.last()) {
                Route.Hub -> HubScreen(
                    progress = container.progress,
                    onOpenComponents = { push(Route.Components) },
                )
                Route.Components -> Column {
                    HubHeader(container.progress, onTitleClick = { pop() })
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
            }
        }
    }
}
