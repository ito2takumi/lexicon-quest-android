package io.github.ito2takumi.lexiconquest.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser

// ---------- Concept figure (SPEC 5.8) ----------

/** One shape of a concept figure (the designsystem copy of core's Shape) */
data class PlotShape(
    val t: String, val cls: String?, val d: String?, val x: Float, val y: Float, val cx: Float, val cy: Float,
    val r: Float, val rx: Float, val ry: Float, val w: Float, val h: Float, val text: String?, val anchor: String?,
)

private const val PLOT_W = 460f
private const val PLOT_H = 160f

/** Draw a concept figure (460x160 coordinates) scaled to the width. Colors follow the Web version's CSS */
@Composable
fun PlotFigure(caption: String, shapes: List<PlotShape>, modifier: Modifier = Modifier) {
    val lq = LqTheme.colors
    val fg = MaterialTheme.colorScheme.onSurface
    val blue = LqPalette.Blue
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val textStyle = remember(density, fg) { TextStyle(color = fg, fontSize = with(density) { 14f.toSp() }) }
    val paths = remember(shapes) { shapes.map { s -> s.d?.let { PathParser.createPathFromPathData(it).asComposePath() } } }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().aspectRatio(PLOT_W / PLOT_H)
                .semantics { contentDescription = caption },
        ) {
            val k = size.width / PLOT_W
            scale(k, pivot = Offset.Zero) {
                shapes.forEachIndexed { i, s ->
                    val fill = when (s.cls) {
                        "spot" -> blue
                        "sun" -> Color(0xFFF5BB54)
                        "water" -> Color(0xFF7AD3EF).copy(alpha = 0.63f)
                        "reef" -> Color(0xFF70B87F)
                        else -> null
                    }
                    val stroke = when (s.cls) {
                        "plot" -> Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        "axis" -> Stroke(1.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        "guide" -> Stroke(1.4f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
                        else -> null
                    }
                    val strokeColor = if (s.cls == "plot") blue else lq.muted
                    when (s.t) {
                        "path" -> paths[i]?.let { p ->
                            if (stroke != null) drawPath(p, strokeColor, style = stroke) else if (fill != null) drawPath(p, fill)
                        }
                        "circle" -> {
                            if (fill != null) drawCircle(fill, s.r, Offset(s.cx, s.cy))
                            if (stroke != null) drawCircle(strokeColor, s.r, Offset(s.cx, s.cy), style = stroke)
                        }
                        "ellipse" -> fill?.let { drawOval(it, Offset(s.cx - s.rx, s.cy - s.ry), Size(s.rx * 2, s.ry * 2)) }
                        "rect" -> fill?.let { drawRect(it, Offset(s.x, s.y), Size(s.w, s.h)) }
                        "text" -> s.text?.let { t ->
                            val layout = measurer.measure(t, textStyle)
                            val left = if (s.anchor == "middle") s.x - layout.size.width / 2f else s.x
                            drawText(layout, topLeft = Offset(left, s.y - layout.firstBaseline))
                        }
                    }
                }
            }
        }
        Text("$caption.", style = MaterialTheme.typography.bodySmall, color = lq.muted, textAlign = TextAlign.Center)
    }
}

// ---------- Flow diagram (SPEC 5.8) ----------

/** Short text split by → ← ↔, drawn as boxes stacked top to bottom. Same as the Web version (→ becomes ↓, ← becomes ↑) */
@Composable
fun FlowDiagram(boxes: List<String>, arrows: List<String>, modifier: Modifier = Modifier) {
    val lq = LqTheme.colors
    Column(
        modifier.fillMaxWidth().semantics { contentDescription = boxes.joinToString(", ") },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        boxes.forEachIndexed { i, b ->
            Text(
                b,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 340.dp).fillMaxWidth()
                    .border(1.dp, lq.border, RoundedCornerShape(9.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
            )
            arrows.getOrNull(i)?.let { a ->
                Text(
                    when (a) { "↔" -> "↕"; "←" -> "↑"; else -> "↓" },
                    color = LqTheme.colors.accent, style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

// ---------- Photo (SPEC 5.8) ----------

/** Where photos come from (provided by the app). Returns null if there is no network or it cannot be fetched. Not saved */
fun interface PhotoSource {
    suspend fun load(topic: String, url: String?): ImageBitmap?
}

val LocalPhotoSource = staticCompositionLocalOf<PhotoSource?> { null }

/** Photo of a word plus the source link. Nothing is shown until it loads, or if it cannot be loaded */
@Composable
fun WordPhoto(topic: String, url: String?, creditLink: String, modifier: Modifier = Modifier) {
    val source = LocalPhotoSource.current ?: return
    val image by produceState<ImageBitmap?>(null, topic, url) { value = source.load(topic, url) }
    val img = image ?: return
    val uri = LocalUriHandler.current
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            img, contentDescription = "Photo: $topic", contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).clip(RoundedCornerShape(10.dp)),
        )
        Text(
            "Image: $topic (source)",
            style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.Underline),
            color = LqPalette.Blue,
            modifier = Modifier.padding(top = 4.dp).semantics { contentDescription = "Open image source for $topic" }
                .clickable { runCatching { uri.openUri(creditLink) } },
        )
    }
}
