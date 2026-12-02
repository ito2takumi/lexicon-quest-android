package io.github.ito2takumi.lexiconquest

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.ito2takumi.lexiconquest.data.ContentRepository
import io.github.ito2takumi.lexiconquest.designsystem.BackBar
import io.github.ito2takumi.lexiconquest.designsystem.LqTheme

/** License notices for bundled data (SPEC 5.7, 9). */
@Composable
fun LicensesScreen(content: ContentRepository, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val cmudict by produceState("") { value = content.assetText("license_cmudict.txt") }
    val symbols by produceState("") { value = content.assetText("license_material_symbols.txt") }
    Column(Modifier.fillMaxSize()) {
        BackBar("Licenses", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("CMU Pronouncing Dictionary (CMUdict)", style = MaterialTheme.typography.titleMedium)
            Text(
                "IPA pronunciations in this app are generated from CMUdict " +
                    "(https://github.com/cmusphinx/cmudict).",
                color = LqTheme.colors.muted,
            )
            Text(cmudict, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            Text("Material Symbols", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
            Text(
                "UI icons are Material Symbols by Google (https://github.com/google/material-design-icons), " +
                    "licensed under the Apache License, Version 2.0.",
                color = LqTheme.colors.muted,
            )
            Text(symbols, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
        }
    }
}
