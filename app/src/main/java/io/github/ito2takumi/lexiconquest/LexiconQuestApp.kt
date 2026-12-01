package io.github.ito2takumi.lexiconquest

import android.app.Application

class LexiconQuestApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
