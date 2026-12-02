package io.github.ito2takumi.lexiconquest.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Shape = RoundedCornerShape(16.dp)

/**
 * A 3D-looking button with a thick bottom edge (the Web version's box-shadow: 0 5px 0).
 * It sinks when pressed.
 */
@Composable
fun RaisedSurface(
    onClick: (() -> Unit)?,
    color: Color,
    edgeColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    edge: Dp = 4.dp,
    enabled: Boolean = true,
    role: Role = Role.Button,
    contentAlignment: Alignment = Alignment.Center,
    /** true: fill a fixed-size box (e.g. the icon square) with the content. false: as tall as the content (buttons, tiles) */
    fillSize: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val drop = if (pressed && enabled && onClick != null) edge else 0.dp
    // Overall height = content + edge (does not change when pressed)
    Box(modifier) {
        // Bottom edge: the same shape as the content, shifted down by edge
        Box(Modifier.matchParentSize().padding(top = edge).clip(Shape).background(edgeColor))
        // Only with fillSize does it fill the box (otherwise a button would take the whole remaining height of the screen)
        val base = Modifier.padding(bottom = edge).offset(y = drop)
            .let { if (fillSize) it.fillMaxSize() else it.fillMaxWidth() }
            .clip(Shape).background(color)
            .let { if (borderColor != null) it.border(2.dp, borderColor, Shape) else it }
            .let {
                if (onClick != null) {
                    it.clickable(interaction, indication = null, enabled = enabled, role = role, onClick = onClick)
                } else {
                    it
                }
            }
        Box(base, contentAlignment = contentAlignment, content = content)
    }
}

/** The main button (Check / Continue etc.). */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = LqTheme.colors.accent,
    edgeColor: Color = LqTheme.colors.accentDark,
) {
    val c = if (enabled) color else LqTheme.colors.border
    val e = if (enabled) edgeColor else LqTheme.colors.border.copy(alpha = 0.6f)
    // Keep it modest (feedback: it was too big). Height is about 44dp including the edge
    RaisedSurface(onClick, c, e, modifier.fillMaxWidth(), edge = 3.dp, enabled = enabled) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, letterSpacing = 0.6.sp),
            color = if (enabled) Color.White else LqTheme.colors.muted,
            modifier = Modifier.padding(vertical = 9.dp),
        )
    }
}

enum class OptionState { Normal, Selected, Correct, Wrong, Dimmed }

/** An answer option. */
@Composable
fun OptionButton(text: String, state: OptionState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val lq = LqTheme.colors
    val (bg, border, fg) = when (state) {
        OptionState.Normal -> Triple(lq.surfaceRaised, lq.border, MaterialTheme.colorScheme.onSurface)
        OptionState.Selected -> Triple(lq.selectedBg, LqPalette.Blue, LqPalette.BlueDark)
        OptionState.Correct -> Triple(lq.correctBg, LqPalette.Green, lq.correctFg)
        OptionState.Wrong -> Triple(lq.wrongBg, LqPalette.Red, lq.wrongFg)
        OptionState.Dimmed -> Triple(lq.surfaceRaised, lq.border, lq.muted)
    }
    val mark = when (state) {
        OptionState.Correct -> LqIcon.Check to "Correct"
        OptionState.Wrong -> LqIcon.Close to "Wrong"
        else -> null
    }
    RaisedSurface(
        onClick = onClick, color = bg, edgeColor = border, borderColor = border,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp), edge = 3.dp, role = Role.RadioButton,
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Show correct/wrong with an icon as well, not only by color (SPEC 9)
            if (mark != null) {
                LqIconImage(mark.first, mark.second, tint = fg, size = 20.dp)
                androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
            }
            Text(text, color = fg, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
    }
}

/** Progress bar. */
@Composable
fun LqProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color = LqTheme.colors.accent) {
    Box(modifier.height(16.dp).clip(RoundedCornerShape(8.dp)).background(LqTheme.colors.border)) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(16.dp)
                .clip(RoundedCornerShape(8.dp)).background(color),
        )
    }
}

