package io.github.ito2takumi.lexiconquest.data

import androidx.room.withTransaction
import io.github.ito2takumi.lexiconquest.core.legacy.LegacyImport
import io.github.ito2takumi.lexiconquest.core.legacy.LegacyImportPlan
import io.github.ito2takumi.lexiconquest.core.srs.ReviewState
import io.github.ito2takumi.lexiconquest.data.db.AppDatabase
import io.github.ito2takumi.lexiconquest.data.db.DiagnosticResultEntity
import io.github.ito2takumi.lexiconquest.data.db.LegacyUnmappedEntity
import io.github.ito2takumi.lexiconquest.data.db.LevelCheckpointEntity
import io.github.ito2takumi.lexiconquest.data.db.PackLessonProgressEntity
import io.github.ito2takumi.lexiconquest.data.db.ReviewItemEntity
import io.github.ito2takumi.lexiconquest.data.db.UnitProgressEntity
import io.github.ito2takumi.lexiconquest.data.db.UserStatsEntity
import io.github.ito2takumi.lexiconquest.data.db.WordBankEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Result of carrying over the Web version's data (for the import screen, SPEC 8.3) */
data class LegacyImportSummary(
    val reviews: Int,
    val wordBankAdded: Int,
    val units: Int,
    val checkpoints: Int,
    val packLessons: Int,
    val diagnosticAnswers: Int,
    val unmapped: List<String>,
    /** Days since the last active day (null if never active) */
    val daysSinceLastActive: Int?,
    /** Whether the streak is still alive after import */
    val streakAlive: Boolean,
)

