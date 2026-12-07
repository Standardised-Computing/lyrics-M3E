package io.github.standardisedcomputing.lyricsm3e

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppPreferences
import io.github.standardisedcomputing.lyricsm3e.ui.theme.LyricsM3ETheme

class MainActivity : ComponentActivity() {

    companion object {
        /** Set by the home-screen widget when its body is tapped (player). */
        const val EXTRA_OPEN_PLAYER = "io.github.standardisedcomputing.lyricsm3e.OPEN_PLAYER"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = appContainer().preferencesRepository.preferences
        setContent {
            val prefs by preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
            LyricsM3ETheme(themeMode = prefs.themeMode, dynamicColor = prefs.dynamicColor) {
                Text(text = "lyrics-M3E")
            }
        }
    }
}
