package io.github.ito2takumi.lexiconquest.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Web version colors (SPEC 6.1). Main color and its darker shade (used for button bottom edges). */
object LqPalette {
    val Green = Color(0xFF58CC02)
    val GreenDark = Color(0xFF58A700)
    val Blue = Color(0xFF1CB0F6)
    val BlueDark = Color(0xFF1899D6)
    val Yellow = Color(0xFFFFC800)
    val YellowDark = Color(0xFFC9A000)
    val Red = Color(0xFFFF4B4B)
    val RedDark = Color(0xFFEA2B2B)

    // Theme colors (SPEC 6.5). Used to color sections and kinds
    val Violet = Color(0xFFCE82FF)
    val VioletDark = Color(0xFFA568CC)
    val Teal = Color(0xFF00C2A8)
    val TealDark = Color(0xFF009C88)
    val Gold = Color(0xFFE5B800)
    val GoldDark = Color(0xFFB38F00)
    val Orange = Color(0xFFFF9600)
    val OrangeDark = Color(0xFFCC7A00)
}

/** Colors that are not in Material 3's ColorScheme. */
@Immutable
data class LqColors(
    val accent: Color,
    val accentDark: Color,
    val surfaceRaised: Color,
    val border: Color,
    val muted: Color,
    val correctBg: Color,
    val correctFg: Color,
    val wrongBg: Color,
    val wrongFg: Color,
    val selectedBg: Color,
)

private val LightLq = LqColors(
    accent = LqPalette.Green, accentDark = LqPalette.GreenDark,
    surfaceRaised = Color.White, border = Color(0xFFE5E5E5), muted = Color(0xFF777777),
    correctBg = Color(0xFFD7FFB8), correctFg = Color(0xFF58A700),
    wrongBg = Color(0xFFFFDFE0), wrongFg = Color(0xFFEA2B2B),
    selectedBg = Color(0xFFDDF4FF),
)

private val DarkLq = LqColors(
    accent = LqPalette.Green, accentDark = LqPalette.GreenDark,
    surfaceRaised = Color(0xFF202F36), border = Color(0xFF37464F), muted = Color(0xFF9AA5AB),
    correctBg = Color(0xFF1F3A12), correctFg = Color(0xFF79D634),
    wrongBg = Color(0xFF3F1D1F), wrongFg = Color(0xFFFF6B6B),
    selectedBg = Color(0xFF173B4F),
)

val LocalLqColors = staticCompositionLocalOf { LightLq }

private val LightScheme = lightColorScheme(
    primary = LqPalette.Green, onPrimary = Color.White,
    secondary = LqPalette.Blue, onSecondary = Color.White,
    tertiary = LqPalette.Yellow, error = LqPalette.Red,
    background = Color.White, surface = Color.White,
    onBackground = Color(0xFF3C3C3C), onSurface = Color(0xFF3C3C3C),
)

private val DarkScheme = darkColorScheme(
    primary = LqPalette.Green, onPrimary = Color.White,
    secondary = LqPalette.Blue, onSecondary = Color.White,
    tertiary = LqPalette.Yellow, error = LqPalette.Red,
    background = Color(0xFF131F24), surface = Color(0xFF131F24),
    onBackground = Color(0xFFF1F7FB), onSurface = Color(0xFFF1F7FB),
)

private val LqTypography = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.Bold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, letterSpacing = 0.8.sp),
    )
}

/**
 * App theme. [accent] / [accentDark] are the main color chosen in Rewards (SPEC 6.5).
 * Main buttons, progress bars and headings use the main color. Correct/wrong colors and kind colors do not change.
 */
@Composable
fun LexiconQuestTheme(
    accent: Color = LqPalette.Green,
    accentDark: Color = LqPalette.GreenDark,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val lq = (if (darkTheme) DarkLq else LightLq).copy(accent = accent, accentDark = accentDark)
    val scheme = (if (darkTheme) DarkScheme else LightScheme).copy(primary = accent)
    CompositionLocalProvider(LocalLqColors provides lq) {
        MaterialTheme(colorScheme = scheme, typography = LqTypography, content = content)
    }
}

object LqTheme {
    val colors: LqColors @Composable get() = LocalLqColors.current
}
