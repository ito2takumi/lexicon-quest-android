package io.github.ito2takumi.lexiconquest.feature.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ito2takumi.lexiconquest.core.components.ComponentUnit
import io.github.ito2takumi.lexiconquest.core.components.ComponentsData
import io.github.ito2takumi.lexiconquest.core.components.Progression
import io.github.ito2takumi.lexiconquest.core.quiz.LessonMode
import io.github.ito2takumi.lexiconquest.designsystem.LqIcon
import io.github.ito2takumi.lexiconquest.designsystem.LqPalette
import io.github.ito2takumi.lexiconquest.designsystem.LqTheme
import io.github.ito2takumi.lexiconquest.designsystem.LqTile
import io.github.ito2takumi.lexiconquest.designsystem.TileBadge

private val KIND_LABEL = mapOf("p" to "Prefixes", "r" to "Roots", "s" to "Suffixes", "o" to "Old English")

/** Color for each unit kind (SPEC 6.1): prefix blue, root green, suffix violet, Old English gold */
fun kindColors(kind: String): Pair<Color, Color> = when (kind) {
    "p" -> LqPalette.Blue to LqPalette.BlueDark
    "s" -> LqPalette.Violet to LqPalette.VioletDark
    "o" -> LqPalette.Gold to LqPalette.GoldDark
    else -> LqPalette.Green to LqPalette.GreenDark
}

/** Unit mark: the first form of its first element (e.g. "un-") */
fun unitBadgeText(data: ComponentsData, u: ComponentUnit): String =
    u.elementIds.firstOrNull()?.let { data.elementById[it]?.forms?.firstOrNull() } ?: KIND_LABEL[u.kind].orEmpty().take(2)

@Composable
fun ComponentsHomeScreen(
    viewModel: ComponentsHomeViewModel,
    onStartLesson: (LessonRequest) -> Unit,
    onOpenGlossary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val s = state
    if (s == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                "A complete road through English word parts in six levels. Clear the units, then pass the " +
                    "level checkpoint to unlock the next level. You can also take any checkpoint early to test out.",
                color = LqTheme.colors.muted,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        item {
            LqTile(
                TileBadge.Symbol(LqIcon.Glossary), "Glossary", "All ${s.data.elements.size} elements by unit",
                onOpenGlossary, iconColor = LqPalette.Blue, iconEdge = LqPalette.BlueDark,
            )
        }
        if (s.dueReviewCount > 0) {
            item {
                LqTile(
                    TileBadge.Symbol(LqIcon.Review), "Component Review", "${s.dueReviewCount} due",
                    { onStartLesson(LessonRequest(LessonMode.REVIEW)) },
                    iconColor = LqPalette.Orange, iconEdge = LqPalette.OrangeDark,
                )
            }
        }
        for (lv in s.data.levels) {
            val open = Progression.isLevelOpen(lv.level, s.progress.passedCheckpoints)
            item(key = "h${lv.level}") {
                Column(Modifier.padding(top = 14.dp)) {
                    Text("Level ${lv.level} · ${lv.name}", style = MaterialTheme.typography.titleLarge)
                    Text(lv.goal, color = LqTheme.colors.muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
            items(s.data.unitsOfLevel(lv.level), key = { it.id }) { u ->
                val completions = s.progress.unitCompletions[u.id] ?: 0
                val (c, e) = kindColors(u.kind)
                LqTile(
                    badge = when {
                        !open -> TileBadge.Symbol(LqIcon.Lock)
                        completions >= Progression.MAX_COMPLETIONS -> TileBadge.Symbol(LqIcon.Crown)
                        else -> TileBadge.Label(unitBadgeText(s.data, u))
                    },
                    title = u.title,
                    subtitle = "${KIND_LABEL[u.kind] ?: u.kind} · ${u.elementIds.size} elements",
                    onClick = { onStartLesson(LessonRequest(LessonMode.LESSON, unitId = u.id)) },
                    iconColor = if (completions >= Progression.MAX_COMPLETIONS) LqPalette.Gold else c,
                    iconEdge = if (completions >= Progression.MAX_COMPLETIONS) LqPalette.GoldDark else e,
                    enabled = open,
                    dots = completions,
                )
            }
            item(key = "cp${lv.level}") {
                val passed = lv.level in s.progress.passedCheckpoints
                LqTile(
                    badge = TileBadge.Symbol(if (passed) LqIcon.Medal else LqIcon.Checkpoint),
                    title = "Level ${lv.level} Checkpoint",
                    subtitle = when {
                        passed -> "Passed · retake any time"
                        open && lv.level < s.data.levels.size -> "20 questions · pass to unlock Level ${lv.level + 1}"
                        open -> "20 questions · pass to finish the course"
                        else -> "Test out of this level"
                    },
                    onClick = { onStartLesson(LessonRequest(LessonMode.CHECKPOINT, level = lv.level)) },
                    iconColor = LqPalette.Gold, iconEdge = LqPalette.GoldDark,
                )
            }
        }
    }
}
