package io.github.ito2takumi.lexiconquest

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ito2takumi.lexiconquest.core.rewards.RewardCatalog
import io.github.ito2takumi.lexiconquest.designsystem.LexiconQuestTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as LexiconQuestApp).container
        setContent {
            // Theme chosen in Rewards (SPEC 6.5). meadow until it has loaded
            val snap by container.progress.progress.collectAsStateWithLifecycle(initialValue = null)
            val (main, dark) = RewardCatalog.THEMES[snap?.theme] ?: RewardCatalog.THEMES.getValue("meadow")
            LexiconQuestTheme(accent = Color(main), accentDark = Color(dark)) {
                AppNavigation(container)
            }
        }
    }
}
