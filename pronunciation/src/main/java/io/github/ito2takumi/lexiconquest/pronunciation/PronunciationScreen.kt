package io.github.ito2takumi.lexiconquest.pronunciation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.ito2takumi.lexiconquest.designsystem.BackBar
import io.github.ito2takumi.lexiconquest.designsystem.LqIcon
import io.github.ito2takumi.lexiconquest.designsystem.LqIconImage
import io.github.ito2takumi.lexiconquest.designsystem.LqPalette
import io.github.ito2takumi.lexiconquest.designsystem.LqTheme
import io.github.ito2takumi.lexiconquest.designsystem.PrimaryButton
import io.github.ito2takumi.lexiconquest.pronunciation.db.PronunciationDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Step 1 of SPEC 7: say one word or short phrase and see its scores (on-device check) */
sealed interface PracticeState {
    data object Idle : PracticeState
    data object Listening : PracticeState
    data object Scoring : PracticeState
    data class Done(val result: AssessmentResult) : PracticeState
    data class Error(val kind: AssessmentException.Kind, val message: String) : PracticeState
}

class PronunciationViewModel(
    private val assessor: PronunciationAssessor,
    private val store: PronunciationStore,
) : ViewModel() {
    private val _state = MutableStateFlow<PracticeState>(PracticeState.Idle)
    val state: StateFlow<PracticeState> = _state.asStateFlow()

    /** Recording time in the current billing month (SPEC 7.2) */
    val usage: StateFlow<UsageSummary?> = store.usage.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setResetDay(day: Int) {
        viewModelScope.launch { store.setResetDay(day) }
    }

    fun assess(text: String) {
        if (text.isBlank() || _state.value == PracticeState.Listening || _state.value == PracticeState.Scoring) return
        // SPEC 7.2: stop scoring at 100% of the monthly limit
        if (usage.value?.level == Usage.Level.STOP) {
            _state.value = PracticeState.Error(AssessmentException.Kind.QUOTA, "Monthly limit reached")
            return
        }
        val ref = text.trim()
        _state.value = PracticeState.Listening
        viewModelScope.launch {
            _state.value = try {
                // SPEC 7.2.2: record on the device, keep only the voiced part; nothing is sent if no speech
                val pcm = SpeechRecorder.recordUntilSilence()
                    ?: throw AssessmentException(AssessmentException.Kind.NO_SPEECH, "No speech was heard")
                _state.value = PracticeState.Scoring
                val r = assessor.assess(ref, pcm)
                store.saveScored(ref, PronunciationStore.KIND_WORD, r)
                PracticeState.Done(r)
            } catch (e: AssessmentException) {
                if (e.countsTowardLimit) store.saveUnscored(ref, PronunciationStore.KIND_WORD, e.recordedSec)
                PracticeState.Error(e.kind, e.message ?: "")
            } catch (e: Exception) {
                android.util.Log.w("LQPron", "Scoring failed", e)
                PracticeState.Error(AssessmentException.Kind.OTHER, e.toString())
            }
        }
    }

    companion object {
        fun factory(config: AzureConfig, db: PronunciationDatabase): ViewModelProvider.Factory =
            viewModelFactory { initializer { PronunciationViewModel(PronunciationAssessor(config), PronunciationStore(db.dao())) } }
    }
}

/** Score color: 90+ green, 75+ yellow (SPEC 7.5 threshold), below that red */
private fun scoreColor(s: Double): Color = when {
    s >= 90 -> LqPalette.Green
    s >= 75 -> LqPalette.Gold
    else -> LqPalette.Red
}

private val SAMPLES = listOf("think", "this", "world", "rarely", "measure", "thirty-three", "very", "light and right")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PronunciationScreen(viewModel: PronunciationViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("think") }
    var micGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var micDenied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        micGranted = ok
        micDenied = !ok
        if (ok) viewModel.assess(text)
    }
    val lq = LqTheme.colors

    Column(modifier.fillMaxSize()) {
        BackBar("Pronunciation", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Say the word or phrase after pressing the button. Your voice is sent to Azure for scoring and is not saved.",
                color = lq.muted)
            usage?.let { UsageView(it, viewModel::setResetDay) }
            OutlinedTextField(text, { text = it }, label = { Text("Word or phrase") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SAMPLES.forEach { w -> FilterChip(selected = text == w, onClick = { text = w }, label = { Text(w) }) }
            }
            val busy = state == PracticeState.Listening || state == PracticeState.Scoring
            PrimaryButton(if (busy) "Listening…" else "Record and score", enabled = !busy && text.isNotBlank(), onClick = {
                if (micGranted) viewModel.assess(text) else permission.launch(Manifest.permission.RECORD_AUDIO)
            })
            if (micDenied) {
                // SPEC 7.7: when the microphone permission is denied, point to the settings screen
                Text("Microphone permission is needed. Turn it on in the app settings.", color = lq.wrongFg)
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                }) { Text("Open app settings", color = LqPalette.Blue) }
            }
            when (val s = state) {
                PracticeState.Listening -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.padding(end = 12.dp))
                    Text("Speak now… (stops by itself when you finish)")
                }
                PracticeState.Scoring -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.padding(end = 12.dp))
                    Text("Scoring…")
                }
                is PracticeState.Error -> Text(
                    when (s.kind) {
                        AssessmentException.Kind.NO_SPEECH -> "No speech was heard. Try again a little closer to the microphone."
                        AssessmentException.Kind.NETWORK -> "Could not reach Azure. Check the network connection."
                        AssessmentException.Kind.AUTH -> "Azure rejected the key or region. Check local.properties."
                        AssessmentException.Kind.QUOTA -> if (usage?.level == Usage.Level.STOP)
                            "This month's 5 hours are used up. Scoring stops until ${usage?.nextReset}."
                        else "The free quota or request limit was reached. Try again later."
                        AssessmentException.Kind.NOT_CONFIGURED -> "The Azure key or region is not set in local.properties."
                        AssessmentException.Kind.OTHER -> "Scoring failed: ${s.message}"
                    },
                    color = lq.wrongFg,
                )
                is PracticeState.Done -> ResultView(s.result)
                PracticeState.Idle -> Unit
            }
        }
    }
}

