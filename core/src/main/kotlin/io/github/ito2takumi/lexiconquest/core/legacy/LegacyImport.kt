package io.github.ito2takumi.lexiconquest.core.legacy

import io.github.ito2takumi.lexiconquest.core.components.ComponentsData
import io.github.ito2takumi.lexiconquest.core.rewards.RewardCatalog
import io.github.ito2takumi.lexiconquest.core.srs.ReviewState
import io.github.ito2takumi.lexiconquest.core.vocab.DiagnosticAnswer
import io.github.ito2takumi.lexiconquest.core.vocab.DiagnosticResult
import io.github.ito2takumi.lexiconquest.core.vocab.VocabData
import io.github.ito2takumi.lexiconquest.core.vocab.VocabPlanner
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale

/** User stats taken from the Web version (SPEC 8.3). */
data class LegacyStats(
    val xp: Int,
    val streak: Int,
    val best: Int,
    val lastActiveDay: Int?,
    val freezeCount: Int,
    val grantedFreezeKeys: Set<String>,
    val theme: String,
    val avatar: String,
)

data class UnmappedReview(val originalKey: String, val t: Int, val n: Int, val due: Int)

data class BankEntry(val wordId: String, val headword: String, val definition: String, val example: String?)

/** Web version backup converted to the new app's state (to be saved by the data layer) */
data class LegacyImportPlan(
    val stats: LegacyStats,
    /** New key (el:... / wd:...) -> review state (merged) */
    val reviews: Map<String, ReviewState>,
    val unmapped: List<UnmappedReview>,
    val wordBank: List<BankEntry>,
    /** Unit ID -> points */
    val unitCompletions: Map<String, Int>,
    val passedLevels: Set<Int>,
    /** (pack ID, lesson index) */
    val packLessons: Set<Pair<String, Int>>,
    val diagnostic: DiagnosticResult?,
)

/** Reads and converts the Web version's backup code (LQ1.). SPEC 8.1-8.3 */
object LegacyImport {
    const val PREFIX = "LQ1."
    const val LEGACY_SESSION = "legacy"
    private val json = Json { ignoreUnknownKeys = true }
    private val LAST_FORMAT = DateTimeFormatter.ofPattern("EEE MMM dd yyyy", Locale.ENGLISH)
    private val AVATAR_BY_EMOJI = mapOf(
        "🐋" to "whale", "🐬" to "dolphin", "🦉" to "owl", "🦊" to "fox", "🐉" to "dragon", "🦅" to "eagle", "🦋" to "butterfly",
    )

    /** Check the code and return S (lq) and D (lqd2). Same checks as the Web version's bakGo. Throws IllegalArgumentException if invalid */
    fun decode(text: String): Pair<JsonObject, JsonObject?> {
        val t = text.trim().filterNot { it.isWhitespace() }
        require(t.startsWith(PREFIX)) { "The code must start with $PREFIX" }
        val obj = try {
            json.parseToJsonElement(Base64.getDecoder().decode(t.removePrefix(PREFIX)).toString(Charsets.UTF_8)).jsonObject
        } catch (e: Exception) {
            throw IllegalArgumentException("The code is damaged. Copy the whole text, starting with $PREFIX", e)
        }
        val s = obj["s"] as? JsonObject ?: throw IllegalArgumentException("The code has no progress data")
        require((s["xp"] as? JsonPrimitive)?.doubleOrNull != null) { "The code has no XP value" }
        return s to (obj["d"] as? JsonObject)
    }

    /** "Tue Dec 01 2026" -> epoch days. null if empty or unreadable */
    fun parseLastDay(last: String?): Int? {
        if (last.isNullOrBlank()) return null
        return try {
            LocalDate.parse(last.trim(), LAST_FORMAT).toEpochDay().toInt()
        } catch (e: Exception) {
            null
        }
    }

