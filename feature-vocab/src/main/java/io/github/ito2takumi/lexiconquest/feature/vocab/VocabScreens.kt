package io.github.ito2takumi.lexiconquest.feature.vocab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ito2takumi.lexiconquest.core.vocab.PackEntry
import io.github.ito2takumi.lexiconquest.core.vocab.VocabWord
import androidx.compose.ui.graphics.Color
import io.github.ito2takumi.lexiconquest.designsystem.BackBar
import io.github.ito2takumi.lexiconquest.designsystem.LqDots
import io.github.ito2takumi.lexiconquest.designsystem.LqIcon
import io.github.ito2takumi.lexiconquest.designsystem.TileBadge
import io.github.ito2takumi.lexiconquest.designsystem.monogram
import io.github.ito2takumi.lexiconquest.designsystem.LqPalette
import io.github.ito2takumi.lexiconquest.designsystem.LqTheme
import io.github.ito2takumi.lexiconquest.designsystem.LqTile
import io.github.ito2takumi.lexiconquest.designsystem.PrimaryButton

private val SECTION_TITLE = mapOf(
    "missed" to "Your diagnostic misses",
    "context" to "Reading in context",
    "academic" to "Academic vocabulary",
    "field" to "Field packs",
    "foundation" to "Foundation packs",
)

@Composable
private fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

/** Pack mark and color by section (SPEC 6.1): missed red (target), context violet, academic blue, field teal, foundation green */
fun packBadge(p: PackEntry): Triple<TileBadge, Color, Color> = when (p.section) {
    "missed" -> Triple(TileBadge.Symbol(LqIcon.Target), LqPalette.Red, LqPalette.RedDark)
    "context" -> Triple(TileBadge.Label(monogram(p.title)), LqPalette.Violet, LqPalette.VioletDark)
    "academic" -> Triple(TileBadge.Label(monogram(p.title)), LqPalette.Blue, LqPalette.BlueDark)
    "field" -> Triple(TileBadge.Label(monogram(p.title)), LqPalette.Teal, LqPalette.TealDark)
    else -> Triple(TileBadge.Label(monogram(p.title)), LqPalette.Green, LqPalette.GreenDark)
}

// ---------- Home ----------

@Composable
fun VocabHomeScreen(
    viewModel: VocabHomeViewModel,
    onOpenPack: (PackEntry) -> Unit,
    onReview: () -> Unit,
    onWordBank: () -> Unit,
    onDiagnostic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val s = state ?: return Loading(modifier)
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            val d = s.diagnostic
            LqTile(
                badge = TileBadge.Symbol(LqIcon.Diagnostic), iconColor = LqPalette.Gold, iconEdge = LqPalette.GoldDark,
                title = "Diagnostic",
                subtitle = if (d == null) "Take the test in the browser, then import your result here"
                else "${d.answers.count { it.correct }}/${d.answers.size} correct" +
                    (if (d.source == "legacy") " · from the Web version" else "") + " · import or view",
                onClick = onDiagnostic,
            )
        }
        if (s.dueReviewCount > 0) item {
            LqTile(TileBadge.Symbol(LqIcon.Review), "Vocabulary Review", "${s.dueReviewCount} due", onReview,
                iconColor = LqPalette.Orange, iconEdge = LqPalette.OrangeDark)
        }
        item {
            LqTile(TileBadge.Symbol(LqIcon.WordBank), "My Word Bank", "${s.wordBankCount} words · add your own", onWordBank,
                iconColor = LqPalette.Blue, iconEdge = LqPalette.BlueDark)
        }
        var lastSection: String? = null
        for (p in s.packs) {
            if (p.section != lastSection) {
                val sec = p.section
                item(key = "h_$sec") {
                    Text(SECTION_TITLE[sec] ?: sec, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
                }
                lastSection = sec
            }
            item(key = p.id) {
                val done = (0 until p.lessonCount).count { "${p.id}#$it" in s.donePackLessons }
                val allDone = done == p.lessonCount && p.lessonCount > 0
                val (badge, c, e) = packBadge(p)
                LqTile(
                    badge = if (allDone) TileBadge.Symbol(LqIcon.Crown) else badge,
                    iconColor = if (allDone) LqPalette.Gold else c,
                    iconEdge = if (allDone) LqPalette.GoldDark else e,
                    title = p.title,
                    subtitle = buildString {
                        if (p.weak) append("Weak field · ")
                        append("${p.wordIds.size} words")
                        p.score?.let { append(" · diagnostic $it") }
                    },
                    onClick = { onOpenPack(p) },
                    dots = done, dotsTotal = p.lessonCount,
                )
            }
        }
    }
}

