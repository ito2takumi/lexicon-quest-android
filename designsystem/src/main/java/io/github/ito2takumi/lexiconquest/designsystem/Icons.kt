package io.github.ito2takumi.lexiconquest.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * UI icons (SPEC 6.1). Material Symbols Rounded, generated as res/drawable/ic_*.xml by tools/fetch_icons.py.
 * The app does not use emoji as icons.
 */
enum class LqIcon(@param:DrawableRes val res: Int) {
    // Modules
    Components(R.drawable.ic_extension),
    Vocabulary(R.drawable.ic_menu_book),
    Pronunciation(R.drawable.ic_mic),
    Rewards(R.drawable.ic_emoji_events),

    // Status
    Streak(R.drawable.ic_local_fire_department),
    Xp(R.drawable.ic_bolt),
    Heart(R.drawable.ic_favorite),
    HeartBroken(R.drawable.ic_heart_broken),

    // Progress
    Lock(R.drawable.ic_lock),
    Crown(R.drawable.ic_workspace_premium),
    Checkpoint(R.drawable.ic_flag),
    Medal(R.drawable.ic_military_tech),
    Check(R.drawable.ic_check),
    Done(R.drawable.ic_task_alt),
    Celebrate(R.drawable.ic_celebration),
    Trophy(R.drawable.ic_emoji_events),

    // Actions and sections
    Close(R.drawable.ic_close),
    Back(R.drawable.ic_arrow_back),
    Review(R.drawable.ic_history),
    Glossary(R.drawable.ic_library_books),
    Diagnostic(R.drawable.ic_quiz),
    WordBank(R.drawable.ic_bookmarks),
    Target(R.drawable.ic_target),
    Retry(R.drawable.ic_replay),
    Info(R.drawable.ic_info),
    List(R.drawable.ic_list),
    Backup(R.drawable.ic_backup),
}

@Composable
fun LqIconImage(
    icon: LqIcon,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
) {
    Icon(painterResource(icon.res), contentDescription, modifier.size(size), tint = tint)
}

/** Tile mark: an icon or a short label (unit element, pack initials) */
sealed interface TileBadge {
    data class Symbol(val icon: LqIcon) : TileBadge
    data class Label(val text: String) : TileBadge
}

/** Short label from a title (initials of the first two words). e.g. "Steel & Metalworking" -> "SM" */
fun monogram(title: String): String {
    val words = title.split(Regex("[^A-Za-z0-9.]+")).filter { it.isNotEmpty() && it.lowercase() !in setOf("and", "the", "of", "in", "for", "a") }
    return words.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "•" }
}
