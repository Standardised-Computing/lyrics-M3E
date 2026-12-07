package io.github.standardisedcomputing.lyricsm3e

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppPreferences
import io.github.standardisedcomputing.lyricsm3e.playback.NotificationAccess
import io.github.standardisedcomputing.lyricsm3e.ui.onboarding.OnboardingScreen
import io.github.standardisedcomputing.lyricsm3e.ui.player.LyricsPlayerViewModel
import io.github.standardisedcomputing.lyricsm3e.ui.player.PlayerScreen
import io.github.standardisedcomputing.lyricsm3e.ui.settings.SettingsScreen
import io.github.standardisedcomputing.lyricsm3e.ui.theme.LyricsM3ETheme

class MainActivity : ComponentActivity() {

    companion object {
        /** Set by the home-screen widget when its body is tapped (player). */
        const val EXTRA_OPEN_PLAYER = "io.github.standardisedcomputing.lyricsm3e.OPEN_PLAYER"
    }

    private enum class Screen { ONBOARDING, PLAYER, SETTINGS }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = appContainer()
        val openedFromWidget = intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)
        setContent {
            val prefs by container.preferencesRepository.preferences
                .collectAsStateWithLifecycle(initialValue = AppPreferences())

            var accessGranted by remember {
                mutableStateOf(NotificationAccess.isEnabled(this@MainActivity))
            }
            var screen by remember {
                mutableStateOf(
                    if (openedFromWidget || accessGranted) Screen.PLAYER else Screen.ONBOARDING,
                )
            }

            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                accessGranted = NotificationAccess.isEnabled(this@MainActivity)
            }
            LaunchedEffect(accessGranted) {
                if (accessGranted && screen == Screen.ONBOARDING) {
                    screen = Screen.PLAYER
                }
            }

            LyricsM3ETheme(themeMode = prefs.themeMode, dynamicColor = prefs.dynamicColor) {
                when (screen) {
                    Screen.ONBOARDING -> OnboardingScreen(
                        onGrantAccess = {
                            startActivity(NotificationAccess.settingsIntent())
                        },
                        onContinueWithoutAccess = { screen = Screen.PLAYER },
                    )

                    Screen.PLAYER -> Scaffold(
                        topBar = {
                            TopAppBar(
                                title = { Text(text = "Lyrics M3E") },
                                actions = {
                                    IconButton(onClick = { screen = Screen.SETTINGS }) {
                                        Icon(
                                            imageVector = Icons.Filled.Settings,
                                            contentDescription = "Settings",
                                        )
                                    }
                                },
                            )
                        },
                    ) { padding ->
                        val playerViewModel: LyricsPlayerViewModel = viewModel()
                        PlayerScreen(
                            viewModel = playerViewModel,
                            modifier = Modifier.padding(padding),
                        )
                    }

                    Screen.SETTINGS -> SettingsScreen(
                        preferencesRepository = container.preferencesRepository,
                        lyricsCache = container.lyricsCache,
                        onBack = { screen = Screen.PLAYER },
                    )
                }
            }
        }
    }
}
