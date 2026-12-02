package io.github.ito2takumi.lexiconquest.pronunciation.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** One recording sent to Azure (SPEC 7.2.1). scored = false when nothing could be scored */
@Entity(tableName = "attempt", indices = [Index("at")])
data class AttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val referenceText: String,
    val kind: String,
    val recordedSec: Double,
    val scored: Boolean,
    val pronScore: Double?,
    val accuracy: Double?,
)

/** One phoneme of one scored attempt. arpabet is "" when the Azure symbol is not in the table (SPEC 7.3) */
@Entity(
    tableName = "phoneme_result",
    foreignKeys = [ForeignKey(AttemptEntity::class, ["id"], ["attemptId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("attemptId"), Index("arpabet", "at")],
)
data class PhonemeResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val attemptId: Long,
    val word: String,
    val index: Int,
    val azure: String,
    val arpabet: String,
    val accuracy: Double,
    val heard: String,
    val at: Long,
)

data class TextCount(val referenceText: String, val n: Int)

/** A word the learner got wrong in phoneme practice, and its mastery progress (SPEC 7.2.1, 7.5) */
@Entity(tableName = "practice_item")
data class PracticeItemEntity(
    @PrimaryKey val word: String,
    val arpabet: String,
    val passes: Int,
    /** learning / check7 / check30 / done */
    val state: String,
    val dueAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "pron_setting")
data class PronSettingEntity(@PrimaryKey val key: String, val value: String)

@Dao
interface PronunciationDao {
    @Insert
    suspend fun insertAttempt(a: AttemptEntity): Long

    @Insert
    suspend fun insertPhonemes(rows: List<PhonemeResultEntity>)

    @Transaction
    suspend fun insertAttemptWithPhonemes(a: AttemptEntity, rows: (Long) -> List<PhonemeResultEntity>) {
        val id = insertAttempt(a)
        insertPhonemes(rows(id))
    }

    @Query("SELECT COALESCE(SUM(recordedSec), 0) FROM attempt WHERE at >= :fromMillis")
    fun recordedSecSince(fromMillis: Long): Flow<Double>

    @Query("SELECT referenceText, COUNT(*) AS n FROM attempt WHERE kind = :kind AND scored = 1 GROUP BY referenceText")
    suspend fun scoredCounts(kind: String): List<TextCount>

    /** Latest phoneme scores of one phoneme, newest first (SPEC 7.4-2) */
    @Query("SELECT * FROM phoneme_result WHERE arpabet = :arpabet ORDER BY at DESC, id DESC LIMIT :limit")
    suspend fun latestPhonemes(arpabet: String, limit: Int): List<PhonemeResultEntity>

    @Query("SELECT * FROM practice_item")
    suspend fun practiceItems(): List<PracticeItemEntity>

    @Query("SELECT * FROM practice_item WHERE word = :word")
    suspend fun practiceItem(word: String): PracticeItemEntity?

    @Upsert
    suspend fun putPracticeItem(item: PracticeItemEntity)

    @Query("SELECT DISTINCT referenceText FROM attempt WHERE kind = :kind")
    suspend fun referenceTexts(kind: String): List<String>

    @Query("SELECT value FROM pron_setting WHERE `key` = :key")
    fun setting(key: String): Flow<String?>

    @Upsert
    suspend fun putSetting(s: PronSettingEntity)
}

/**
 * The pronunciation module's own database (SPEC 7.1). Shares nothing with the app's database.
 * Version history:
 *  1: Attempt, PhonemeResult, PronSetting
 *  2: + PracticeItem (phoneme practice, added by auto-migration)
 */
@Database(
    entities = [AttemptEntity::class, PhonemeResultEntity::class, PronSettingEntity::class, PracticeItemEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class PronunciationDatabase : RoomDatabase() {
    abstract fun dao(): PronunciationDao

    companion object {
        fun create(context: Context): PronunciationDatabase =
            Room.databaseBuilder(context.applicationContext, PronunciationDatabase::class.java, "pronunciation.db").build()
    }
}