// ---------- Pack (lesson list) ----------

@Composable
fun PackScreen(
    pack: PackEntry,
    homeViewModel: VocabHomeViewModel,
    dataViewModel: VocabDataViewModel,
    onStudy: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val home by homeViewModel.state.collectAsStateWithLifecycle()
    val words by dataViewModel.words.collectAsStateWithLifecycle()
    val w = words ?: return Loading(modifier)
    Column(modifier.fillMaxSize()) {
        BackBar(pack.title, onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items((0 until pack.lessonCount).toList()) { k ->
                val done = home?.donePackLessons?.contains("${pack.id}#$k") == true
                val (_, c, e) = packBadge(pack)
                LqTile(
                    badge = if (done) TileBadge.Symbol(LqIcon.Check) else TileBadge.Label("${k + 1}"),
                    iconColor = c, iconEdge = e,
                    title = "Lesson ${k + 1}",
                    subtitle = pack.lessonWords(k).mapNotNull { w[it]?.headword }.joinToString(", "),
                    onClick = { onStudy(k) },
                )
            }
        }
    }
}

// ---------- Study cards ----------

@Composable
fun StudyScreen(
    pack: PackEntry,
    lessonIndex: Int,
    dataViewModel: VocabDataViewModel,
    onStartQuiz: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val words by dataViewModel.words.collectAsStateWithLifecycle()
    val w = words ?: return Loading(modifier)
    Column(modifier.fillMaxSize()) {
        BackBar("Lesson ${lessonIndex + 1} · study", onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(pack.lessonWords(lessonIndex).mapNotNull { w[it] }) { WordCard(it) }
        }
        Box(Modifier.padding(16.dp)) { PrimaryButton("Start quiz", onClick = onStartQuiz) }
    }
}

/** Word card: word, IPA, part of speech, definition, example, breakdown, etymology */
@Composable
fun WordCard(word: VocabWord, modifier: Modifier = Modifier, stage: Int? = null) {
    val lq = LqTheme.colors
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(lq.surfaceRaised).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(word.headword, style = MaterialTheme.typography.titleLarge, color = LqTheme.colors.accentDark)
            word.ipa?.let { Text("  /$it/", color = lq.muted) }
            Text("  ${word.pos}", color = lq.muted, style = MaterialTheme.typography.labelMedium)
        }
        Text(word.definition, style = MaterialTheme.typography.bodyLarge)
        word.example?.let { Text(bracketBold(it), style = MaterialTheme.typography.bodyMedium, color = lq.muted) }
        word.breakdown?.let { Text("Word structure: ${it.display}", style = MaterialTheme.typography.bodySmall) }
        word.etymology?.let { Text("Origin: $it", style = MaterialTheme.typography.bodySmall, color = lq.muted) }
        word.context?.let { Text("In context: $it.", style = MaterialTheme.typography.bodySmall) }
        WordMedia(word.photo, word.plot, word.figure)
        if (stage != null) LqDots(stage, 5)
    }
}

