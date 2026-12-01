package io.github.ito2takumi.lexiconquest.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val drop = if (pressed && enabled && onClick != null) edge else 0.dp
    // Overall height = content + edge (does not change when pressed)
    Box(modifier) {
        // Bottom edge: the same shape as the content, shifted down by edge
        Box(Modifier.matchParentSize().padding(top = edge).clip(Shape).background(edgeColor))
        val base = Modifier.padding(bottom = edge).offset(y = drop).fillMaxWidth().clip(Shape).background(color)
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
    color: Color = LqPalette.Green,
    edgeColor: Color = LqPalette.GreenDark,
) {
    val c = if (enabled) color else LqTheme.colors.border
    val e = if (enabled) edgeColor else LqTheme.colors.border.copy(alpha = 0.6f)
    RaisedSurface(onClick, c, e, modifier.fillMaxWidth(), enabled = enabled) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) Color.White else LqTheme.colors.muted,
            modifier = Modifier.padding(vertical = 14.dp),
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
    val prefix = when (state) {
        OptionState.Correct -> "✓ "
        OptionState.Wrong -> "✗ "
        else -> ""
    }
    RaisedSurface(
        onClick = onClick, color = bg, edgeColor = border, borderColor = border,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp), edge = 3.dp, role = Role.RadioButton,
    ) {
        Text(
            prefix + text,
            color = fg,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

/** Progress bar. */
@Composable
fun LqProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color = LqPalette.Green) {
    Box(modifier.height(16.dp).clip(RoundedCornerShape(8.dp)).background(LqTheme.colors.border)) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(16.dp)
                .clip(RoundedCornerShape(8.dp)).background(color),
        )
    }
}
