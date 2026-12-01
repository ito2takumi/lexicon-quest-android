package io.github.ito2takumi.lexiconquest.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgressDao {
    @Query("SELECT * FROM user_stats WHERE id = 0")
    fun observeStats(): Flow<UserStatsEntity?>

    @Query("SELECT * FROM user_stats WHERE id = 0")
    suspend fun getStats(): UserStatsEntity?

    @Upsert
    suspend fun upsertStats(stats: UserStatsEntity)

    @Query("SELECT * FROM unit_progress")
    fun observeUnitProgress(): Flow<List<UnitProgressEntity>>

    @Query("SELECT * FROM unit_progress WHERE unitId = :unitId")
    suspend fun getUnitProgress(unitId: String): UnitProgressEntity?

    @Upsert
    suspend fun upsertUnitProgress(p: UnitProgressEntity)

    @Query("SELECT * FROM level_checkpoint")
    fun observeCheckpoints(): Flow<List<LevelCheckpointEntity>>

    @Upsert
    suspend fun upsertCheckpoints(items: List<LevelCheckpointEntity>)

    @Query("SELECT * FROM review_item")
    fun observeReviewItems(): Flow<List<ReviewItemEntity>>

    @Query("SELECT * FROM review_item WHERE `key` = :key")
    suspend fun getReviewItem(key: String): ReviewItemEntity?

    @Upsert
    suspend fun upsertReviewItem(item: ReviewItemEntity)
}
