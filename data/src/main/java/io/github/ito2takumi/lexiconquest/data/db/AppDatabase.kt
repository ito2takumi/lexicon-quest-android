package io.github.ito2takumi.lexiconquest.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Version history:
 *  1: UserStats, UnitProgress, LevelCheckpoint, ReviewItem (milestone 2)
 *  2: + WordBank, PackLessonProgress, DiagnosticResult (milestone 3, added by auto-migration)
 */
@Database(
    entities = [
        UserStatsEntity::class,
        UnitProgressEntity::class,
        LevelCheckpointEntity::class,
        ReviewItemEntity::class,
        WordBankEntity::class,
        PackLessonProgressEntity::class,
        DiagnosticResultEntity::class,
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun progressDao(): ProgressDao
    abstract fun vocabDao(): VocabDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "lexicon-quest.db").build()
    }
}
