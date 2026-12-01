package io.github.ito2takumi.lexiconquest.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** SPEC 5.5 WordBank. wordId is wd_... or uw_... (user-added word) */
@Entity(tableName = "word_bank")
data class WordBankEntity(
    @androidx.room.PrimaryKey val wordId: String,
    val headword: String,
    val definition: String,
    val example: String?,
    /** Day added (epoch days) */
    val addedDay: Int,
)

/** SPEC 5.5 PackLessonProgress */
@Entity(tableName = "pack_lesson_progress", primaryKeys = ["packId", "lessonIndex"])
data class PackLessonProgressEntity(
    val packId: String,
    val lessonIndex: Int,
    val done: Boolean,
)

/** SPEC 5.5 DiagnosticResult. Answers and domain levels are stored as JSON strings */
@Entity(tableName = "diagnostic_result")
data class DiagnosticResultEntity(
    @androidx.room.PrimaryKey val sessionId: String,
    /** html | legacy */
    val source: String,
    val takenAt: String?,
    val finished: Boolean,
    /** {"anthropology":"weak", ...} */
    val domainLevelsJson: String,
    /** [["wd_x",1,"c"], ...] */
    val answersJson: String,
    val answerCount: Int,
    /** Import time (ms). Used to pick the latest result */
    val importedAt: Long,
)

@Dao
interface VocabDao {
    @Query("SELECT * FROM word_bank")
    fun observeWordBank(): Flow<List<WordBankEntity>>

    @Query("SELECT wordId FROM word_bank")
    suspend fun wordBankIds(): List<String>

    /** Do not overwrite words already present */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWordBankIfAbsent(entries: List<WordBankEntity>): List<Long>

    @Query("SELECT * FROM pack_lesson_progress WHERE done = 1")
    fun observeDonePackLessons(): Flow<List<PackLessonProgressEntity>>

    @Upsert
    suspend fun upsertPackLesson(p: PackLessonProgressEntity)

    @Query("SELECT * FROM diagnostic_result WHERE sessionId = :sessionId")
    suspend fun getDiagnostic(sessionId: String): DiagnosticResultEntity?

    @Upsert
    suspend fun upsertDiagnostic(r: DiagnosticResultEntity)

    /** Latest result: HTML results first (newest import), then the Web version's carried-over result */
    @Query("SELECT * FROM diagnostic_result ORDER BY (source = 'html') DESC, importedAt DESC LIMIT 1")
    fun observeLatestDiagnostic(): Flow<DiagnosticResultEntity?>
}
