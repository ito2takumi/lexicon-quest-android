package io.github.ito2takumi.lexiconquest.core.vocab

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Contents of the Vocabulary Lab JSON (SPEC 5.3). */
data class VocabData(
    val domains: List<Domain>,
    val words: List<VocabWord>,
    val packs: List<VocabPack>,
    val context: List<ContextItem>,
) {
    val wordById: Map<String, VocabWord> = words.associateBy { it.id }
    val contextByWordId: Map<String, ContextItem> = context.associateBy { it.wordId }
    val domainName: Map<String, String> = domains.associate { it.id to it.name }
    val domainOrder: Map<String, Int> = domains.withIndex().associate { (i, d) -> d.id to i }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(wordsJson: String, packsJson: String, contextJson: String): VocabData {
            val w = json.decodeFromString(WordsFile.serializer(), wordsJson)
            val p = json.decodeFromString(PacksFile.serializer(), packsJson)
            val c = json.decodeFromString(ContextFile.serializer(), contextJson)
            return VocabData(w.domains, w.words, p.packs, c.items)
        }
    }
}

@Serializable
data class Domain(val id: String, val name: String)

@Serializable
data class VocabWord(
    val id: String,
    val headword: String,
    /** noun | verb | adj | adv | phrase */
    val pos: String,
    val definition: String,
    /** The target word is in [...]. null if there is none */
    val example: String? = null,
    val etymology: String? = null,
    val domain: String? = null,
    val difficulty: Int = 2,
    val inDiagnosticPool: Boolean = false,
    val ipa: String? = null,
    val breakdown: Breakdown? = null,
    val legacyHeadwords: List<String> = emptyList(),
    val legacyDiagnosticIndex: Int? = null,
    /** SPEC 5.8: In context sentence, flow-diagram text, concept figure, photo */
    val context: String? = null,
    val figure: String? = null,
    val plot: io.github.ito2takumi.lexiconquest.core.media.Plot? = null,
    val photo: io.github.ito2takumi.lexiconquest.core.media.Photo? = null,
) {
    val reviewKey: String get() = "wd:$id"
}

@Serializable
data class Breakdown(val text: String? = null, val parts: List<BreakdownPart> = emptyList()) {
    /** Display text: the hand-written explanation if there is one; otherwise "part (meaning) + ..." */
    val display: String
        get() = text ?: parts.filter { it.meaning != null || it.text.length > 1 }
            .joinToString(" + ") { p -> p.text + (p.meaning?.let { " ($it)" } ?: "") }
}

@Serializable
data class BreakdownPart(val text: String, val meaning: String? = null, val elementId: String? = null)

@Serializable
data class VocabPack(
    val id: String,
    val title: String,
    /** foundation | field | gap | phrase | context */
    val group: String,
    val domain: String? = null,
    val wordIds: List<String>,
    val legacyIds: List<String> = emptyList(),
)

@Serializable
data class ContextItem(
    val id: String,
    val wordId: String,
    val note: String,
    val sentence: String,
    val correct: String,
    val distractors: List<String>,
)

@Serializable
private data class WordsFile(val schemaVersion: Int, val domains: List<Domain>, val words: List<VocabWord>)

@Serializable
private data class PacksFile(val schemaVersion: Int, val packs: List<VocabPack>)

@Serializable
private data class ContextFile(val schemaVersion: Int, val items: List<ContextItem>)

/** Turn the first [...] into a blank */
fun blankOut(example: String): String = example.replaceFirst(Regex("\\[.+?]"), "＿＿＿")
