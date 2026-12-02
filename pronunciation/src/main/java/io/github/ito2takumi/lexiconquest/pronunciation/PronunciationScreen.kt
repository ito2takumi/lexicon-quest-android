package io.github.ito2takumi.lexiconquest.pronunciation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** State of one recording and its scores (SPEC 7.4) */
sealed interface PracticeState {
    data object Idle : PracticeState
    data object Listening : PracticeState
    data object Scoring : PracticeState
    data class Done(val result: AssessmentResult) : PracticeState
    data class Error(val kind: AssessmentException.Kind, val message: String) : PracticeState
}

/**
 * The screens (SPEC 7.4): passage practice is the default; Practice opens the weak-sound list,
 * and its Start button opens phoneme practice
 */
enum class PracticeMode { PASSAGE, WEAK, DRILL }

/** The result of one phoneme-practice try: the word's strict score and the item after it (null: not tracked) */
data class DrillOutcome(val score: Double, val item: PracticeItem?)

class PronunciationViewModel(
    private val assessor: PronunciationAssessor,
    private val store: PronunciationStore,
    private val loadPassages: () -> List<Passage>,
    private val loadPracticeWords: () -> PracticeWordList,
    makeModelVoice: () -> ModelVoice,
) : ViewModel() {
    // Playback (SPEC 7.4-3): the last practice recording is kept in memory only, until the next word
    private val player = PcmPlayer()
    private val modelVoice: ModelVoice by lazy(makeModelVoice)
    private var lastRecording: ShortArray? = null
    private val _hasRecording = MutableStateFlow(false)
    val hasRecording: StateFlow<Boolean> = _hasRecording.asStateFlow()
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    private fun forgetRecording() {
        player.stop()
        if (_mode.value == PracticeMode.DRILL || lastRecording != null) runCatching { modelVoice.stop() }
        lastRecording = null
        _hasRecording.value = false
        _notice.value = null
    }

    /** "My voice": play the last recording again */
    fun playMine() {
        val pcm = lastRecording ?: return
        modelVoice.stop()
        viewModelScope.launch { player.play(pcm) }
    }

    /** "Model": the word read by the device's text-to-speech */
    fun playModel() {
        val card = _drillCards.value?.getOrNull(_drillIndex.value) ?: return
        player.stop()
        _notice.value = when (modelVoice.ready) {
            null -> "The voice is still starting. Try again in a moment."
            false -> "No US English voice found. Install one in the phone's text-to-speech settings."
            true -> if (modelVoice.speak(card.word.word)) null else "Could not play the model voice."
        }
    }

    override fun onCleared() {
        player.stop()
        runCatching { modelVoice.shutdown() }
    }

    private val _state = MutableStateFlow<PracticeState>(PracticeState.Idle)
    val state: StateFlow<PracticeState> = _state.asStateFlow()

    private val _mode = MutableStateFlow(PracticeMode.PASSAGE)
    val mode: StateFlow<PracticeMode> = _mode.asStateFlow()

    private val _passage = MutableStateFlow<Passage?>(null)
    val passage: StateFlow<Passage?> = _passage.asStateFlow()
    private var passages: List<Passage> = emptyList()

    /** Weak-sound figures per phoneme (SPEC 7.4-2); null until first read */
    private val _stats = MutableStateFlow<List<PhonemeStat>?>(null)
    val stats: StateFlow<List<PhonemeStat>?> = _stats.asStateFlow()

    /** Whether Practice has anything to offer: a weak sound or a check that is due (SPEC 7.4) */
    private val _practiceAvailable = MutableStateFlow(false)
    val practiceAvailable: StateFlow<Boolean> = _practiceAvailable.asStateFlow()

    private suspend fun refreshStats(): List<PhonemeStat> = store.phonemeStats().also { st ->
        _stats.value = st
        val now = System.currentTimeMillis()
        _practiceAvailable.value = st.any { it.isWeak } || store.practiceItems().any {
            (it.state == ItemState.CHECK7 || it.state == ItemState.CHECK30) && it.dueAt <= now
        }
    }

    // Phoneme practice (SPEC 7.4-3, 7.5.1)
    private var practiceWords: PracticeWordList? = null
    private val _drillTarget = MutableStateFlow<String?>(null)
    val drillTarget: StateFlow<String?> = _drillTarget.asStateFlow()
    private val _drillCards = MutableStateFlow<List<DrillCard>?>(null)
    val drillCards: StateFlow<List<DrillCard>?> = _drillCards.asStateFlow()
    private val _drillIndex = MutableStateFlow(0)
    val drillIndex: StateFlow<Int> = _drillIndex.asStateFlow()
    private val _drillOutcome = MutableStateFlow<DrillOutcome?>(null)
    val drillOutcome: StateFlow<DrillOutcome?> = _drillOutcome.asStateFlow()

    /** The trimmer of the recording in progress, so that Stop can end it */
    @Volatile private var trimmer: SpeechTrimmer? = null

    /** Recording time in the current billing month (SPEC 7.2) */
    val usage: StateFlow<UsageSummary?> = store.usage.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val busy: Boolean get() = _state.value == PracticeState.Listening || _state.value == PracticeState.Scoring

    init {
        viewModelScope.launch {
            passages = withContext(Dispatchers.IO) { loadPassages() }
            val weak = WeakPhonemes.weakSet(refreshStats())
            _passage.value = Passages.pickNext(passages, store.passageAttempts(), null, weak)
        }
    }

    fun setResetDay(day: Int) {
        viewModelScope.launch { store.setResetDay(day) }
    }

    fun setMode(m: PracticeMode) {
        if (busy || m == _mode.value) return
        _mode.value = m
        _state.value = PracticeState.Idle
        if (m == PracticeMode.WEAK) viewModelScope.launch { refreshStats() }
        if (m == PracticeMode.DRILL) {
            modelVoice // start the engine early so that Model is ready after the first try
            startDrill(_drillTarget.value)
        } else {
            forgetRecording()
        }
    }

    /** The sound to practice, chosen on the weak-sound list */
    fun selectTarget(arpabet: String) {
        if (!busy) _drillTarget.value = arpabet
    }

    /** Back inside the module: practice -> weak sounds -> passage. False when the module should close */
    fun back(): Boolean {
        if (busy) return true
        return when (_mode.value) {
            PracticeMode.DRILL -> { setMode(PracticeMode.WEAK); true }
            PracticeMode.WEAK -> { setMode(PracticeMode.PASSAGE); true }
            PracticeMode.PASSAGE -> false
        }
    }

    /**
     * A new set for [target] (SPEC 7.5.1); null = the worst weak sound. With no weak sound the set holds only
     * the checks that are due.
     */
    fun startDrill(target: String?) {
        if (busy) return
        _drillCards.value = null
        _drillOutcome.value = null
        forgetRecording()
        _state.value = PracticeState.Idle
        viewModelScope.launch {
            val list = practiceWords ?: withContext(Dispatchers.IO) { loadPracticeWords() }.also { practiceWords = it }
            val stats = refreshStats()
            val weak = stats.filter { it.isWeak }
            val t = target?.takeIf { a -> weak.any { it.arpabet == a } } ?: weak.firstOrNull()?.arpabet
            val stat = stats.firstOrNull { it.arpabet == t }
            if (stat != null) store.seedMistakes(stat)
            val confused = stat?.confusions?.firstOrNull()?.first?.let(Phonemes::toArpabet)
            _drillTarget.value = t
            _drillIndex.value = 0
            _drillCards.value = Drill.buildSet(list, t ?: "", store.practiceItems(), System.currentTimeMillis(), confused, store.drilledWords())
        }
    }

    fun assessDrill() {
        val card = _drillCards.value?.getOrNull(_drillIndex.value) ?: return
        _drillOutcome.value = null
        forgetRecording()
        record(card.word.word, PronunciationStore.KIND_DRILL, SpeechTrimmer.forWord(), { pcm -> assessor.assess(card.word.word, pcm) },
            playBack = true) { r ->
            val w = r.words.firstOrNull { it.errorType != "Insertion" }
            val score = if (w != null) StrictScore.word(w) else StrictScore.overall(r)
            _drillOutcome.value = DrillOutcome(score, store.applyPractice(card.word.word, card.target, score))
        }
    }

    /** The next word of the set; after the last one a new set for the same sound */
    fun nextDrillCard() {
        if (busy) return
        val cards = _drillCards.value ?: return
        if (_drillIndex.value + 1 >= cards.size) {
            startDrill(_drillTarget.value)
        } else {
            _drillIndex.value += 1
            _drillOutcome.value = null
            forgetRecording()
            _state.value = PracticeState.Idle
        }
    }

    /** Another passage: fewest attempts first, never the one on screen (SPEC 7.6) */
    fun nextPassage() {
        if (busy) return
        viewModelScope.launch {
            val weak = WeakPhonemes.weakSet(_stats.value ?: refreshStats())
            _passage.value = Passages.pickNext(passages, store.passageAttempts(), _passage.value?.id, weak)
            _state.value = PracticeState.Idle
        }
    }

    /** The Stop button: end the recording now and score what was said */
    fun stop() {
        trimmer?.requestStop()
    }

    fun assessPassage() {
        val p = _passage.value ?: return
        record(p.text, PronunciationStore.KIND_PASSAGE, SpeechTrimmer.forPassage(), score = { pcm -> assessor.assessPassage(p.text, pcm) })
    }

    private fun record(
        ref: String,
        kind: String,
        t: SpeechTrimmer,
        score: suspend (ShortArray) -> AssessmentResult,
        playBack: Boolean = false,
        onScored: suspend (AssessmentResult) -> Unit = {},
    ) {
        if (busy) return
        // SPEC 7.2: stop scoring at 100% of the monthly limit
        if (usage.value?.level == Usage.Level.STOP) {
            _state.value = PracticeState.Error(AssessmentException.Kind.QUOTA, "Monthly limit reached")
            return
        }
        _state.value = PracticeState.Listening
        trimmer = t
        viewModelScope.launch {
            _state.value = try {
                // SPEC 7.2.2: record on the device, keep only the voiced part; nothing is sent if no speech
                val pcm = SpeechRecorder.recordUntilSilence(t)
                    ?: throw AssessmentException(AssessmentException.Kind.NO_SPEECH, "No speech was heard")
                trimmer = null
                _state.value = PracticeState.Scoring
                val r = if (playBack) {
                    // SPEC 7.4-3: play the recording back while it is being scored; show the result after both
                    lastRecording = pcm
                    _hasRecording.value = true
                    coroutineScope {
                        val playing = async { player.play(pcm) }
                        try {
                            score(pcm)
                        } finally {
                            playing.await()
                        }
                    }
                } else {
                    score(pcm)
                }
                store.saveScored(ref, kind, r)
                onScored(r)
                refreshStats()
                PracticeState.Done(r)
            } catch (e: AssessmentException) {
                if (e.countsTowardLimit) store.saveUnscored(ref, kind, e.recordedSec)
                PracticeState.Error(e.kind, e.message ?: "")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("LQPron", "Scoring failed", e)
                PracticeState.Error(AssessmentException.Kind.OTHER, e.toString())
            } finally {
                trimmer = null
            }
        }
    }

    companion object {
        fun factory(config: AzureConfig, db: PronunciationDatabase, context: Context): ViewModelProvider.Factory {
            val app = context.applicationContext
            return viewModelFactory {
                initializer {
                    PronunciationViewModel(
                        PronunciationAssessor(config), PronunciationStore(db.dao()),
                        loadPassages = { Passages.load(app) },
                        loadPracticeWords = { PracticeWordList.load(app) },
                        makeModelVoice = { ModelVoice(app) },
                    )
                }
            }
        }
    }
}

