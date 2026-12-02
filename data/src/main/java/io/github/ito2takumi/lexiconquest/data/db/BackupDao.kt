package io.github.ito2takumi.lexiconquest.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/** SPEC 5.5 LegacyUnmapped: review entries from the Web version that could not be mapped (kept as is) */
@Entity(tableName = "legacy_unmapped")
data class LegacyUnmappedEntity(
    @PrimaryKey val originalKey: String,
    val t: Int,
    val n: Int,
    val due: Int,
)

/** Read and write all tables (backup, restore, carry-over) */
@Dao
interface BackupDao {
    @Query("SELECT * FROM user_stats") suspend fun allStats(): List<UserStatsEntity>
    @Query("SELECT * FROM unit_progress") suspend fun allUnitProgress(): List<UnitProgressEntity>
    @Query("SELECT * FROM level_checkpoint") suspend fun allCheckpoints(): List<LevelCheckpointEntity>
    @Query("SELECT * FROM pack_lesson_progress") suspend fun allPackLessons(): List<PackLessonProgressEntity>
    @Query("SELECT * FROM review_item") suspend fun allReviewItems(): List<ReviewItemEntity>
    @Query("SELECT * FROM word_bank") suspend fun allWordBank(): List<WordBankEntity>
    @Query("SELECT * FROM diagnostic_result") suspend fun allDiagnostics(): List<DiagnosticResultEntity>
    @Query("SELECT * FROM legacy_unmapped") suspend fun allUnmapped(): List<LegacyUnmappedEntity>

    @Query("DELETE FROM user_stats") suspend fun clearStats()
    @Query("DELETE FROM unit_progress") suspend fun clearUnitProgress()
    @Query("DELETE FROM level_checkpoint") suspend fun clearCheckpoints()
    @Query("DELETE FROM pack_lesson_progress") suspend fun clearPackLessons()
    @Query("DELETE FROM review_item") suspend fun clearReviewItems()
    @Query("DELETE FROM word_bank") suspend fun clearWordBank()
    @Query("DELETE FROM diagnostic_result") suspend fun clearDiagnostics()
    @Query("DELETE FROM legacy_unmapped") suspend fun clearUnmapped()

    @Upsert suspend fun upsertStats(items: List<UserStatsEntity>)
    @Upsert suspend fun upsertUnitProgress(items: List<UnitProgressEntity>)
    @Upsert suspend fun upsertCheckpoints(items: List<LevelCheckpointEntity>)
    @Upsert suspend fun upsertPackLessons(items: List<PackLessonProgressEntity>)
    @Upsert suspend fun upsertReviewItems(items: List<ReviewItemEntity>)
    @Upsert suspend fun upsertWordBank(items: List<WordBankEntity>)
    @Upsert suspend fun upsertDiagnostics(items: List<DiagnosticResultEntity>)
    @Upsert suspend fun upsertUnmapped(items: List<LegacyUnmappedEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWordBankIfAbsent(items: List<WordBankEntity>): List<Long>
}