/** List tile: icon + title + subtitle (+ progress dots). Used for units and packs */
@Composable
fun LqTile(
    badge: TileBadge,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconColor: Color = LqTheme.colors.accent,
    iconEdge: Color = LqTheme.colors.accentDark,
    enabled: Boolean = true,
    dots: Int? = null,
    dotsTotal: Int = 5,
) {
    val lq = LqTheme.colors
    RaisedSurface(
        onClick = onClick, color = lq.surfaceRaised, edgeColor = lq.border, borderColor = lq.border,
        modifier = modifier, enabled = enabled, contentAlignment = Alignment.CenterStart,
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RaisedSurface(
                onClick = null,
                color = if (enabled) iconColor else lq.border,
                edgeColor = if (enabled) iconEdge else lq.border,
                modifier = Modifier.size(52.dp),
                fillSize = true,
            ) { BadgeContent(badge) }
            androidx.compose.foundation.layout.Spacer(Modifier.width(14.dp))
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else lq.muted)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = lq.muted)
                if (dots != null && dotsTotal > 0) LqDots(dots, dotsTotal)
            }
        }
    }
}

/** Progress dots (filled = done) */
@Composable
fun LqDots(filled: Int, total: Int, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Row(
        modifier.padding(top = 6.dp)
            .semantics { contentDescription = "$filled of $total" },
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(5.dp),
    ) {
        repeat(total) { k ->
            Box(Modifier.size(10.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (k < filled) LqPalette.Yellow else LqTheme.colors.border))
        }
    }
}

/** Contents of a tile mark: a white icon, or a short white label (size follows the length) */
@Composable
fun BadgeContent(badge: TileBadge, iconSize: androidx.compose.ui.unit.Dp = 28.dp) {
    when (badge) {
        is TileBadge.Symbol -> LqIconImage(badge.icon, null, tint = Color.White, size = iconSize)
        is TileBadge.Label -> Text(
            badge.text,
            color = Color.White,
            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
            fontSize = when {
                badge.text.length <= 2 -> 20.sp
                badge.text.length <= 4 -> 16.sp
                badge.text.length <= 6 -> 13.sp
                else -> 11.sp
            },
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Large round mark for result screens (instead of emoji) */
@Composable
fun ResultMark(icon: LqIcon, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(112.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) { LqIconImage(icon, null, tint = color, size = 64.dp) }
}

/** Value with an icon (streak, XP, hearts). Includes text for screen readers */
@Composable
fun IconValue(icon: LqIcon, value: String, color: Color, description: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = "$description $value" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LqIconImage(icon, null, tint = color, size = 20.dp)
        androidx.compose.foundation.layout.Spacer(Modifier.width(3.dp))
        Text(value, color = color, style = MaterialTheme.typography.titleMedium)
    }
}

/** Avatar drawable for each ID (SPEC 6.5). Unknown IDs use whale */
fun avatarRes(id: String): Int = when (id) {
    "dolphin" -> R.drawable.avatar_dolphin
    "owl" -> R.drawable.avatar_owl
    "fox" -> R.drawable.avatar_fox
    "dragon" -> R.drawable.avatar_dragon
    "eagle" -> R.drawable.avatar_eagle
    "butterfly" -> R.drawable.avatar_butterfly
    else -> R.drawable.avatar_whale
}

/** Avatar: a white silhouette on a circle of the main color. Locked avatars are gray */
@Composable
fun Avatar(id: String, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 40.dp, locked: Boolean = false) {
    val bg = if (locked) LqTheme.colors.border else LqTheme.colors.accent
    Box(modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape).background(bg), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Icon(
            androidx.compose.ui.res.painterResource(avatarRes(id)), contentDescription = "Avatar: $id",
            tint = if (locked) LqTheme.colors.muted else Color.White, modifier = Modifier.size(size * 0.68f),
        )
    }
}
