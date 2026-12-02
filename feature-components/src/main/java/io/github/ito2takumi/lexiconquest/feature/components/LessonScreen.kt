package io.github.ito2takumi.lexiconquest.feature.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ito2takumi.lexiconquest.core.quiz.LessonMode
import io.github.ito2takumi.lexiconquest.core.quiz.LessonState
import io.github.ito2takumi.lexiconquest.core.quiz.LessonStatus
import io.github.ito2takumi.lexiconquest.core.components.Question
import io.github.ito2takumi.lexiconquest.core.components.QuestionType
import io.github.ito2takumi.lexiconquest.designsystem.FeedbackTitle
import io.github.ito2takumi.lexiconquest.designsystem.IconTextButton
import io.github.ito2takumi.lexiconquest.designsystem.LessonTopBar
import io.github.ito2takumi.lexiconquest.designsystem.LqIcon
import io.github.ito2takumi.lexiconquest.designsystem.MessageScreen
import io.github.ito2takumi.lexiconquest.designsystem.ResultStat
import io.github.ito2takumi.lexiconquest.designsystem.RetryLabel
import io.github.ito2takumi.lexiconquest.designsystem.LqPalette
import io.github.ito2takumi.lexiconquest.designsystem.LqProgressBar
import io.github.ito2takumi.lexiconquest.designsystem.LqTheme
import io.github.ito2takumi.lexiconquest.designsystem.OptionButton
import io.github.ito2takumi.lexiconquest.designsystem.OptionState
import io.github.ito2takumi.lexiconquest.designsystem.PrimaryButton

@Composable
fun LessonScreen(
    viewModel: LessonViewModel,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onOpenGlossary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    BackHandler(onBack = onClose)
    when (val s = state) {
        LessonUiState.Loading ->
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        LessonUiState.Empty ->
            MessageScreen(LqIcon.Celebrate, LqPalette.Green, "Nothing to review", "No elements are due today.", "Back", onClose, modifier)
        is LessonUiState.Active -> when (s.lesson.status) {
            LessonStatus.IN_PROGRESS -> QuestionView(s.lesson, viewModel, onClose, modifier)
            LessonStatus.COMPLETED -> Completed(s, onClose, modifier)
            LessonStatus.FAILED -> Failed(onRetry, onOpenGlossary, modifier)
        }
    }
}

@Composable
private fun QuestionView(l: LessonState<Question>, vm: LessonViewModel, onClose: () -> Unit, modifier: Modifier) {
    val slot = l.current
    val q = slot.question
    val checked = l.answeredCorrectly
    Column(modifier.fillMaxSize()) {
        LessonTopBar(l.progress, l.hearts, onClose)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (slot.isRetry) RetryLabel()
            Prompt(q)
            Spacer(Modifier.height(4.dp))
            q.options.forEachIndexed { i, opt ->
                val st = when {
                    checked == null -> if (l.selected == i) OptionState.Selected else OptionState.Normal
                    opt == q.correct -> OptionState.Correct
                    i == l.selected -> OptionState.Wrong
                    else -> OptionState.Dimmed
                }
                OptionButton(opt, st, onClick = { vm.select(i) })
            }
            Spacer(Modifier.height(12.dp))
        }
        Footer(l, q, vm)
    }
}

@Composable
private fun Prompt(q: Question) {
    val (label, big, quoted) = when (q.type) {
        QuestionType.ELEMENT_TO_MEANING -> Triple("What does this element mean?", true, false)
        QuestionType.MEANING_TO_ELEMENT -> Triple("Which element means…", false, true)
        QuestionType.COMPLETE_WORD -> Triple("Complete the word", true, false)
        QuestionType.WORD_TO_MEANING -> Triple("Define this word", true, false)
        QuestionType.MEANING_TO_WORD -> Triple("Which word means…", false, true)
        QuestionType.WORD_WITH_ELEMENT_MEANING -> Triple("Which word contains an element meaning…", false, true)
    }
    Text(label, color = LqTheme.colors.muted, style = MaterialTheme.typography.titleMedium)
    Text(
        if (quoted) "“${q.prompt}”" else q.prompt,
        style = if (big) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall,
        modifier = Modifier.fillMaxWidth(),
        textAlign = if (big) TextAlign.Center else TextAlign.Start,
    )
    if (q.hint != null) {
        Text(q.hint!!, color = LqTheme.colors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Footer(l: LessonState<Question>, q: Question, vm: LessonViewModel) {
    val lq = LqTheme.colors
    val checked = l.answeredCorrectly
    val bg = when (checked) {
        true -> lq.correctBg
        false -> lq.wrongBg
        null -> MaterialTheme.colorScheme.background
    }
    Column(Modifier.fillMaxWidth().background(bg).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (checked == null) {
            PrimaryButton("Check", onClick = vm::check, enabled = l.selected != null)
        } else {
            val fg = if (checked) lq.correctFg else lq.wrongFg
            FeedbackTitle(checked, fg)
            if (!checked) Text("Answer: ${q.correct}", color = fg, style = MaterialTheme.typography.bodyLarge)
            Text(infoText(q), style = MaterialTheme.typography.bodyMedium)
            WordMedia(q.example.photo, q.example.plot, null)
            PrimaryButton(
                "Continue", onClick = vm::next,
                color = if (checked) LqPalette.Green else LqPalette.Red,
                edgeColor = if (checked) LqPalette.GreenDark else LqPalette.RedDark,
            )
        }
    }
}

/** Answer card: element = meaning / example word (element part in bold): gloss (SPEC 6.2) */
private fun infoText(q: Question): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(q.element.label) }
    append(" = ${q.element.meaning}\n")
    appendBracketed(q.example.bracket)
    q.example.ipa?.let { append(" /$it/") }
    append(": ${q.example.gloss}")
}

private fun AnnotatedString.Builder.appendBracketed(bracket: String) {
    val m = Regex("\\[(.+?)]").find(bracket)
    if (m == null) {
        append(bracket)
        return
    }
    append(bracket.substring(0, m.range.first))
    withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = LqPalette.GreenDark)) { append(m.groupValues[1]) }
    append(bracket.substring(m.range.last + 1).replace("[", "").replace("]", ""))
}

@Composable
private fun Completed(s: LessonUiState.Active, onClose: () -> Unit, modifier: Modifier) {
    val l = s.lesson
    val cp = l.mode == LessonMode.CHECKPOINT
    MessageScreen(
        icon = if (cp) LqIcon.Medal else LqIcon.Trophy,
        color = if (cp) LqPalette.GoldDark else LqPalette.Green,
        title = if (cp) "Checkpoint passed!" else "Lesson complete!",
        body = s.title,
        button = "Continue",
        onClick = onClose,
        modifier = modifier,
        enabled = s.reward != null,
        stats = {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                ResultStat("XP", LqIcon.Xp, s.reward?.xpGained?.toString() ?: "…", LqPalette.YellowDark)
                ResultStat("Accuracy", null, "${l.accuracyPercent}%", LqPalette.Green)
                ResultStat("Streak", LqIcon.Streak, s.reward?.streak?.toString() ?: "…", LqPalette.Orange)
            }
        },
    )
}

@Composable
private fun Failed(onRetry: () -> Unit, onOpenGlossary: () -> Unit, modifier: Modifier) {
    MessageScreen(
        LqIcon.HeartBroken, LqPalette.Red, "Out of hearts", "Review the glossary, then try again.", "Try again", onRetry,
        modifier,
        extra = { IconTextButton(LqIcon.Glossary, "Review glossary", onOpenGlossary) },
    )
}
