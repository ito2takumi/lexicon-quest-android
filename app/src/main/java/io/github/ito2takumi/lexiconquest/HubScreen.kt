package io.github.ito2takumi.lexiconquest

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ito2takumi.lexiconquest.core.rewards.Streak
import io.github.ito2takumi.lexiconquest.data.ProgressRepository
import io.github.ito2takumi.lexiconquest.designsystem.LqPalette
import io.github.ito2takumi.lexiconquest.designsystem.LqTheme
import io.github.ito2takumi.lexiconquest.designsystem.RaisedSurface

/** Header: app name + streak + XP (SPEC 6.1). Rewards screen comes in milestone 4. */
@Composable
fun HubHeader(progress: ProgressRepository, onTitleClick: () -> Unit) {
    val snap by progress.progress.collectAsStateWithLifecycle(initialValue = null)
    val streak = snap?.let { Streak.display(it.streak, progress.today()) } ?: 0
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "🐋 Lexicon Quest",
            style = MaterialTheme.typography.titleLarge,
            color = LqPalette.Green,
            modifier = Modifier.weight(1f).clickable(onClick = onTitleClick),
        )
        Text("🔥$streak", style = MaterialTheme.typography.titleMedium, color = Color(0xFFFF9600))
        Spacer(Modifier.width(14.dp))
        Text("⚡${snap?.xp ?: 0}", style = MaterialTheme.typography.titleMedium, color = LqPalette.YellowDark)
    }
}

/** Home: module cards (SPEC 6.1). Modules other than Word Components are added in later milestones. */
@Composable
fun HubScreen(progress: ProgressRepository, onOpenComponents: () -> Unit, onOpenVocab: () -> Unit, onOpenLicenses: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        HubHeader(progress, onTitleClick = {})
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ModuleCard("🧩", "Word Components", "Prefixes, roots and suffixes in six levels", LqPalette.Green, LqPalette.GreenDark, onOpenComponents)
            ModuleCard("📚", "Vocabulary Lab", "Diagnostic, word packs, word bank and review", LqPalette.Blue, LqPalette.BlueDark, onOpenVocab)
            ModuleCard("🎙️", "Pronunciation", "Coming in milestone 5", LqPalette.Red, LqPalette.RedDark, null)
            ModuleCard("🏆", "Rewards", "Coming in milestone 4", LqPalette.Yellow, LqPalette.YellowDark, null)
            androidx.compose.material3.TextButton(onClick = onOpenLicenses) {
                Text("Licenses", color = LqTheme.colors.muted)
            }
        }
    }
}

@Composable
private fun ModuleCard(icon: String, title: String, subtitle: String, color: Color, edge: Color, onClick: (() -> Unit)?) {
    val lq = LqTheme.colors
    val enabled = onClick != null
    RaisedSurface(
        onClick = onClick ?: {}, color = lq.surfaceRaised, edgeColor = lq.border, borderColor = lq.border,
        enabled = enabled, contentAlignment = Alignment.CenterStart,
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            RaisedSurface(
                onClick = null,
                color = if (enabled) color else lq.border,
                edgeColor = if (enabled) edge else lq.border,
                modifier = Modifier.size(60.dp),
            ) { Text(icon, fontSize = 30.sp) }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else lq.muted)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = lq.muted)
            }
        }
    }
}
