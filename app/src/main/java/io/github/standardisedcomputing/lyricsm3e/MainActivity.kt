package io.github.standardisedcomputing.lyricsm3e

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text

class MainActivity : ComponentActivity() {

    companion object {
        /** Set by the home-screen widget when its body is tapped (player). */
        const val EXTRA_OPEN_PLAYER = "io.github.standardisedcomputing.lyricsm3e.OPEN_PLAYER"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Text(text = "lyrics-M3E") }
    }
}