/** Score color: 90+ green, 75+ yellow (SPEC 7.5 threshold), below that red */
private fun scoreColor(s: Double): Color = when {
    s >= 90 -> LqPalette.Green
    s >= 75 -> LqPalette.Gold
    else -> LqPalette.Red
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PronunciationScreen(viewModel: PronunciationViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val goBack: () -> Unit = { if (!viewModel.back()) onBack() }
    BackHandler(onBack = goBack)
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    val mode by viewModel.mode.collectAsStateWithLifecycle()
    val passage by viewModel.passage.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val drillCards by viewModel.drillCards.collectAsStateWithLifecycle()
    val drillIndex by viewModel.drillIndex.collectAsStateWithLifecycle()
    val drillTarget by viewModel.drillTarget.collectAsStateWithLifecycle()
    val drillOutcome by viewModel.drillOutcome.collectAsStateWithLifecycle()
    val drillCard = drillCards?.getOrNull(drillIndex)
    val practiceAvailable by viewModel.practiceAvailable.collectAsStateWithLifecycle()
    val hasRecording by viewModel.hasRecording.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    var micGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var micDenied by remember { mutableStateOf(false) }
    val start: () -> Unit = {
        when (mode) {
            PracticeMode.PASSAGE -> viewModel.assessPassage()
            PracticeMode.DRILL -> viewModel.assessDrill()
            PracticeMode.WEAK -> Unit
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        micGranted = ok
        micDenied = !ok
        if (ok) start()
    }
    val lq = LqTheme.colors
    val busy = state == PracticeState.Listening || state == PracticeState.Scoring

    Column(modifier.fillMaxSize()) {
        BackBar(
            when (mode) {
                PracticeMode.PASSAGE -> "Pronunciation"
                PracticeMode.WEAK -> "Weak sounds"
                PracticeMode.DRILL -> "Practice"
            },
            goBack,
        )
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (mode == PracticeMode.PASSAGE) usage?.let { UsageView(it, viewModel::setResetDay) }
            // Practice appears only when there is something to practice (SPEC 7.4)
            if (mode == PracticeMode.PASSAGE && practiceAvailable) {
                PrimaryButton("Practice weak sounds", enabled = !busy, onClick = { viewModel.setMode(PracticeMode.WEAK) })
            }
            when (mode) {
                PracticeMode.PASSAGE -> passage?.let { p ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lq.surfaceRaised).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(p.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(if (p.topic == "science") "Science" else "Daily life", style = MaterialTheme.typography.labelSmall, color = lq.muted)
                        }
                        Text(p.text, style = MaterialTheme.typography.bodyLarge)
                    }
                    Text("Read it aloud at a natural pace. Press Stop when you finish (it also stops after 3 seconds of silence).",
                        style = MaterialTheme.typography.bodySmall, color = lq.muted)
                }
                PracticeMode.WEAK -> WeakSoundsView(stats, drillTarget, viewModel::selectTarget) {
                    viewModel.setMode(PracticeMode.DRILL)
                }
                PracticeMode.DRILL -> DrillHeader(drillTarget, drillCards, drillIndex)
            }
            if (mode == PracticeMode.WEAK || (mode == PracticeMode.DRILL && drillCard == null)) {
                // The list only; practice of weak sounds comes with the phoneme practice screen (SPEC 7.4-3)
            } else if (mode == PracticeMode.PASSAGE && state == PracticeState.Listening) {
                PrimaryButton("Stop", onClick = viewModel::stop)
            } else {
                PrimaryButton(if (busy) "Listening…" else "Record and score",
                    enabled = !busy && (mode != PracticeMode.PASSAGE || passage != null), onClick = {
                        if (micGranted) start() else permission.launch(Manifest.permission.RECORD_AUDIO)
                    })
            }
            if (mode == PracticeMode.PASSAGE) {
                TextButton(onClick = viewModel::nextPassage, enabled = !busy) { Text("Another passage", color = LqPalette.Blue) }
            }
            if (mode == PracticeMode.DRILL && drillCard != null) {
                TextButton(onClick = viewModel::nextDrillCard, enabled = !busy) {
                    Text(if (drillIndex + 1 >= (drillCards?.size ?: 0)) "New set" else "Next word", color = LqPalette.Blue)
                }
            }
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
                    Text(if (mode == PracticeMode.DRILL) "Speak now… (stops by itself when you finish)" else "Reading… press Stop when you finish")
                }
                PracticeState.Scoring -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.padding(end = 12.dp))
                    Text(if (mode == PracticeMode.DRILL) "Playing back your voice… scoring" else "Scoring…")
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
                is PracticeState.Done -> when (mode) {
                    PracticeMode.PASSAGE -> PassageResultView(s.result)
                    PracticeMode.WEAK -> Unit
                    PracticeMode.DRILL -> {
                        drillOutcome?.let { DrillOutcomeView(it) }
                        // SPEC 7.4-3: compare your own voice with the model
                        drillCard?.let { c ->
                            if (c.word.ipa.isNotEmpty()) {
                                Text("Model: ${c.word.word}  /${c.word.ipa}/", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PrimaryButton("My voice", onClick = viewModel::playMine, enabled = hasRecording,
                                modifier = Modifier.weight(1f), color = LqPalette.Blue, edgeColor = LqPalette.BlueDark)
                            PrimaryButton("Model", onClick = viewModel::playModel, modifier = Modifier.weight(1f),
                                color = LqPalette.Green, edgeColor = LqPalette.GreenDark)
                        }
                        notice?.let { Text(it, color = lq.wrongFg, style = MaterialTheme.typography.bodySmall) }
                        ResultView(s.result)
                    }
                }
                PracticeState.Idle -> Unit
            }
        }
    }
}

