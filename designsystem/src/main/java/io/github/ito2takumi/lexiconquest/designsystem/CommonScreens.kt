package io.github.ito2takumi.lexiconquest.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Back bar: back button + title */
@Composable
fun BackBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { LqIconImage(LqIcon.Back, "Back", tint = LqPalette.Blue) }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        actions()
    }
}

/** Lesson header: close button, progress bar, hearts (SPEC 6.1) */
@Composable
fun LessonTopBar(progress: Float, hearts: Int, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { LqIconImage(LqIcon.Close, "Close lesson", tint = LqTheme.colors.muted) }
        LqProgressBar(progress, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        IconValue(LqIcon.Heart, "$hearts", LqPalette.Red, "Hearts")
        Spacer(Modifier.width(8.dp))
    }
}

/** Label shown when a missed question is asked again */
@Composable
fun RetryLabel() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LqIconImage(LqIcon.Retry, null, tint = LqPalette.YellowDark, size = 18.dp)
        Spacer(Modifier.width(4.dp))
        Text("Previous mistake", color = LqPalette.YellowDark, style = MaterialTheme.typography.labelMedium)
    }
}

/** Correct/wrong heading (icon + text, not only color. SPEC 9) */
@Composable
fun FeedbackTitle(correct: Boolean, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LqIconImage(if (correct) LqIcon.Done else LqIcon.Close, null, tint = color, size = 28.dp)
        Spacer(Modifier.width(8.dp))
        Text(if (correct) "Correct!" else "Not quite", color = color, style = MaterialTheme.typography.titleLarge)
    }
}

/** Full-screen message for results, failure and "nothing to do" */
@Composable
fun MessageScreen(
    icon: LqIcon,
    color: Color,
    title: String,
    body: String,
    button: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    stats: @Composable () -> Unit = {},
    extra: @Composable () -> Unit = {},
) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ResultMark(icon, color)
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium, color = color, textAlign = TextAlign.Center)
        Text(body, color = LqTheme.colors.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        stats()
        Spacer(Modifier.height(24.dp))
        PrimaryButton(button, onClick = onClick, enabled = enabled)
        extra()
    }
}

/** Result numbers (label + icon value) */
@Composable
fun ResultStat(label: String, icon: LqIcon?, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = LqTheme.colors.muted, style = MaterialTheme.typography.labelMedium)
        if (icon != null) IconValue(icon, value, color, label) else Text(value, style = MaterialTheme.typography.titleLarge)
    }
}

/** Text button with an icon */
@Composable
fun IconTextButton(icon: LqIcon, text: String, onClick: () -> Unit, color: Color = LqPalette.Blue) {
    TextButton(onClick = onClick) {
        LqIconImage(icon, null, tint = color, size = 20.dp)
        Spacer(Modifier.width(6.dp))
        Text(text, color = color)
    }
}
