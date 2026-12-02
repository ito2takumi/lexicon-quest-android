package io.github.ito2takumi.lexiconquest.data

import androidx.room.withTransaction
import io.github.ito2takumi.lexiconquest.core.quiz.LessonMode
import io.github.ito2takumi.lexiconquest.core.components.Progression
import io.github.ito2takumi.lexiconquest.core.quiz.ReviewEffect
import io.github.ito2takumi.lexiconquest.core.rewards.StreakState
import io.github.ito2takumi.lexiconquest.core.rewards.Streak
import io.github.ito2takumi.lexiconquest.core.rewards.Xp
import io.github.ito2takumi.lexiconquest.core.srs.ReviewState
import io.github.ito2takumi.lexiconquest.core.srs.SpacedRepetition
import io.github.ito2takumi.lexiconquest.data.db.AppDatabase
import io.github.ito2takumi.lexiconquest.data.db.LevelCheckpointEntity
import io.github.ito2takumi.lexiconquest.data.db.PackLessonProgressEntity
import io.github.ito2takumi.lexiconquest.data.db.ReviewItemEntity
import io.github.ito2takumi.lexiconquest.data.db.UnitProgressEntity
import io.github.ito2takumi.lexiconquest.data.db.UserStatsEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

/** Snapshot of the progress the screens need. */
data class ProgressSnapshot(
    val xp: Int,
    val streak: StreakState,
    val unitCompletions: Map<String, Int>,
    val passedCheckpoints: Set<Int>,
    val reviews: Map<String, ReviewState>,
    val theme: String = "meadow",
    val avatar: String = "whale",
)

/** What a completed lesson gave, for the result screen. */
data class LessonReward(val xpGained: Int, val streak: Int)

/** Local date as epoch days (SPEC 5.5). */
fun interface Today {
    fun day(): Int

    companion object {
        val System = Today { LocalDate.now().toEpochDay().toInt() }
    }
}

class ProgressRepository(private val db: AppDatabase, private val today: Today = Today.System) {
    private val dao = db.progressDao()

    val progress: Flow<ProgressSnapshot> = combine(
        dao.observeStats(),
        dao.observeUnitProgress(),
        dao.observeCheckpoints(),
        dao.observeReviewItems(),
    ) { stats, units, cps, reviews ->
        val s = stats ?: UserStatsEntity()
        ProgressSnapshot(
            xp = s.xp,
            streak = s.toStreak(),
            unitCompletions = units.associate { it.unitId to it.completions },
            passedCheckpoints = cps.filter { it.passed }.map { it.level }.toSet(),
            reviews = reviews.associate { it.key to ReviewState(it.exposedDay, it.stage, it.dueDay) },
            theme = s.theme,
            avatar = s.avatar,
        )
    }

    fun today(): Int = today.day()

    /** Change the theme (SPEC 6.5). Whether it is unlocked is checked by the caller (the screen) */
    suspend fun setTheme(id: String) = db.withTransaction {
        dao.upsertStats((dao.getStats() ?: UserStatsEntity()).copy(theme = id))
    }

    suspend fun setAvatar(id: String) = db.withTransaction {
        dao.upsertStats((dao.getStats() ?: UserStatsEntity()).copy(avatar = id))
    }

    /** Apply the review change caused by answering a question. */
    suspend fun applyReviewEffect(effect: ReviewEffect) {
        val day = today.day()
        db.withTransaction {
            val cur = dao.getReviewItem(effect.key)?.let { ReviewState(it.exposedDay, it.stage, it.dueDay) }
            val next = when (effect) {
                is ReviewEffect.Expose -> SpacedRepetition.expose(cur, day)
                is ReviewEffect.ReviewCorrect -> SpacedRepetition.reviewCorrect(cur, day)
            } ?: return@withTransaction
            dao.upsertReviewItem(ReviewItemEntity(effect.key, next.exposedDay, next.stage, next.dueDay))
        }
    }

    /**
     * Lesson completed: streak, XP, plus unit progress / checkpoint pass / pack lesson completion (SPEC 6.2, 6.3, 6.5).
     * [unitId] for unit lessons, [level] for checkpoints, [packLesson] (pack ID and lesson index) for pack lessons.
     */
    suspend fun completeLesson(
        mode: LessonMode,
        heartsLeft: Int,
        unitId: String? = null,
        level: Int? = null,
        packLesson: Pair<String, Int>? = null,
    ): LessonReward {
        val day = today.day()
        return db.withTransaction {
            val stats = dao.getStats() ?: UserStatsEntity()
            val streak = Streak.onLessonComplete(stats.toStreak(), day)
            val gain = if (mode == LessonMode.CHECKPOINT) Xp.CHECKPOINT else Xp.lesson(heartsLeft)
            dao.upsertStats(stats.withStreak(streak).copy(xp = stats.xp + gain))
            when (mode) {
                LessonMode.LESSON -> {
                    if (unitId != null) {
                        val cur = dao.getUnitProgress(unitId)?.completions ?: 0
                        dao.upsertUnitProgress(UnitProgressEntity(unitId, Progression.nextCompletions(cur)))
                    }
                    if (packLesson != null) {
                        db.vocabDao().upsertPackLesson(PackLessonProgressEntity(packLesson.first, packLesson.second, true))
                    }
                }
                LessonMode.CHECKPOINT -> if (level != null) {
                    dao.upsertCheckpoints(Progression.levelsPassedBy(level).map { LevelCheckpointEntity(it, true) })
                }
                LessonMode.REVIEW -> Unit
            }
            LessonReward(gain, streak.streak)
        }
    }
}

private fun UserStatsEntity.toStreak() = StreakState(
    streak = streak,
    best = bestStreak,
    lastActiveDay = lastActiveDate,
    freezeCount = freezeCount,
    grantedFreezeKeys = grantedFreezeKeys.split(',').filter { it.isNotBlank() }.toSet(),
)

private fun UserStatsEntity.withStreak(s: StreakState) = copy(
    streak = s.streak,
    bestStreak = s.best,
    lastActiveDate = s.lastActiveDay,
    freezeCount = s.freezeCount,
    grantedFreezeKeys = s.grantedFreezeKeys.sorted().joinToString(","),
)