/** Passage result (SPEC 7.4-1): the text colored by word, then the words to work on with their phonemes */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PassageResultView(r: AssessmentResult) {
    val lq = LqTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Sent ${"%.1f".format(r.recordedSec)} s of audio", color = lq.muted)
        ScoreLabel("Strict score", StrictScore.overall(r))
        Text(
            "Azure: pronunciation ${r.pronunciation.toInt()} · accuracy ${r.accuracy.toInt()} · " +
                "fluency ${r.fluency.toInt()} · completeness ${r.completeness.toInt()}",
            style = MaterialTheme.typography.bodySmall, color = lq.muted,
        )
        FlowRow(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lq.surfaceRaised).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            r.words.forEach { w ->
                val ws = StrictScore.word(w)
                when (w.errorType) {
                    // Not only color (SPEC 9): omitted words are struck through, inserted ones in brackets
                    "Omission" -> Text(w.word, color = LqPalette.Red, style = MaterialTheme.typography.bodyLarge,
                        textDecoration = TextDecoration.LineThrough)
                    "Insertion" -> Text("[${w.word}]", color = lq.muted, style = MaterialTheme.typography.bodyLarge,
                        fontStyle = FontStyle.Italic)
                    else -> Row {
                        Text(w.word, color = scoreColor(ws), style = MaterialTheme.typography.bodyLarge)
                        if (ws < 90) Text("${ws.toInt()}", color = scoreColor(ws), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        val omitted = r.words.count { it.errorType == "Omission" }
        if (omitted > 0) Text("Skipped words: $omitted (struck through)", color = lq.wrongFg, style = MaterialTheme.typography.bodySmall)
        val weak = r.words.filter { it.errorType != "Omission" && it.errorType != "Insertion" && StrictScore.word(it) < 75 }
            .sortedBy { StrictScore.word(it) }
        if (weak.isNotEmpty()) {
            Text("Words to work on", style = MaterialTheme.typography.titleMedium)
            weak.forEach { WordCard(it) }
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
        r.words.forEach { WordCard(it) }
    }
}

/** One word: strict score, Azure's score, and each phoneme with what was heard instead (SPEC 7.4-1) */
@Composable
private fun WordCard(w: WordScore) {
    val lq = LqTheme.colors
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

/**
 * Weak-sound list (SPEC 7.4-2), opened by Practice: only the weak sounds (mean strict score of the latest 10
 * below 90), worst first, with the change from the 10 before, what they were heard as and recent mistakes.
 * Tap one to choose it; Start opens phoneme practice for it.
 */
@Composable
private fun WeakSoundsView(stats: List<PhonemeStat>?, target: String?, onSelect: (String) -> Unit, onStart: () -> Unit) {
    val lq = LqTheme.colors
    if (stats == null) {
        CircularProgressIndicator()
        return
    }
    val weak = stats.filter { it.isWeak }
    val chosen = target?.takeIf { t -> weak.any { it.arpabet == t } } ?: weak.firstOrNull()?.arpabet
    PrimaryButton(
        if (chosen != null) "Start practice: /${Phonemes.ARPABET_TO_AZURE[chosen] ?: chosen}/" else "Start practice (checks due)",
        onClick = { if (chosen != null) onSelect(chosen); onStart() },
    )
    Text(
        if (weak.isEmpty()) "No weak sounds right now. Only the words due for a check will come up."
        else "Sounds averaging below ${WeakPhonemes.THRESHOLD.toInt()} over the last ${WeakPhonemes.WINDOW} times. Tap one to choose it.",
        style = MaterialTheme.typography.bodySmall, color = lq.muted,
    )
    weak.forEach { st ->
        val selected = st.arpabet == chosen
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(if (selected) lq.accent.copy(alpha = 0.15f) else lq.surfaceRaised)
                .clickable { onSelect(st.arpabet) }.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("/${st.ipa}/", style = MaterialTheme.typography.titleLarge, color = scoreColor(st.recentAvg),
                    modifier = Modifier.padding(end = 8.dp))
                // Not only color (SPEC 9): the chosen one says so in words
                if (selected) Text("CHOSEN", style = MaterialTheme.typography.labelSmall, color = lq.accent)
                Spacer(Modifier.weight(1f))
                Text("${st.recentAvg.toInt()}", style = MaterialTheme.typography.titleLarge, color = scoreColor(st.recentAvg))
            }
            val trend = st.previousAvg?.let { prev ->
                val d = (st.recentAvg - prev).toInt()
                when {
                    d > 0 -> "up $d from ${prev.toInt()}"
                    d < 0 -> "down ${-d} from ${prev.toInt()}"
                    else -> "same as before (${prev.toInt()})"
                }
            } ?: "not enough records to compare yet"
            Text("Last ${st.recentCount} times · $trend", style = MaterialTheme.typography.bodySmall, color = lq.muted)
            if (st.confusions.isNotEmpty()) {
                Text("Heard as: " + st.confusions.joinToString("  ") { (ph, n) -> "/$ph/ ×$n" },
                    style = MaterialTheme.typography.bodySmall, color = lq.wrongFg)
            }
            if (st.recentErrors.isNotEmpty()) {
                Text("Recent mistakes: " + st.recentErrors.joinToString(", ") { e ->
                    e.word + (if (e.heard.isNotEmpty()) " (/${e.heard}/)" else "") + " ${e.strict.toInt()}"
                }, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun slotLabel(c: DrillCard): String {
    val ipa = Phonemes.ARPABET_TO_AZURE[c.target] ?: c.target
    return when (c.slot) {
        Slot.CHECK -> "Check: a word you mastered (/$ipa/)"
        Slot.LEARNING -> "Again: a word you missed (/$ipa/)"
        Slot.INITIAL -> "/$ipa/ at the start"
        Slot.MEDIAL -> "/$ipa/ in the middle"
        Slot.FINAL -> "/$ipa/ at the end"
        Slot.PAIR -> "Pair with “${c.pairWith}”: listen for /$ipa/"
    }
}

/** Phoneme practice (SPEC 7.4-3): the sound being practiced and the current word */
@Composable
private fun DrillHeader(target: String?, cards: List<DrillCard>?, index: Int) {
    val lq = LqTheme.colors
    if (cards == null) {
        CircularProgressIndicator()
        return
    }
    if (cards.isEmpty()) {
        Text("Nothing to practice right now.", color = lq.muted)
        return
    }
    if (target != null) {
        Text("Practicing /${Phonemes.ARPABET_TO_AZURE[target] ?: target}/", style = MaterialTheme.typography.titleMedium)
    }
    val c = cards[index]
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lq.surfaceRaised).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(slotLabel(c), style = MaterialTheme.typography.bodySmall, color = lq.muted, modifier = Modifier.weight(1f))
            Text("${index + 1} / ${cards.size}", style = MaterialTheme.typography.labelSmall, color = lq.muted)
        }
        Text(c.word.word, style = MaterialTheme.typography.headlineMedium)
        if (c.word.ipa.isNotEmpty()) Text("/${c.word.ipa}/", style = MaterialTheme.typography.titleMedium, color = lq.muted)
    }
}

/** What one try did to the word's progress (SPEC 7.5) */
@Composable
private fun DrillOutcomeView(o: DrillOutcome) {
    val lq = LqTheme.colors
    val pass = o.score >= Mastery.PASS
    val item = o.item
    val text = when {
        item == null -> "Good: ${o.score.toInt()} on the first try."
        item.state == ItemState.LEARNING -> (if (pass) "Pass! " else "Not yet (${Mastery.PASS.toInt()} needed). ") +
            "Passes: ${item.passes} of ${Mastery.REQUIRED_PASSES}"
        item.state == ItemState.CHECK7 -> "Mastered! Check again on ${java.time.Instant.ofEpochMilli(item.dueAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()}."
        item.state == ItemState.CHECK30 -> "Passed the check. Next check on ${java.time.Instant.ofEpochMilli(item.dueAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()}."
        else -> "Done: this word is mastered for good."
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        LqIconImage(if (pass) LqIcon.Done else LqIcon.Close, if (pass) "Pass" else "Not yet",
            tint = if (pass) LqPalette.Green else lq.wrongFg, size = 20.dp)
        Text(" $text", color = if (pass) LqPalette.Green else lq.wrongFg)
    }
}
