package io.github.ito2takumi.lexiconquest.feature.rewards

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ito2takumi.lexiconquest.core.rewards.RewardCatalog
import io.github.ito2takumi.lexiconquest.designsystem.Avatar
import io.github.ito2takumi.lexiconquest.designsystem.BackBar
import io.github.ito2takumi.lexiconquest.designsystem.IconValue
import io.github.ito2takumi.lexiconquest.designsystem.LqIcon
import io.github.ito2takumi.lexiconquest.designsystem.LqIconImage
import io.github.ito2takumi.lexiconquest.designsystem.LqPalette
import io.github.ito2takumi.lexiconquest.designsystem.LqProgressBar
import io.github.ito2takumi.lexiconquest.designsystem.LqTheme
import io.github.ito2takumi.lexiconquest.designsystem.PrimaryButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

// ---------- Rewards ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RewardsScreen(viewModel: RewardsViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val s = state ?: return Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    val lq = LqTheme.colors
    Column(modifier.fillMaxSize()) {
        BackBar("Rewards", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(s.avatar, size = 72.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.rank.name, style = MaterialTheme.typography.headlineSmall, color = lq.accentDark)
                    IconValue(LqIcon.Xp, "${s.xp} XP", LqPalette.YellowDark, "Experience")
                    s.next?.let { n ->
                        val span = (n.minXp - s.rank.minXp).toFloat()
                        LqProgressBar((s.xp - s.rank.minXp) / span, Modifier.fillMaxWidth().padding(top = 6.dp))
                        Text("${n.minXp - s.xp} XP to ${n.name}", style = MaterialTheme.typography.bodySmall, color = lq.muted)
                    } ?: Text("Highest rank reached", style = MaterialTheme.typography.bodySmall, color = lq.muted)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                IconValue(LqIcon.Streak, "${s.streak} days", LqPalette.Orange, "Streak")
                Text("Best ${s.best}", style = MaterialTheme.typography.titleMedium, color = lq.muted)
                Text("Freezes ${s.freezes}/2", style = MaterialTheme.typography.titleMedium, color = lq.muted)
            }

            Text("Theme", style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RewardCatalog.THEMES.forEach { (id, colors) ->
                    val open = id in s.themes
                    Box(
                        Modifier.size(48.dp).clip(CircleShape)
                            .background(if (open) Color(colors.first) else lq.border)
                            .border(3.dp, if (id == s.theme) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                            .clickable(enabled = open) { viewModel.chooseTheme(id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            !open -> LqIconImage(LqIcon.Lock, "Locked theme: $id", tint = lq.muted, size = 20.dp)
                            id == s.theme -> LqIconImage(LqIcon.Check, "Current theme: $id", tint = Color.White)
                        }
                    }
                }
            }

            Text("Avatar", style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RewardCatalog.AVATARS.forEach { id ->
                    val open = id in s.avatars
                    Avatar(
                        id, size = 56.dp, locked = !open,
                        modifier = Modifier
                            .border(3.dp, if (id == s.avatar) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                            .clickable(enabled = open) { viewModel.chooseAvatar(id) },
                    )
                }
            }

            Text("Rewards", style = MaterialTheme.typography.titleLarge)
            s.rewards.forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LqIconImage(
                        if (r.unlocked) LqIcon.Done else LqIcon.Lock, if (r.unlocked) "Unlocked" else "Locked",
                        tint = if (r.unlocked) LqPalette.Green else lq.muted, size = 20.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(r.reward.title, modifier = Modifier.weight(1f))
                    val cond = if (r.reward.condition == RewardCatalog.Condition.XP) "${r.reward.threshold} XP" else "best streak ${r.reward.threshold}"
                    Text(
                        if (r.unlocked) cond else "$cond · ${r.remaining} to go",
                        style = MaterialTheme.typography.bodySmall, color = lq.muted,
                    )
                }
            }
        }
    }
}

// ---------- Backup & transfer ----------

@Composable
fun BackupScreen(viewModel: BackupViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<String?>(null) }

    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val json = viewModel.exportText()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                }
                viewModel.exported(uri.lastPathSegment ?: "backup")
            } catch (e: Exception) {
                viewModel.fail("Could not save the file: ${e.message}")
            }
        }
    }
    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                }
            } catch (e: Exception) {
                viewModel.fail("Could not read the file: ${e.message}")
            }
        }
    }

    Column(modifier.fillMaxSize()) {
        BackBar("Backup & transfer", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Save a backup", style = MaterialTheme.typography.titleLarge)
            Text("Saves all your progress to a file (for example in Google Drive or Downloads).", color = LqTheme.colors.muted)
            PrimaryButton("Save backup file", onClick = { createDoc.launch("lexicon-quest-backup-${LocalDate.now()}.json") })

            Text("Restore or carry over", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
            Text(
                "Paste the Web version's code (starts with LQ1.) or choose a file: a .txt with that code, " +
                    "or a backup file saved by this app. The current state is backed up automatically first.",
                color = LqTheme.colors.muted,
            )
            OutlinedTextField(text, { text = it }, label = { Text("Code or backup text") }, modifier = Modifier.fillMaxWidth().height(120.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { openDoc.launch(arrayOf("text/plain", "application/json", "application/octet-stream")) }) {
                    LqIconImage(LqIcon.List, null, tint = LqPalette.Blue, size = 20.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Choose file", color = LqPalette.Blue)
                }
            }
            PrimaryButton("Import", enabled = text.isNotBlank() && state != BackupState.Working, onClick = { confirm = text })

            when (val st = state) {
                BackupState.Working -> CircularProgressIndicator()
                is BackupState.Error -> Text("Could not import: ${st.message}", color = LqTheme.colors.wrongFg)
                BackupState.Restored -> Text("Restored from the backup.", color = LqTheme.colors.correctFg)
                is BackupState.Exported -> Text("Saved: ${st.name}", color = LqTheme.colors.correctFg)
                is BackupState.LegacyDone -> LegacySummary(st)
                BackupState.Idle -> Unit
            }
        }
    }

    confirm?.let { pending ->
        val kind = detectKind(pending)
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (kind == BackupKind.BACKUP) "Restore from backup?" else "Carry over from the Web version?") },
            text = {
                Text(
                    if (kind == BackupKind.BACKUP) "All current progress will be replaced by the backup. The current state is saved automatically first."
                    else "XP, streak, theme and avatar are replaced by the Web version's values. Reviews, word bank and lesson progress are merged. The current state is saved automatically first.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    viewModel.import(pending)
                    text = ""
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun LegacySummary(st: BackupState.LegacyDone) {
    val s = st.summary
    val lq = LqTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Carried over from the Web version.", color = lq.correctFg, style = MaterialTheme.typography.titleMedium)
        Text("Reviews ${s.reviews} · word bank +${s.wordBankAdded} · units ${s.units} · checkpoints ${s.checkpoints} · " +
            "pack lessons ${s.packLessons} · diagnostic answers ${s.diagnosticAnswers}")
        if (s.unmapped.isNotEmpty()) {
            Text("Could not match ${s.unmapped.size} review items (kept as they are):", color = lq.wrongFg)
            s.unmapped.take(20).forEach { Text("· $it", style = MaterialTheme.typography.bodySmall) }
        }
        // Streak note (SPEC 8.3)
        val gap = s.daysSinceLastActive
        Text(
            when {
                gap == null -> "No last active day was found, so your streak starts fresh."
                s.streakAlive -> "Last active $gap day(s) ago. Finish a lesson today to keep your streak."
                else -> "Last active $gap days ago, so your streak will restart at your next lesson."
            },
            color = lq.muted,
        )
    }
}
