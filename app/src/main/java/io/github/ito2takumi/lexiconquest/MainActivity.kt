package io.github.ito2takumi.lexiconquest

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import io.github.ito2takumi.lexiconquest.designsystem.LocalPhotoSource
import io.github.ito2takumi.lexiconquest.designsystem.PhotoSource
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
            // Word photos (SPEC 5.8): fetched from the network, memory only
            val photoSource = remember { PhotoSource { topic, url -> container.photos.load(topic, url)?.asImageBitmap() } }
            LexiconQuestTheme(accent = Color(main), accentDark = Color(dark)) {
                CompositionLocalProvider(LocalPhotoSource provides photoSource) {
                    AppNavigation(container)
                }
            }
        }
    }
}
