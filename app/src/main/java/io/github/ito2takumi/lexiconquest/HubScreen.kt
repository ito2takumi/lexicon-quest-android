package io.github.ito2takumi.lexiconquest

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ito2takumi.lexiconquest.core.rewards.Streak
import io.github.ito2takumi.lexiconquest.data.ProgressRepository
import io.github.ito2takumi.lexiconquest.designsystem.Avatar
import io.github.ito2takumi.lexiconquest.designsystem.IconValue
import io.github.ito2takumi.lexiconquest.designsystem.LqIcon
import io.github.ito2takumi.lexiconquest.designsystem.LqIconImage
import io.github.ito2takumi.lexiconquest.designsystem.LqPalette
import io.github.ito2takumi.lexiconquest.designsystem.LqTheme
import io.github.ito2takumi.lexiconquest.designsystem.LqTile
import io.github.ito2takumi.lexiconquest.designsystem.TileBadge

/** App mark: a white book on a green rounded square (same design as the launcher icon) */
@Composable
fun AppMark(size: androidx.compose.ui.unit.Dp = 32.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size / 4)).background(LqPalette.Green),
        contentAlignment = Alignment.Center,
    ) { LqIconImage(LqIcon.Vocabulary, null, tint = Color.White, size = size * 0.66f) }
}

/** Header: app mark and name + streak + XP (SPEC 6.1). The Rewards screen comes in milestone 4 */
@Composable
fun HubHeader(progress: ProgressRepository, onTitleClick: () -> Unit, onRewards: () -> Unit) {
    val snap by progress.progress.collectAsStateWithLifecycle(initialValue = null)
    val streak = snap?.let { Streak.display(it.streak, progress.today()) } ?: 0
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).clickable(onClick = onTitleClick), verticalAlignment = Alignment.CenterVertically) {
            AppMark()
            Spacer(Modifier.width(10.dp))
            Text("Lexicon Quest", style = MaterialTheme.typography.titleLarge, color = LqTheme.colors.accentDark)
        }
        // Tap streak, XP or the avatar to open Rewards (SPEC 6.1)
        Row(Modifier.clickable(onClick = onRewards), verticalAlignment = Alignment.CenterVertically) {
            IconValue(LqIcon.Streak, "$streak", LqPalette.Orange, "Streak")
            Spacer(Modifier.width(12.dp))
            IconValue(LqIcon.Xp, "${snap?.xp ?: 0}", LqPalette.YellowDark, "XP")
            Spacer(Modifier.width(12.dp))
            Avatar(snap?.avatar ?: "whale", size = 34.dp)
        }
    }
}

/** Home: module cards (SPEC 6.1). Modules other than Word Components and Vocabulary Lab come in later milestones. */
@Composable
fun HubScreen(
    progress: ProgressRepository,
    onOpenComponents: () -> Unit,
    onOpenVocab: () -> Unit,
    onOpenRewards: () -> Unit,
    onOpenPronunciation: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenLicenses: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        HubHeader(progress, onTitleClick = {}, onRewards = onOpenRewards)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LqTile(TileBadge.Symbol(LqIcon.Components), "Word Components", "Prefixes, roots and suffixes in six levels",
                onOpenComponents, iconColor = LqPalette.Green, iconEdge = LqPalette.GreenDark)
            LqTile(TileBadge.Symbol(LqIcon.Vocabulary), "Vocabulary Lab", "Diagnostic, word packs, word bank and review",
                onOpenVocab, iconColor = LqPalette.Blue, iconEdge = LqPalette.BlueDark)
            LqTile(TileBadge.Symbol(LqIcon.Pronunciation), "Pronunciation", "Score your pronunciation by phoneme (needs network)",
                onOpenPronunciation, iconColor = LqPalette.Red, iconEdge = LqPalette.RedDark)
            LqTile(TileBadge.Symbol(LqIcon.Rewards), "Rewards", "Rank, themes, avatars and streak", onOpenRewards,
                iconColor = LqPalette.Gold, iconEdge = LqPalette.GoldDark)
            LqTile(TileBadge.Symbol(LqIcon.Backup), "Backup & transfer", "Save a backup, restore, or carry over from the Web version",
                onOpenBackup, iconColor = LqPalette.Teal, iconEdge = LqPalette.TealDark)
            TextButton(onClick = onOpenLicenses) { Text("Licenses", color = LqTheme.colors.muted) }
        }
    }
}
