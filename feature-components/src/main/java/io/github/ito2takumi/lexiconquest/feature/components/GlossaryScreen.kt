package io.github.ito2takumi.lexiconquest.feature.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ito2takumi.lexiconquest.designsystem.LqPalette
import io.github.ito2takumi.lexiconquest.designsystem.LqTheme
import kotlinx.coroutines.launch

/** Glossary: all elements by unit. Has a section index and a back button (SPEC 6.2). */
@Composable
fun GlossaryScreen(viewModel: GlossaryViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val data by viewModel.data.collectAsStateWithLifecycle()
    val d = data
    if (d == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var indexOpen by remember { mutableStateOf(false) }

    // Position of each unit header in the LazyColumn (item 0 is the section index)
    val headerIndex = remember(d) {
        var i = 1
        d.units.associate { u -> (u.id to i).also { i += 1 + u.elementIds.size } }
    }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Back", color = LqPalette.Blue) }
            Text("Glossary", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { indexOpen = !indexOpen }) { Text(if (indexOpen) "Close index" else "Index") }
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "index") {
                if (indexOpen) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(LqTheme.colors.selectedBg).padding(8.dp),
                    ) {
                        d.units.forEachIndexed { n, u ->
                            Text(
                                "${n + 1}. ${u.icon} ${u.title} (Level ${u.level})",
                                modifier = Modifier.fillMaxWidth().clickable {
                                    indexOpen = false
                                    scope.launch { listState.scrollToItem(headerIndex.getValue(u.id)) }
                                }.padding(vertical = 8.dp, horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
            for (u in d.units) {
                item(key = u.id) {
                    Text(
                        "${u.icon} ${u.title} · Level ${u.level}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
                for (el in d.elementsOf(u)) {
                    item(key = "${u.id}/${el.id}") {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(LqTheme.colors.surfaceRaised).padding(12.dp),
                        ) {
                            Row {
                                Text(el.label, fontWeight = FontWeight.ExtraBold, color = LqPalette.GreenDark)
                                Text("  ${el.meaning}")
                            }
                            Text(
                                el.examples.joinToString(" · ") { e -> e.word + (e.ipa?.let { " /$it/" } ?: "") + " (${e.gloss})" },
                                color = LqTheme.colors.muted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}