    fun convert(text: String, components: ComponentsData, vocab: VocabData): LegacyImportPlan {
        val (s, d) = decode(text)
        fun int(key: String) = (s[key] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0
        fun obj(key: String) = s[key] as? JsonObject ?: JsonObject(emptyMap())

        // ---- UserStats ----
        val theme = (s["theme"] as? JsonPrimitive)?.contentOrNull?.takeIf { it in RewardCatalog.THEMES } ?: "meadow"
        val avatar = AVATAR_BY_EMOJI[(s["av"] as? JsonPrimitive)?.contentOrNull] ?: "whale"
        val stats = LegacyStats(
            xp = int("xp"), streak = int("streak"), best = int("best"),
            lastActiveDay = parseLastDay((s["last"] as? JsonPrimitive)?.contentOrNull),
            freezeCount = int("fr").coerceIn(0, 2),
            grantedFreezeKeys = (s["fg"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }?.toSet() ?: emptySet(),
            theme = theme, avatar = avatar,
        )

        // ---- Word lookup (headword or Web spelling -> wordId) ----
        val byHeadword = HashMap<String, String>()
        for (w in vocab.words) {
            byHeadword.putIfAbsent(w.headword.lowercase(), w.id)
            w.legacyHeadwords.forEach { byHeadword.putIfAbsent(it.lowercase(), w.id) }
        }
        // Words added by hand (in wb but not in the data) get uw_ IDs. Assigned in sorted order so the result is reproducible
        val wb = obj("wb")
        val userIds = HashMap<String, String>()
        val taken = HashSet<String>()
        for (w in wb.keys.sorted()) {
            if (byHeadword[w.lowercase()] == null) {
                val id = VocabPlanner.userWordId(w, taken)
                taken += id
                userIds[w] = id
            }
        }
        fun wordIdOf(w: String): String? = byHeadword[w.lowercase()] ?: userIds[w]

        // ---- Review state ----
        val elementOfLegacyKey = HashMap<String, String>()
        components.elements.forEach { el -> el.legacyKeys.forEach { elementOfLegacyKey[it] = el.id } }
        val reviews = HashMap<String, ReviewState>()
        val unmapped = mutableListOf<UnmappedReview>()
        for ((key, v) in obj("sr")) {
            val o = v as? JsonObject ?: continue
            val t = o["t"]?.jsonPrimitive?.intOrNull ?: continue
            val n = o["n"]?.jsonPrimitive?.intOrNull ?: continue
            val due = o["due"]?.jsonPrimitive?.intOrNull ?: continue
            val newKey = when {
                key.startsWith("e:") -> elementOfLegacyKey[key]?.let { "el:$it" }
                key.startsWith("v:") -> wordIdOf(key.removePrefix("v:"))?.let { "wd:$it" }
                else -> null
            }
            if (newKey == null) {
                unmapped += UnmappedReview(key, t, n, due)
                continue
            }
            val state = ReviewState(t, n.coerceIn(0, 5), due)
            reviews.merge(newKey, state, ::preferred)
        }

        // ---- Word bank ----
        val bank = wb.mapNotNull { (w, v) ->
            val o = v as? JsonObject ?: return@mapNotNull null
            val id = wordIdOf(w) ?: return@mapNotNull null
            val def = o["d"]?.jsonPrimitive?.contentOrNull ?: vocab.wordById[id]?.definition ?: return@mapNotNull null
            val headword = vocab.wordById[id]?.headword ?: w
            BankEntry(id, headword, def, (o["e"] as? JsonPrimitive)?.contentOrNull)
        }

        // ---- Unit points, checkpoints, pack lessons ----
        val unitByLegacy = components.units.filter { it.legacyIndex != null }.associateBy { it.legacyIndex!! }
        val units = obj("done").mapNotNull { (k, v) ->
            val u = k.toIntOrNull()?.let { unitByLegacy[it] } ?: return@mapNotNull null
            u.id to (v.jsonPrimitive.intOrNull ?: 0).coerceIn(0, 5)
        }.toMap()
        val levels = obj("cp").keys.mapNotNull { it.toIntOrNull()?.plus(1) }.filter { lv -> components.levels.any { it.level == lv } }.toSet()
        val packs = obj("pk").keys.mapNotNull { key ->
            val i = key.lastIndexOf('-')
            if (i <= 0) return@mapNotNull null
            val legacyId = key.substring(0, i)
            val lesson = key.substring(i + 1).toIntOrNull() ?: return@mapNotNull null
            val pack = vocab.packs.firstOrNull { legacyId in it.legacyIds } ?: return@mapNotNull null  // m* / mx are not carried over
            val lessonCount = (pack.wordIds.size + VocabPlanner.LESSON_SIZE - 1) / VocabPlanner.LESSON_SIZE
            if (lesson in 0 until lessonCount) pack.id to lesson else null
        }.toSet()

        // ---- Diagnostic (lqd2) ----
        val byLegacyIndex = vocab.words.filter { it.legacyDiagnosticIndex != null }.associateBy { it.legacyDiagnosticIndex!! }
        val answers = (d?.get("a") as? JsonArray)?.mapIndexedNotNull { i, el ->
            val w = byLegacyIndex[i] ?: return@mapIndexedNotNull null
            val a = el.jsonPrimitive.contentOrNull ?: return@mapIndexedNotNull null
            DiagnosticAnswer(w.id, 1, a)
        } ?: emptyList()
        val diagnostic = if (answers.isEmpty()) null else DiagnosticResult(
            sessionId = LEGACY_SESSION, source = "legacy", takenAt = null,
            finished = answers.size >= byLegacyIndex.size, domainLevels = emptyMap(), answers = answers,
        )

        return LegacyImportPlan(stats, reviews, unmapped.sortedBy { it.originalKey }, bank, units, levels, packs, diagnostic)
    }

    /** When two states go to the same key: higher stage wins; on a tie, the earlier dueDay (SPEC 8.3) */
    fun preferred(a: ReviewState, b: ReviewState): ReviewState = when {
        a.stage != b.stage -> if (a.stage > b.stage) a else b
        else -> if (a.dueDay <= b.dueDay) a else b
    }
}
