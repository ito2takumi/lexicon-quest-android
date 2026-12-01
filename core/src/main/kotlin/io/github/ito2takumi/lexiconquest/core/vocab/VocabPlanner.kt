package io.github.ito2takumi.lexiconquest.core.vocab

import io.github.ito2takumi.lexiconquest.core.srs.ReviewState
import io.github.ito2takumi.lexiconquest.core.srs.SpacedRepetition

/** A pack on the list. Missed-word packs are built from the diagnostic result. */
data class PackEntry(
    val id: String,
    val title: String,
    val icon: String,
    /** missed | context | academic | field | foundation */
    val section: String,
    val wordIds: List<String>,
    /** Mark for a weak domain */
    val weak: Boolean = false,
    /** Diagnostic stage 1 score (e.g. "2/8"), if any */
    val score: String? = null,
) {
    val lessonCount: Int get() = (wordIds.size + VocabPlanner.LESSON_SIZE - 1) / VocabPlanner.LESSON_SIZE

    fun lessonWords(index: Int): List<String> =
        wordIds.drop(index * VocabPlanner.LESSON_SIZE).take(VocabPlanner.LESSON_SIZE)
}

/** Pack order, lesson chunks and word bank order (SPEC 6.3). */
object VocabPlanner {
    const val LESSON_SIZE = 6
    const val MISSED_DOMAIN_MIN = 4
    const val WORD_BANK_LIMIT = 60
    const val SCATTERED_ID = "dg_scattered"

    /**
     * Pack order: (1) missed words from the latest diagnostic, (2) context, (3) academic vocabulary (gap/phrase),
     * (4) field packs, (5) foundation packs.
     */
    fun packList(data: VocabData, result: DiagnosticResult?): List<PackEntry> {
        val out = mutableListOf<PackEntry>()
        val domainOf: (String) -> String? = { data.wordById[it]?.domain }
        val correct = result?.stage1Correct(domainOf) ?: emptyMap()
        val asked = result?.stage1Asked(domainOf) ?: emptyMap()
        val weakDomains = result?.let { weakDomains(data, it) } ?: emptySet()

        if (result != null) {
            val missed = result.missedWordIds.distinct().filter { it in data.wordById }
            val byDomain = missed.groupBy { domainOf(it) ?: "" }
            val scattered = mutableListOf<String>()
            val domainPacks = byDomain.entries
                .sortedWith(compareBy({ correct[it.key] ?: 0 }, { data.domainOrder[it.key] ?: Int.MAX_VALUE }))
                .mapNotNull { (d, ids) ->
                    if (ids.size >= MISSED_DOMAIN_MIN && d.isNotEmpty()) {
                        PackEntry(
                            id = "dg_$d", title = data.domainName[d] ?: d, icon = "🎯", section = "missed",
                            wordIds = ids.sortedBy { data.wordById.getValue(it).difficulty },
                            weak = d in weakDomains, score = "${correct[d] ?: 0}/${asked[d] ?: 0}",
                        )
                    } else {
                        scattered += ids
                        null
                    }
                }
            out += domainPacks
            if (scattered.isNotEmpty()) {
                out += PackEntry(SCATTERED_ID, "Scattered misses", "🎯", "missed",
                    scattered.sortedBy { data.wordById.getValue(it).difficulty })
            }
        }
        fun add(groups: Set<String>, section: String) {
            data.packs.filter { it.group in groups }.forEach { p ->
                out += PackEntry(p.id, p.title, p.icon, section, p.wordIds, weak = p.domain in weakDomains)
            }
        }
        add(setOf("context"), "context")
        add(setOf("gap", "phrase"), "academic")
        add(setOf("field"), "field")
        add(setOf("foundation"), "foundation")
        return out
    }

    /** Weak domains: weak in the HTML result; for the Web version's result, accuracy of 1/3 or less */
    fun weakDomains(data: VocabData, result: DiagnosticResult): Set<String> {
        if (result.domainLevels.isNotEmpty()) return result.domainLevels.filterValues { it == "weak" }.keys
        val domainOf: (String) -> String? = { data.wordById[it]?.domain }
        val c = result.stage1Correct(domainOf)
        return result.stage1Asked(domainOf).filter { (d, n) -> d.isNotEmpty() && n > 0 && (c[d] ?: 0) * 3 <= n }.keys
    }

    /** Word bank order: by review due day; unregistered and stage-5 words last. Up to 60 */
    fun wordBankOrder(wordIds: List<String>, reviews: Map<String, ReviewState>): List<String> =
        wordIds.sortedWith(compareBy { id ->
            val r = reviews["wd:$id"]
            if (r == null || r.stage >= SpacedRepetition.DONE_STAGE) Int.MAX_VALUE else r.dueDay
        }).take(WORD_BANK_LIMIT)

    /** ID for a user-added word (SPEC 5.1): uw_<ascii lowercase>, with _2, _3... on a clash */
    fun userWordId(headword: String, existing: Set<String>): String {
        val base = "uw_" + headword.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "word" }
        if (base !in existing) return base
        var n = 2
        while ("${base}_$n" in existing) n++
        return "${base}_$n"
    }

    /** Wrap the headword in [...] in a manually added example (same as the Web version's addW). null if not found */
    fun bracketExample(example: String, headword: String): String? {
        if (example.isBlank()) return null
        if (Regex("\\[.+?]").containsMatchIn(example)) return example
        val stem = headword.lowercase().filter { it.isLetter() }
        if (stem.isEmpty()) return null
        val m = Regex("\\b${Regex.escape(stem)}\\w*", RegexOption.IGNORE_CASE).find(example) ?: return null
        return example.replaceRange(m.range, "[${m.value}]")
    }
}
