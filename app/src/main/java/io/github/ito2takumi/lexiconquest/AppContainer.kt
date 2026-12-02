package io.github.ito2takumi.lexiconquest

import android.content.Context
import java.io.File
import io.github.ito2takumi.lexiconquest.data.BackupRepository
import io.github.ito2takumi.lexiconquest.data.ContentRepository
import io.github.ito2takumi.lexiconquest.data.ProgressRepository
import io.github.ito2takumi.lexiconquest.data.VocabRepository
import io.github.ito2takumi.lexiconquest.data.db.AppDatabase
import io.github.ito2takumi.lexiconquest.feature.vocab.VocabDeps

/** Manual DI (SPEC 2). Created once in the Application. */
class AppContainer(context: Context) {
    private val db by lazy { AppDatabase.create(context) }
    val content by lazy { ContentRepository(context) }
    val progress by lazy { ProgressRepository(db) }
    val vocab by lazy { VocabRepository(db) }
    val vocabDeps by lazy { VocabDeps(content, progress, vocab) }
    val photos by lazy { io.github.ito2takumi.lexiconquest.data.PhotoRepository() }
    /** Azure settings for the pronunciation module (SPEC 4.5, 7) */
    val azure = io.github.ito2takumi.lexiconquest.pronunciation.AzureConfig(BuildConfig.AZURE_SPEECH_KEY, BuildConfig.AZURE_SPEECH_REGION)
    val backup by lazy { BackupRepository(db, File(context.filesDir, "backups")) }
    /** The pronunciation module's own database (SPEC 7.1) */
    val pronunciationDb by lazy { io.github.ito2takumi.lexiconquest.pronunciation.db.PronunciationDatabase.create(context) }
}
