package io.github.ito2takumi.lexiconquest.feature.vocab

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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ito2takumi.lexiconquest.core.quiz.LessonState
import io.github.ito2takumi.lexiconquest.core.quiz.LessonStatus
import io.github.ito2takumi.lexiconquest.core.vocab.VocabQuestion
import io.github.ito2takumi.lexiconquest.core.vocab.VocabQuestionType
import io.github.ito2takumi.lexiconquest.designsystem.FeedbackTitle
import io.github.ito2takumi.lexiconquest.designsystem.LessonTopBar
import io.github.ito2takumi.lexiconquest.designsystem.LqIcon
import io.github.ito2takumi.lexiconquest.designsystem.LqPalette
import io.github.ito2takumi.lexiconquest.designsystem.MessageScreen
import io.github.ito2takumi.lexiconquest.designsystem.ResultStat
import io.github.ito2takumi.lexiconquest.designsystem.RetryLabel
import io.github.ito2takumi.lexiconquest.designsystem.LqProgressBar
import io.github.ito2takumi.lexiconquest.designsystem.LqTheme
import io.github.ito2takumi.lexiconquest.designsystem.OptionButton
import io.github.ito2takumi.lexiconquest.designsystem.OptionState
import io.github.ito2takumi.lexiconquest.designsystem.PrimaryButton

/** Vocabulary quiz (pack lesson / review). The layout follows the Word Components lesson (SPEC 6.1) */
@Composable
fun VocabLessonScreen(viewModel: VocabLessonViewModel, onClose: () -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    BackHandler(onBack = onClose)
    when (val s = state) {
        VocabLessonUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        VocabLessonUiState.Empty ->
            MessageScreen(LqIcon.Celebrate, LqPalette.Green, "Nothing to review", "No words are due today.", "Back", onClose, modifier)
        is VocabLessonUiState.Active -> when (s.lesson.status) {
            LessonStatus.IN_PROGRESS -> QuestionView(s.lesson, viewModel, onClose, modifier)
            LessonStatus.COMPLETED -> MessageScreen(
                LqIcon.Trophy, LqPalette.Green, "Lesson complete!", s.title, "Continue", onClose, modifier,
                enabled = s.reward != null,
                stats = {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        ResultStat("XP", LqIcon.Xp, s.reward?.xpGained?.toString() ?: "…", LqPalette.YellowDark)
                        ResultStat("Accuracy", null, "${s.lesson.accuracyPercent}%", LqPalette.Green)
                        ResultStat("Streak", LqIcon.Streak, s.reward?.streak?.toString() ?: "…", LqPalette.Orange)
                    }
                },
            )
            LessonStatus.FAILED -> MessageScreen(
                LqIcon.HeartBroken, LqPalette.Red, "Out of hearts", "Study the cards again, then retry.", "Try again", onRetry, modifier,
            )
        }
    }
}

@Composable
private fun QuestionView(l: LessonState<VocabQuestion>, vm: VocabLessonViewModel, onClose: () -> Unit, modifier: Modifier) {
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
        val lq = LqTheme.colors
        val bg = when (checked) {
            true -> lq.correctBg
            false -> lq.wrongBg
            null -> MaterialTheme.colorScheme.background
        }
        Column(
            Modifier.fillMaxWidth().background(bg).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (checked == null) {
                PrimaryButton("Check", onClick = vm::check, enabled = l.selected != null)
            } else {
                val fg = if (checked) lq.correctFg else lq.wrongFg
                FeedbackTitle(checked, fg)
                if (!checked) Text("Answer: ${q.correct}", color = fg)
                WordCard(q.word)
                q.context?.let { Text("Note: ${it.note}", style = MaterialTheme.typography.bodySmall) }
                PrimaryButton(
                    "Continue", onClick = vm::next,
                    color = if (checked) LqPalette.Green else LqPalette.Red,
                    edgeColor = if (checked) LqPalette.GreenDark else LqPalette.RedDark,
                )
            }
        }
    }
}

@Composable
private fun Prompt(q: VocabQuestion) {
    val label = when (q.type) {
        VocabQuestionType.WORD_TO_MEANING -> "What does this word mean?"
        VocabQuestionType.DEFINITION_TO_WORD -> "Which word fits this definition?"
        VocabQuestionType.CLOZE -> "Complete the sentence"
        VocabQuestionType.PARAPHRASE -> "Choose the closest paraphrase"
    }
    Text(label, color = LqTheme.colors.muted, style = MaterialTheme.typography.titleMedium)
    when (q.type) {
        VocabQuestionType.WORD_TO_MEANING -> {
            Text(q.prompt, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            q.word.ipa?.let { Text("/$it/", color = LqTheme.colors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
        }
        VocabQuestionType.DEFINITION_TO_WORD -> Text("“${q.prompt}”", style = MaterialTheme.typography.headlineSmall)
        VocabQuestionType.CLOZE -> Text(q.prompt, style = MaterialTheme.typography.titleLarge)
        VocabQuestionType.PARAPHRASE -> Text(bracketBold(q.prompt), style = MaterialTheme.typography.titleLarge)
    }
}
