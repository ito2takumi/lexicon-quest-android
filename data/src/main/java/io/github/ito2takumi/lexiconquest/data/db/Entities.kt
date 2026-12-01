package io.github.ito2takumi.lexiconquest.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** SPEC 5.5 UserStats. A single row (id = 0). */
@Entity(tableName = "user_stats")
data class UserStatsEntity(
    @PrimaryKey val id: Int = 0,
    val xp: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    /** Local-date epoch day. null = no activity yet */
    val lastActiveDate: Int? = null,
    val freezeCount: Int = 0,
    /** Comma-separated, e.g. "st7,st30" */
    val grantedFreezeKeys: String = "",
    val theme: String = "meadow",
    val avatar: String = "whale",
)

@Entity(tableName = "unit_progress")
data class UnitProgressEntity(
    @PrimaryKey val unitId: String,
    val completions: Int,
)

@Entity(tableName = "level_checkpoint")
data class LevelCheckpointEntity(
    @PrimaryKey val level: Int,
    val passed: Boolean,
)

/** key = "el:<elementId>" or "wd:<wordId>" */
@Entity(tableName = "review_item")
data class ReviewItemEntity(
    @PrimaryKey val key: String,
    val exposedDay: Int,
    val stage: Int,
    val dueDay: Int,
)
