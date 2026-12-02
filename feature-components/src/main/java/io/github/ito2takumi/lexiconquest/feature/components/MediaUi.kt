package io.github.ito2takumi.lexiconquest.feature.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ito2takumi.lexiconquest.core.media.Flow
import io.github.ito2takumi.lexiconquest.core.media.Photo
import io.github.ito2takumi.lexiconquest.core.media.Plot
import io.github.ito2takumi.lexiconquest.designsystem.FlowDiagram
import io.github.ito2takumi.lexiconquest.designsystem.PlotFigure
import io.github.ito2takumi.lexiconquest.designsystem.PlotShape
import io.github.ito2takumi.lexiconquest.designsystem.WordPhoto

/** Photo, concept figure and flow diagram of a word (SPEC 5.8). Shows only what is present */
@Composable
internal fun WordMedia(photo: Photo?, plot: Plot?, figure: String?, modifier: Modifier = Modifier) {
    if (photo == null && plot == null && figure == null) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        photo?.let { WordPhoto(it.topic, it.url, it.creditLink) }
        when {
            plot != null -> PlotFigure(plot.caption, plot.shapes.map {
                PlotShape(it.t, it.cls, it.d, it.x, it.y, it.cx, it.cy, it.r, it.rx, it.ry, it.w, it.h, it.text, it.anchor)
            })
            figure != null -> Flow.parse(figure).let { FlowDiagram(it.boxes, it.arrows) }
        }
    }
}
