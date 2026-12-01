package io.github.ito2takumi.lexiconquest.data

import android.content.Context
import io.github.ito2takumi.lexiconquest.core.components.ComponentsData
import io.github.ito2takumi.lexiconquest.core.vocab.VocabData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Loads the JSON in assets asynchronously and keeps it in memory (SPEC 5, 9). */
class ContentRepository(context: Context) {
    private val assets = context.applicationContext.assets
    private val mutex = Mutex()
    private var components: ComponentsData? = null
    private var vocab: VocabData? = null

    suspend fun components(): ComponentsData = mutex.withLock {
        components ?: withContext(Dispatchers.IO) {
            assets.open("components.json").bufferedReader().use { ComponentsData.parse(it.readText()) }
        }.also { components = it }
    }

    suspend fun vocab(): VocabData = mutex.withLock {
        vocab ?: withContext(Dispatchers.IO) {
            VocabData.parse(read("vocab_words.json"), read("vocab_packs.json"), read("context_items.json"))
        }.also { vocab = it }
    }

    /** Text in assets (license text etc.) */
    suspend fun assetText(name: String): String = withContext(Dispatchers.IO) { read(name) }

    private fun read(name: String): String = assets.open(name).bufferedReader().use { it.readText() }
}
