package io.github.ito2takumi.lexiconquest.feature.rewards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.ito2takumi.lexiconquest.core.legacy.LegacyImport
import io.github.ito2takumi.lexiconquest.core.rewards.RewardCatalog
import io.github.ito2takumi.lexiconquest.core.rewards.Streak
import io.github.ito2takumi.lexiconquest.data.BackupRepository
import io.github.ito2takumi.lexiconquest.data.ContentRepository
import io.github.ito2takumi.lexiconquest.data.LegacyImportSummary
import io.github.ito2takumi.lexiconquest.data.ProgressRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---------- Rewards ----------

data class RewardRow(val reward: RewardCatalog.Reward, val unlocked: Boolean, val remaining: Int)

data class RewardsState(
    val xp: Int,
    val rank: RewardCatalog.Rank,
    val next: RewardCatalog.Rank?,
    val streak: Int,
    val best: Int,
    val freezes: Int,
    val theme: String,
    val avatar: String,
    val themes: Set<String>,
    val avatars: Set<String>,
    val rewards: List<RewardRow>,
)

class RewardsViewModel(private val progress: ProgressRepository) : ViewModel() {
    val state: StateFlow<RewardsState?> = progress.progress.map { p ->
        val best = p.streak.best
        RewardsState(
            xp = p.xp, rank = RewardCatalog.rankOf(p.xp), next = RewardCatalog.nextRank(p.xp),
            streak = Streak.display(p.streak, progress.today()), best = best, freezes = p.streak.freezeCount,
            theme = p.theme, avatar = p.avatar,
            themes = RewardCatalog.unlockedThemes(p.xp, best), avatars = RewardCatalog.unlockedAvatars(p.xp, best),
            rewards = RewardCatalog.REWARDS.map { r ->
                val have = if (r.condition == RewardCatalog.Condition.XP) p.xp else best
                RewardRow(r, r.unlocked(p.xp, best), (r.threshold - have).coerceAtLeast(0))
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun chooseTheme(id: String) {
        val s = state.value ?: return
        if (id in s.themes) viewModelScope.launch { progress.setTheme(id) }
    }

    fun chooseAvatar(id: String) {
        val s = state.value ?: return
        if (id in s.avatars) viewModelScope.launch { progress.setAvatar(id) }
    }

    companion object {
        fun factory(progress: ProgressRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { RewardsViewModel(progress) } }
    }
}

// ---------- Backup & transfer ----------

sealed interface BackupState {
    data object Idle : BackupState
    data object Working : BackupState
    data class LegacyDone(val summary: LegacyImportSummary) : BackupState
    data object Restored : BackupState
    data class Exported(val name: String) : BackupState
    data class Error(val message: String) : BackupState
}

/** What the text is: the Web version's code (LQ1.) or a new-app backup (JSON) */
enum class BackupKind { LEGACY, BACKUP, UNKNOWN }

fun detectKind(text: String): BackupKind {
    val t = text.trimStart()
    return when {
        t.startsWith(LegacyImport.PREFIX) -> BackupKind.LEGACY
        t.startsWith("{") -> BackupKind.BACKUP
        else -> BackupKind.UNKNOWN
    }
}

class BackupViewModel(private val content: ContentRepository, private val backup: BackupRepository) : ViewModel() {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()

    suspend fun exportText(): String = backup.exportJson()

    fun exported(name: String) {
        _state.value = BackupState.Exported(name)
    }

    fun fail(message: String) {
        _state.value = BackupState.Error(message)
    }

    /** Read the Web version's code or a backup (decide after confirmation on screen) */
    fun import(text: String) {
        _state.value = BackupState.Working
        viewModelScope.launch {
            _state.value = try {
                when (detectKind(text)) {
                    BackupKind.LEGACY -> {
                        val plan = LegacyImport.convert(text, content.components(), content.vocab())
                        BackupState.LegacyDone(backup.applyLegacy(plan))
                    }
                    BackupKind.BACKUP -> {
                        backup.restore(text)
                        BackupState.Restored
                    }
                    BackupKind.UNKNOWN -> BackupState.Error("Paste a Web version code (LQ1.) or a Lexicon Quest backup file.")
                }
            } catch (e: IllegalArgumentException) {
                BackupState.Error(e.message ?: "The data is not valid.")
            }
        }
    }

    companion object {
        fun factory(content: ContentRepository, backup: BackupRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { BackupViewModel(content, backup) } }
    }
}
