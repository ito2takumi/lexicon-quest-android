package io.github.ito2takumi.lexiconquest.data

import androidx.room.withTransaction
import io.github.ito2takumi.lexiconquest.core.srs.ReviewState
import io.github.ito2takumi.lexiconquest.core.srs.SpacedRepetition
import io.github.ito2takumi.lexiconquest.core.vocab.DiagnosticAnswer
import io.github.ito2takumi.lexiconquest.core.vocab.DiagnosticResult
import io.github.ito2takumi.lexiconquest.core.vocab.VocabPlanner
import io.github.ito2takumi.lexiconquest.core.vocab.VocabWord
import io.github.ito2takumi.lexiconquest.data.db.AppDatabase
import io.github.ito2takumi.lexiconquest.data.db.DiagnosticResultEntity
import io.github.ito2takumi.lexiconquest.data.db.ReviewItemEntity
import io.github.ito2takumi.lexiconquest.data.db.WordBankEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Outcome of importing a diagnostic result. */
data class DiagnosticImport(
    /** NEW = newly saved, REPLACED = replaced a result of the same session, KEPT = the saved one had as many answers or more, so unchanged */
    val status: Status,
    val addedToWordBank: Int,
    val unknownWords: Int,
) {
    enum class Status { NEW, REPLACED, KEPT }
}

/** Vocabulary Lab storage (SPEC 5.5, 6.3): word bank, diagnostic results, pack lesson completion. */
class VocabRepository(
    private val db: AppDatabase,
    private val today: Today = Today.System,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dao = db.vocabDao()
    private val progressDao = db.progressDao()

    val wordBank: Flow<List<WordBankEntity>> = dao.observeWordBank()

    /** Completed pack lessons as "packId#lessonIndex" */
    val donePackLessons: Flow<Set<String>> =
        dao.observeDonePackLessons().map { list -> list.map { "${it.packId}#${it.lessonIndex}" }.toSet() }

    val latestDiagnostic: Flow<DiagnosticResult?> = dao.observeLatestDiagnostic().map { it?.toModel() }

    /**
     * Import a diagnostic result. Results with the same sessionId are replaced only when there are more answers.
     * Missed and "don't know" words go into the word bank (words already there are left alone).
     */
    suspend fun importDiagnostic(result: DiagnosticResult, wordOf: (String) -> VocabWord?): DiagnosticImport =
        db.withTransaction {
            val existing = dao.getDiagnostic(result.sessionId)
            val status = when {
                existing == null -> DiagnosticImport.Status.NEW
                existing.answerCount >= result.answers.size -> DiagnosticImport.Status.KEPT
                else -> DiagnosticImport.Status.REPLACED
            }
            if (status != DiagnosticImport.Status.KEPT) dao.upsertDiagnostic(result.toEntity(clock()))
            val missed = result.missedWordIds.distinct()
            val known = missed.mapNotNull(wordOf)
            val added = dao.insertWordBankIfAbsent(known.map { it.toBankEntry(today.day()) }).count { it != -1L }
            DiagnosticImport(status, added, missed.size - known.size)
        }

    /** Words met for the first time in a quiz also go into the word bank (SPEC 6.3; same as the Web version's expose) */
    suspend fun addToWordBank(word: VocabWord) {
        dao.insertWordBankIfAbsent(listOf(word.toBankEntry(today.day())))
    }

    /**
     * Add a word by hand (SPEC 6.3). Returns the new ID. The example's headword is wrapped in [...]
     * (if it cannot be found, the example is not saved). Also registers it for review (same as the Web version's addW).
     */
    suspend fun addUserWord(headword: String, definition: String, example: String?): String = db.withTransaction {
        val hw = headword.trim().lowercase()
        val id = VocabPlanner.userWordId(hw, dao.wordBankIds().toSet())
        val ex = example?.let { VocabPlanner.bracketExample(it.trim(), hw) }
        dao.insertWordBankIfAbsent(listOf(WordBankEntity(id, hw, definition.trim(), ex, today.day())))
        val key = "wd:$id"
        val cur = progressDao.getReviewItem(key)?.let { ReviewState(it.exposedDay, it.stage, it.dueDay) }
        SpacedRepetition.expose(cur, today.day())?.let {
            progressDao.upsertReviewItem(ReviewItemEntity(key, it.exposedDay, it.stage, it.dueDay))
        }
        id
    }

    private fun VocabWord.toBankEntry(day: Int) = WordBankEntity(id, headword, definition, example, day)
}

private val json = Json

private fun DiagnosticResult.toEntity(now: Long) = DiagnosticResultEntity(
    sessionId = sessionId,
    source = source,
    takenAt = takenAt,
    finished = finished,
    domainLevelsJson = buildJsonObject { domainLevels.forEach { (k, v) -> put(k, JsonPrimitive(v)) } }.toString(),
    answersJson = buildJsonArray {
        answers.forEach { a ->
            add(buildJsonArray { add(JsonPrimitive(a.wordId)); add(JsonPrimitive(a.stage)); add(JsonPrimitive(a.answer)) })
        }
    }.toString(),
    answerCount = answers.size,
    importedAt = now,
)

internal fun DiagnosticResultEntity.toModel() = DiagnosticResult(
    sessionId = sessionId,
    source = source,
    takenAt = takenAt,
    finished = finished,
    domainLevels = json.parseToJsonElement(domainLevelsJson).jsonObject.mapValues { it.value.jsonPrimitive.content },
    answers = json.parseToJsonElement(answersJson).jsonArray.map {
        val a = it.jsonArray
        DiagnosticAnswer(a[0].jsonPrimitive.content, a[1].jsonPrimitive.int, a[2].jsonPrimitive.content)
    },
)

/** Words added by hand (uw_...) as VocabWord (used for questions and display) */
fun WordBankEntity.asUserWord(): VocabWord = VocabWord(id = wordId, headword = headword, pos = "noun",
    definition = definition, example = example)