/** Backup, restore and carry-over from the Web version (SPEC 8.3, 8.4). */
class BackupRepository(
    private val db: AppDatabase,
    private val backupDir: File,
    private val today: Today = Today.System,
) {
    private val dao = db.backupDao()
    private val json = Json { prettyPrint = true }

    // ---------- Export (8.4) ----------

    suspend fun exportJson(): String = db.withTransaction {
        val obj = buildJsonObject {
            put("format", FORMAT)
            put("version", VERSION)
            put("exportedAt", Instant.now().toString())
            put("userStats", dao.allStats().firstOrNull()?.let(::statsJson) ?: JsonNull)
            put("unitProgress", JsonArray(dao.allUnitProgress().map { buildJsonObject { put("unitId", it.unitId); put("completions", it.completions) } }))
            put("levelCheckpoints", JsonArray(dao.allCheckpoints().map { buildJsonObject { put("level", it.level); put("passed", it.passed) } }))
            put("packLessons", JsonArray(dao.allPackLessons().map {
                buildJsonObject { put("packId", it.packId); put("lessonIndex", it.lessonIndex); put("done", it.done) }
            }))
            put("reviewItems", JsonArray(dao.allReviewItems().map {
                buildJsonObject { put("key", it.key); put("exposedDay", it.exposedDay); put("stage", it.stage); put("dueDay", it.dueDay) }
            }))
            put("wordBank", JsonArray(dao.allWordBank().map {
                buildJsonObject {
                    put("wordId", it.wordId); put("headword", it.headword); put("definition", it.definition)
                    put("example", it.example); put("addedDay", it.addedDay)
                }
            }))
            put("diagnosticResults", JsonArray(dao.allDiagnostics().map {
                buildJsonObject {
                    put("sessionId", it.sessionId); put("source", it.source); put("takenAt", it.takenAt)
                    put("finished", it.finished); put("domainLevels", Json.parseToJsonElement(it.domainLevelsJson))
                    put("answers", Json.parseToJsonElement(it.answersJson)); put("importedAt", it.importedAt)
                }
            }))
            put("legacyUnmapped", JsonArray(dao.allUnmapped().map {
                buildJsonObject { put("originalKey", it.originalKey); put("t", it.t); put("n", it.n); put("due", it.due) }
            }))
        }
        json.encodeToString(JsonElement.serializer(), obj)
    }

    // ---------- Restore (8.4) ----------

    /** Restore from a new-app backup. Replaces all state. Throws IllegalArgumentException if the format is wrong or too new */
    suspend fun restore(text: String) {
        val o = try {
            Json.parseToJsonElement(text.trim()).jsonObject
        } catch (e: Exception) {
            throw IllegalArgumentException("This is not a Lexicon Quest backup (not valid JSON)", e)
        }
        require(o["format"]?.jsonPrimitive?.contentOrNull == FORMAT) { "This is not a Lexicon Quest backup" }
        val v = o["version"]?.jsonPrimitive?.intOrNull ?: throw IllegalArgumentException("The backup has no version")
        require(v <= VERSION) { "This backup was made by a newer version of the app (version $v)" }
        // Decode everything first (do not touch the DB if this fails)
        val stats = (o["userStats"] as? JsonObject)?.let(::statsFrom)
        val units = o.arr("unitProgress").map { UnitProgressEntity(it.str("unitId")!!, it.int("completions")) }
        val cps = o.arr("levelCheckpoints").map { LevelCheckpointEntity(it.int("level"), it["passed"]!!.jsonPrimitive.boolean) }
        val packs = o.arr("packLessons").map { PackLessonProgressEntity(it.str("packId")!!, it.int("lessonIndex"), it["done"]!!.jsonPrimitive.boolean) }
        val reviews = o.arr("reviewItems").map { ReviewItemEntity(it.str("key")!!, it.int("exposedDay"), it.int("stage"), it.int("dueDay")) }
        val bank = o.arr("wordBank").map {
            WordBankEntity(it.str("wordId")!!, it.str("headword")!!, it.str("definition")!!, it.str("example"), it.int("addedDay"))
        }
        val diags = o.arr("diagnosticResults").map {
            val answers = it["answers"]!!.jsonArray
            DiagnosticResultEntity(
                it.str("sessionId")!!, it.str("source")!!, it.str("takenAt"), it["finished"]!!.jsonPrimitive.boolean,
                (it["domainLevels"] as? JsonObject ?: JsonObject(emptyMap())).toString(), answers.toString(), answers.size,
                it["importedAt"]?.jsonPrimitive?.long ?: 0L,
            )
        }
        val unmapped = o.arr("legacyUnmapped").map { LegacyUnmappedEntity(it.str("originalKey")!!, it.int("t"), it.int("n"), it.int("due")) }

        autoBackup()
        db.withTransaction {
            dao.clearStats(); dao.clearUnitProgress(); dao.clearCheckpoints(); dao.clearPackLessons()
            dao.clearReviewItems(); dao.clearWordBank(); dao.clearDiagnostics(); dao.clearUnmapped()
            stats?.let { dao.upsertStats(listOf(it)) }
            dao.upsertUnitProgress(units); dao.upsertCheckpoints(cps); dao.upsertPackLessons(packs)
            dao.upsertReviewItems(reviews); dao.upsertWordBank(bank); dao.upsertDiagnostics(diags); dao.upsertUnmapped(unmapped)
        }
    }

    // ---------- Carry over from the Web version (8.3) ----------

    /** Save a converted Web version backup with the merge rules. Idempotent (no double counting however many times it runs) */
    suspend fun applyLegacy(plan: LegacyImportPlan, now: Long = System.currentTimeMillis()): LegacyImportSummary {
        autoBackup()
        val day = today.day()
        var bankAdded = 0
        db.withTransaction {
            val s = plan.stats
            val cur = dao.allStats().firstOrNull() ?: UserStatsEntity()
            // UserStats is replaced with the Web version's values (not added)
            dao.upsertStats(listOf(cur.copy(
                xp = s.xp, streak = s.streak, bestStreak = s.best, lastActiveDate = s.lastActiveDay,
                freezeCount = s.freezeCount, grantedFreezeKeys = s.grantedFreezeKeys.sorted().joinToString(","),
                theme = s.theme, avatar = s.avatar,
            )))
            // Review state: keep the better state per key
            val existing = dao.allReviewItems().associateBy { it.key }
            dao.upsertReviewItems(plan.reviews.map { (key, r) ->
                val merged = existing[key]?.let { LegacyImport.preferred(ReviewState(it.exposedDay, it.stage, it.dueDay), r) } ?: r
                ReviewItemEntity(key, merged.exposedDay, merged.stage, merged.dueDay)
            })
            // Unit points: the larger value
            val units = dao.allUnitProgress().associate { it.unitId to it.completions }
            dao.upsertUnitProgress(plan.unitCompletions.map { (id, n) -> UnitProgressEntity(id, maxOf(n, units[id] ?: 0)) })
            dao.upsertCheckpoints(plan.passedLevels.map { LevelCheckpointEntity(it, true) })
            dao.upsertPackLessons(plan.packLessons.map { (id, k) -> PackLessonProgressEntity(id, k, true) })
            bankAdded = dao.insertWordBankIfAbsent(plan.wordBank.map { WordBankEntity(it.wordId, it.headword, it.definition, it.example, day) })
                .count { it != -1L }
            dao.upsertUnmapped(plan.unmapped.map { LegacyUnmappedEntity(it.originalKey, it.t, it.n, it.due) })
            plan.diagnostic?.let { d ->
                dao.upsertDiagnostics(listOf(DiagnosticResultEntity(
                    d.sessionId, d.source, null, d.finished, "{}",
                    buildJsonArray { d.answers.forEach { a -> add(buildJsonArray { add(JsonPrimitive(a.wordId)); add(JsonPrimitive(a.stage)); add(JsonPrimitive(a.answer)) }) } }.toString(),
                    d.answers.size, now,
                )))
            }
        }
        val gap = plan.stats.lastActiveDay?.let { day - it }
        return LegacyImportSummary(
            reviews = plan.reviews.size, wordBankAdded = bankAdded, units = plan.unitCompletions.size,
            checkpoints = plan.passedLevels.size, packLessons = plan.packLessons.size,
            diagnosticAnswers = plan.diagnostic?.answers?.size ?: 0,
            unmapped = plan.unmapped.map { it.originalKey },
            daysSinceLastActive = gap,
            streakAlive = gap != null && (gap <= 1 || (gap == 2 && plan.stats.freezeCount > 0)),
        )
    }

    // ---------- Automatic backup ----------

    /** Save the current state to files/backups/auto-<timestamp>.json, keeping the newest 5 */
    suspend fun autoBackup(): File {
        val text = exportJson()
        return withContext(Dispatchers.IO) {
            backupDir.mkdirs()
            val name = "auto-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")) + ".json"
            val f = File(backupDir, name)
            f.writeText(text)
            backupDir.listFiles { x -> x.name.startsWith("auto-") }?.sortedByDescending { it.name }?.drop(KEEP_AUTO)?.forEach { it.delete() }
            f
        }
    }

    private fun statsJson(s: UserStatsEntity) = buildJsonObject {
        put("xp", s.xp); put("streak", s.streak); put("bestStreak", s.bestStreak); put("lastActiveDate", s.lastActiveDate)
        put("freezeCount", s.freezeCount); put("grantedFreezeKeys", s.grantedFreezeKeys); put("theme", s.theme); put("avatar", s.avatar)
    }

    private fun statsFrom(o: JsonObject) = UserStatsEntity(
        xp = o.int("xp"), streak = o.int("streak"), bestStreak = o.int("bestStreak"),
        lastActiveDate = o["lastActiveDate"]?.jsonPrimitive?.intOrNull, freezeCount = o.int("freezeCount"),
        grantedFreezeKeys = o.str("grantedFreezeKeys") ?: "", theme = o.str("theme") ?: "meadow", avatar = o.str("avatar") ?: "whale",
    )

    private fun JsonObject.arr(key: String): List<JsonObject> = (this[key] as? JsonArray)?.map { it.jsonObject } ?: emptyList()
    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(key: String): Int = this[key]!!.jsonPrimitive.int

    companion object {
        const val FORMAT = "lexicon-quest-android"
        const val VERSION = 1
        const val KEEP_AUTO = 5
    }
}
