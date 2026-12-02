package io.github.ito2takumi.lexiconquest.core.media

import kotlinx.serialization.Serializable

/** Photo of a word (SPEC 5.8). Fetched from the network when shown. With url, that fixed image; otherwise the image of Wikipedia's [topic] article */
@Serializable
data class Photo(val topic: String, val url: String? = null, val link: String? = null) {
    /** Source link shown under the image */
    val creditLink: String
        get() = link ?: "https://en.wikipedia.org/wiki/" + java.net.URLEncoder.encode(topic.replace(' ', '_'), "UTF-8").replace("+", "%20")
}

/** Concept figure (SPEC 5.8). Coordinates are in a 460x160 box */
@Serializable
data class Plot(val caption: String, val shapes: List<Shape>)

/** One shape of a concept figure. t = path | circle | rect | ellipse | text, cls = plot | axis | guide | spot | water | reef | sun */
@Serializable
data class Shape(
    val t: String,
    val cls: String? = null,
    val d: String? = null,
    val x: Float = 0f,
    val y: Float = 0f,
    val cx: Float = 0f,
    val cy: Float = 0f,
    val r: Float = 0f,
    val rx: Float = 0f,
    val ry: Float = 0f,
    val w: Float = 0f,
    val h: Float = 0f,
    val text: String? = null,
    val anchor: String? = null,
)

/** Flow-diagram text ("a → b ← c") split into boxes and arrows. arrows[i] sits between boxes[i] and boxes[i+1] */
data class Flow(val boxes: List<String>, val arrows: List<String>) {
    companion object {
        fun parse(figure: String): Flow {
            val parts = figure.split(Regex(" (→|←|↔) "))
            val arrows = Regex(" (→|←|↔) ").findAll(figure).map { it.groupValues[1] }.toList()
            return Flow(parts.map { it.trim() }, arrows)
        }
    }
}