@Composable
private fun ResultView(r: AssessmentResult) {
    val lq = LqTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Heard: “${r.recognizedText}” (sent ${"%.1f".format(r.recordedSec)} s)", color = lq.muted)
        // SPEC 7.5: the strict score is the main one; Azure's own scores are shown small for comparison
        ScoreLabel("Strict score", StrictScore.overall(r))
        Text(
            "Azure: pronunciation ${r.pronunciation.toInt()} · accuracy ${r.accuracy.toInt()} · " +
                "fluency ${r.fluency.toInt()} · completeness ${r.completeness.toInt()}",
            style = MaterialTheme.typography.bodySmall, color = lq.muted,
        )
        r.words.forEach { w ->
            val ws = StrictScore.word(w)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lq.surfaceRaised).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(w.word, style = MaterialTheme.typography.titleLarge, color = scoreColor(ws), modifier = Modifier.weight(1f))
                    Text("Azure ${w.accuracy.toInt()}", style = MaterialTheme.typography.bodySmall, color = lq.muted,
                        modifier = Modifier.padding(end = 10.dp))
                    Text("${ws.toInt()}", style = MaterialTheme.typography.titleLarge, color = scoreColor(ws))
                }
                if (w.errorType != "None") Text("Issue: ${w.errorType}", color = lq.wrongFg, style = MaterialTheme.typography.bodySmall)
                w.phonemes.forEach { p ->
                    val ps = StrictScore.phoneme(p)
                    val heard = StrictScore.misheardAs(p)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("/${p.phoneme}/", color = scoreColor(ps), style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(end = 8.dp))
                        Text("${ps.toInt()}", color = scoreColor(ps), modifier = Modifier.padding(end = 12.dp))
                        // Not only color (SPEC 9): say in words which phoneme was heard instead
                        if (heard != null) {
                            LqIconImage(LqIcon.Close, "Wrong phoneme", tint = lq.wrongFg, size = 16.dp)
                            Text(" heard as /$heard/", style = MaterialTheme.typography.bodySmall, color = lq.wrongFg)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreLabel(label: String, v: Double) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = LqTheme.colors.muted)
        Text("${v.toInt()}", style = MaterialTheme.typography.headlineMedium, color = scoreColor(v))
    }
}

/** Monthly recording time against the 5-hour limit, and the billing reset day (SPEC 7.2) */
@Composable
private fun UsageView(u: UsageSummary, onResetDay: (Int) -> Unit) {
    val lq = LqTheme.colors
    val color = when (u.level) {
        Usage.Level.OK -> lq.muted
        Usage.Level.WARN -> LqPalette.Gold
        Usage.Level.STOP -> lq.wrongFg
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lq.surfaceRaised).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            "This month: ${"%.1f".format(u.usedSec / 60)} / ${(Usage.LIMIT_SEC / 60).toInt()} min (${(u.ratio * 100).toInt()}%)",
            color = color,
        )
        LinearProgressIndicator(progress = { u.ratio.toFloat().coerceIn(0f, 1f) }, color = color, modifier = Modifier.fillMaxWidth())
        when (u.level) {
            Usage.Level.WARN -> Text("Over 80% of the free 5 hours.", color = color, style = MaterialTheme.typography.bodySmall)
            Usage.Level.STOP -> Text("Limit reached. Scoring is stopped.", color = color, style = MaterialTheme.typography.bodySmall)
            Usage.Level.OK -> Unit
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Resets on day ${u.resetDay} (next: ${u.nextReset})", style = MaterialTheme.typography.bodySmall,
                color = lq.muted, modifier = Modifier.weight(1f))
            TextButton(onClick = { onResetDay(u.resetDay - 1) }, enabled = u.resetDay > 1) { Text("−") }
            TextButton(onClick = { onResetDay(u.resetDay + 1) }, enabled = u.resetDay < 28) { Text("+") }
        }
    }
}
