package io.github.ito2takumi.lexiconquest

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.ito2takumi.lexiconquest.designsystem.LexiconQuestTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as LexiconQuestApp).container
        setContent {
            LexiconQuestTheme {
                AppNavigation(container)
            }
        }
    }
}
