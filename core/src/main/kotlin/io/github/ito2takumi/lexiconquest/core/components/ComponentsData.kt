package io.github.ito2takumi.lexiconquest.core.components

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Contents of components.json (SPEC 5.2). */
@Serializable
data class ComponentsData(
    val schemaVersion: Int,
    val levels: List<LevelInfo>,
    val units: List<ComponentUnit>,
    val elements: List<Element>,
) {
    val elementById: Map<String, Element> by lazy { elements.associateBy { it.id } }

    /** The unit each element belongs to (one unit per element). */
    val unitOfElement: Map<String, ComponentUnit> by lazy {
        units.flatMap { u -> u.elementIds.map { it to u } }.toMap()
    }

    fun levelOf(elementId: String): Int = unitOfElement.getValue(elementId).level

    fun unitsOfLevel(level: Int): List<ComponentUnit> = units.filter { it.level == level }

    fun elementsOf(unit: ComponentUnit): List<Element> = unit.elementIds.map { elementById.getValue(it) }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): ComponentsData = json.decodeFromString(serializer(), text)
    }
}

@Serializable
data class LevelInfo(val level: Int, val name: String, val goal: String)

@Serializable
data class ComponentUnit(
    val id: String,
    val level: Int,
    /** p | r | s | o */
    val kind: String,
    val title: String,
    val elementIds: List<String>,
    /** Unit number in the Web version (index into RAW). Used for carrying over progress (SPEC 8.3) */
    val legacyIndex: Int? = null,
)

@Serializable
data class Element(
    val id: String,
    val forms: List<String>,
    val meaning: String,
    /** p | r | s */
    val kind: String,
    val origins: List<String>,
    val examples: List<Example>,
    val legacyKeys: List<String> = emptyList(),
) {
    /** Display form, e.g. "anti-/ant-" */
    val label: String get() = forms.joinToString("/")
    val reviewKey: String get() = "el:$id"
}

@Serializable
data class Example(
    val word: String,
    /** The element part is in brackets, e.g. "[anti]biotic" */
    val bracket: String,
    val gloss: String,
    /** IPA (SPEC 5.7). Shown without slashes */
    val ipa: String? = null,
    /** SPEC 5.8: photo and concept figure (only some example words) */
    val photo: io.github.ito2takumi.lexiconquest.core.media.Photo? = null,
    val plot: io.github.ito2takumi.lexiconquest.core.media.Plot? = null,
) {
    /** The element part blanked out, e.g. "＿＿＿biotic" */
    val blanked: String get() = bracket.replaceFirst(Regex("\\[.+?]"), "＿＿＿")
}
