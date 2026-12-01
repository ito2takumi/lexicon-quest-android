package io.github.ito2takumi.lexiconquest

import android.content.Context
import io.github.ito2takumi.lexiconquest.data.ContentRepository
import io.github.ito2takumi.lexiconquest.data.ProgressRepository
import io.github.ito2takumi.lexiconquest.data.db.AppDatabase

/** Manual DI (SPEC 2). Created once in the Application. */
class AppContainer(context: Context) {
    private val db by lazy { AppDatabase.create(context) }
    val content by lazy { ContentRepository(context) }
    val progress by lazy { ProgressRepository(db) }
}
