package io.github.ito2takumi.lexiconquest.feature.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ito2takumi.lexiconquest.core.components.ComponentUnit
import io.github.ito2takumi.lexiconquest.core.components.LessonMode
import io.github.ito2takumi.lexiconquest.core.components.Progression
import io.github.ito2takumi.lexiconquest.designsystem.LqPalette
import io.github.ito2takumi.lexiconquest.designsystem.LqTheme
import io.github.ito2takumi.lexiconquest.designsystem.RaisedSurface

private val KIND_LABEL = mapOf("p" to "Prefixes", "r" to "Roots", "s" to "Suffixes", "o" to "Old English")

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
            Tile(
                icon = "📖", iconBg = LqPalette.Blue, iconEdge = LqPalette.BlueDark,
                title = "Glossary", subtitle = "All ${s.data.elements.size} elements by unit",
                onClick = onOpenGlossary,
            )
        }
        if (s.dueReviewCount > 0) {
            item {
                Tile(
                    icon = "⏰", iconBg = LqPalette.Yellow, iconEdge = LqPalette.YellowDark,
                    title = "Component Review", subtitle = "${s.dueReviewCount} due",
                    onClick = { onStartLesson(LessonRequest(LessonMode.REVIEW)) },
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
                UnitTile(u, s.progress.unitCompletions[u.id] ?: 0, open) {
                    onStartLesson(LessonRequest(LessonMode.UNIT, unitId = u.id))
                }
            }
            item(key = "cp${lv.level}") {
                val passed = lv.level in s.progress.passedCheckpoints
                Tile(
                    icon = if (passed) "🏅" else "⭐", iconBg = LqPalette.Yellow, iconEdge = LqPalette.YellowDark,
                    title = "Level ${lv.level} Checkpoint",
                    subtitle = when {
                        passed -> "Passed ✓ · retake any time"
                        open && lv.level < s.data.levels.size -> "20 questions · pass to unlock Level ${lv.level + 1}"
                        open -> "20 questions · pass to finish the course"
                        else -> "Test out of this level"
                    },
                    onClick = { onStartLesson(LessonRequest(LessonMode.CHECKPOINT, level = lv.level)) },
                )
            }
        }
    }
}

@Composable
private fun UnitTile(u: ComponentUnit, completions: Int, open: Boolean, onClick: () -> Unit) {
    val crowned = completions >= Progression.MAX_COMPLETIONS
    Tile(
        icon = when {
            !open -> "🔒"
            crowned -> "👑"
            else -> u.icon
        },
        iconBg = if (open) LqTheme.colors.accent else LqTheme.colors.border,
        iconEdge = if (open) LqTheme.colors.accentDark else LqTheme.colors.border,
        title = u.title,
        subtitle = "${KIND_LABEL[u.kind] ?: u.kind} · ${u.elementIds.size} elements",
        onClick = onClick,
        enabled = open,
        dots = completions,
    )
}

@Composable
private fun Tile(
    icon: String,
    iconBg: Color,
    iconEdge: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    dots: Int? = null,
) {
    val lq = LqTheme.colors
    RaisedSurface(
        onClick = onClick, color = lq.surfaceRaised, edgeColor = lq.border, borderColor = lq.border,
        enabled = enabled, contentAlignment = Alignment.CenterStart,
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RaisedSurface(onClick = null, color = iconBg, edgeColor = iconEdge, modifier = Modifier.size(52.dp)) {
                Text(icon, fontSize = 26.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else lq.muted,
                )
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = lq.muted)
                if (dots != null) Dots(dots)
            }
        }
    }
}

@Composable
private fun Dots(filled: Int) {
    Row(
        Modifier.padding(top = 6.dp).semantics { contentDescription = "$filled of 5 completed" },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        repeat(Progression.MAX_COMPLETIONS) { k ->
            Box(
                Modifier.size(10.dp).clip(CircleShape)
                    .background(if (k < filled) LqPalette.Yellow else LqTheme.colors.border),
            )
        }
    }
}