/** Show the [...] part in bold */
fun bracketBold(text: String): AnnotatedString = buildAnnotatedString {
    val m = Regex("\\[(.+?)]").find(text)
    if (m == null) {
        append(text)
        return@buildAnnotatedString
    }
    append(text.substring(0, m.range.first))
    withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append(m.groupValues[1]) }
    append(text.substring(m.range.last + 1))
}

// ---------- Word bank ----------

@Composable
fun WordBankScreen(viewModel: WordBankViewModel, onReview: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val s = state ?: return Loading(modifier)
    var word by rememberSaveable { mutableStateOf("") }
    var meaning by rememberSaveable { mutableStateOf("") }
    var example by rememberSaveable { mutableStateOf("") }
    Column(modifier.fillMaxSize()) {
        BackBar("My Word Bank", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("${s.total} words · ${s.due} due · ${s.learned} well learned", color = LqTheme.colors.muted)
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(word, { word = it }, label = { Text("Word (e.g. tensile)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(meaning, { meaning = it }, label = { Text("Meaning in your own words") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(example, { example = it }, label = { Text("Example (optional, include the word)") }, modifier = Modifier.fillMaxWidth())
                    PrimaryButton("Add word", enabled = word.isNotBlank() && meaning.isNotBlank(), onClick = {
                        viewModel.add(word, meaning, example)
                        word = ""; meaning = ""; example = ""
                    })
                }
            }
            if (s.due > 0) item {
                PrimaryButton("Review ${s.due} due", onClick = onReview, color = LqPalette.Blue, edgeColor = LqPalette.BlueDark)
            }
            item { Text("Words", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp)) }
            items(s.rows, key = { it.word.id }) { r -> WordCard(r.word, stage = r.stage) }
        }
    }
}

// ---------- Diagnostic import ----------

@Composable
fun DiagnosticImportScreen(viewModel: DiagnosticImportViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val latest by viewModel.latest.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    Column(modifier.fillMaxSize()) {
        BackBar("Diagnostic", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Paste the result text from the diagnostic page (it starts with LQD2.).", color = LqTheme.colors.muted)
            OutlinedTextField(text, { text = it }, label = { Text("Result text") }, modifier = Modifier.fillMaxWidth().height(120.dp))
            PrimaryButton("Import diagnostic result", enabled = text.isNotBlank(), onClick = { viewModel.import(text) })
            when (val st = state) {
                is ImportState.Error -> Text("Could not import: ${st.message}", color = LqTheme.colors.wrongFg)
                is ImportState.Done -> {
                    val o = st.outcome
                    Text(
                        when (o.status) {
                            io.github.ito2takumi.lexiconquest.data.DiagnosticImport.Status.NEW -> "Imported."
                            io.github.ito2takumi.lexiconquest.data.DiagnosticImport.Status.REPLACED -> "Updated the same session with more answers."
                            io.github.ito2takumi.lexiconquest.data.DiagnosticImport.Status.KEPT -> "This session is already saved with as many answers or more. Nothing changed."
                        } + " ${o.addedToWordBank} words added to your Word Bank.",
                        color = LqTheme.colors.correctFg,
                    )
                    LaunchedEffect(st) { text = "" }
                }
                ImportState.Idle -> Unit
            }
            latest?.let { (r, scores) ->
                Text("Latest result", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
                Text("${r.answers.count { it.correct }} / ${r.answers.size} correct" +
                    (if (r.finished) "" else " · stopped early") +
                    (if (r.source == "legacy") " · from the Web version" else ""), color = LqTheme.colors.muted)
                scores.forEach { sc -> ScoreRow(sc) }
            }
        }
    }
}

@Composable
private fun ScoreRow(sc: DomainScore) {
    val color = when (sc.level) {
        "weak" -> LqPalette.Red
        "strong" -> LqPalette.Green
        else -> LqPalette.Yellow
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(sc.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        sc.level?.let { Text(it, color = color, style = MaterialTheme.typography.labelMedium) }
        Text("  ${sc.correct}/${sc.asked}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(72.dp))
    }
}
