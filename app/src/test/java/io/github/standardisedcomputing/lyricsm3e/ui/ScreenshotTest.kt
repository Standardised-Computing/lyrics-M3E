package io.github.standardisedcomputing.lyricsm3e.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricLine
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricWord
import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricsFormat
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppPreferences
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppThemeMode
import io.github.standardisedcomputing.lyricsm3e.data.datastore.PreferencesRepository
import io.github.standardisedcomputing.lyricsm3e.data.repository.LyricsCache
import io.github.standardisedcomputing.lyricsm3e.ui.onboarding.OnboardingScreen
import io.github.standardisedcomputing.lyricsm3e.ui.player.LyricRow
import io.github.standardisedcomputing.lyricsm3e.ui.player.PlayerContent
import io.github.standardisedcomputing.lyricsm3e.ui.player.PlayerUiState
import io.github.standardisedcomputing.lyricsm3e.ui.settings.SettingsScreen
import io.github.standardisedcomputing.lyricsm3e.ui.theme.LyricsM3ETheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test

/**
 * Vision (screenshot) tests. Golden images live in src/test/snapshots and
 * double as the README screenshots (docs/screenshots). Regenerate with
 * `./gradlew recordPaparazziDebug` via scripts/gradle-nix.sh; CI verifies.
 */
class ScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6)

    private class FakePreferences(
        initial: AppPreferences = AppPreferences(),
    ) : PreferencesRepository {
        val flow = MutableStateFlow(initial)
        override val preferences: Flow<AppPreferences> = flow
        override suspend fun setThemeMode(mode: AppThemeMode) { flow.value = flow.value.copy(themeMode = mode) }
        override suspend fun setDynamicColor(enabled: Boolean) { flow.value = flow.value.copy(dynamicColor = enabled) }
        override suspend fun setLyricTextSizeSp(sp: Float) { flow.value = flow.value.copy(lyricTextSizeSp = sp) }
        override suspend fun setWidgetLineCount(count: Int) { flow.value = flow.value.copy(widgetLineCount = count) }
        override suspend fun setPreferredPlayerPackage(packageName: String?) {
            flow.value = flow.value.copy(preferredPlayerPackage = packageName)
        }
        override suspend fun setLyricsOffsetMs(offsetMs: Long) { flow.value = flow.value.copy(lyricsOffsetMs = offsetMs) }
        override suspend fun setAutoFollow(enabled: Boolean) { flow.value = flow.value.copy(autoFollow = enabled) }
    }

    private class FakeCache : LyricsCache {
        override fun observeLyrics(trackKey: String): Flow<Lyrics?> = MutableStateFlow(null)
        override suspend fun getLyrics(trackKey: String): Lyrics? = null
        override suspend fun put(
            track: io.github.standardisedcomputing.lyricsm3e.core.model.Track,
            lyrics: Lyrics,
            rawContent: String,
        ) = Unit
        override suspend fun delete(trackKey: String) = Unit
        override suspend fun clearAll(): Int = 0
        override suspend fun pruneFetchedBefore(cutoffEpochMs: Long): Int = 0
        override suspend fun getFailure(trackKey: String) = null
        override suspend fun recordFailure(failure: io.github.standardisedcomputing.lyricsm3e.data.database.LookupFailure) = Unit
        override suspend fun clearFailure(trackKey: String) = Unit
    }

    private fun demoLyrics() = Lyrics(
        id = "lrclib:123",
        trackKey = "billie eilish|bad guy|194",
        source = "lrclib",
        format = LyricsFormat.ENHANCED_LRC,
        isSynced = true,
        lines = listOf(
            LyricLine(
                startMs = 1_000L,
                endMs = 4_200L,
                text = "White shirt now red, my bloody nose",
                words = listOf(
                    LyricWord("White ", 1_000L, 1_400L),
                    LyricWord("shirt ", 1_400L, 1_800L),
                    LyricWord("now ", 1_800L, 2_200L),
                    LyricWord("red, ", 2_200L, 2_600L),
                    LyricWord("my bloody nose", 2_600L, 4_200L),
                ),
            ),
            LyricLine(startMs = 4_200L, endMs = 7_400L, text = "Sleepin', you're on your tippy toes"),
            LyricLine(
                startMs = 7_400L,
                endMs = 10_600L,
                text = "Creepin' around like no one knows",
                words = listOf(
                    LyricWord("Creepin' ", 7_400L, 8_200L),
                    LyricWord("around ", 8_200L, 9_000L),
                    LyricWord("like ", 9_000L, 9_600L),
                    LyricWord("no one knows", 9_600L, 10_600L),
                ),
            ),
            LyricLine(startMs = 10_600L, endMs = 13_800L, text = "Think you're so criminal"),
            LyricLine(startMs = 13_800L, endMs = 17_000L, text = "Bruises on both my knees for you"),
            LyricLine(startMs = 17_000L, endMs = 20_200L, text = "Don't say thank you or please"),
        ),
        providerLyricsId = "123",
    )

    private fun playerState() = PlayerUiState(
        trackTitle = "bad guy",
        artist = "Billie Eilish",
        album = "WHEN WE ALL FALL ASLEEP, WHERE DO WE GO?",
        durationMs = 194_000L,
        positionMs = 8_600L,
        isPlaying = true,
        playbackAvailable = true,
        canSeek = true,
        notificationAccessGranted = true,
        lyrics = demoLyrics(),
        activeIndex = 2,
        wordIndex = 1,
        wordProgress = 0.5f,
        autoFollow = true,
        lyricTextSizeSp = 20f,
    )

    @Test
    fun onboarding() {
        paparazzi.snapshot {
            LyricsM3ETheme(themeMode = AppThemeMode.LIGHT) {
                OnboardingScreen(onGrantAccess = {}, onContinueWithoutAccess = {})
            }
        }
    }

    @Test
    fun settings() {
        paparazzi.snapshot {
            LyricsM3ETheme(themeMode = AppThemeMode.LIGHT) {
                SettingsScreen(
                    preferencesRepository = FakePreferences(),
                    lyricsCache = FakeCache(),
                    onBack = {},
                )
            }
        }
    }

    @Test
    fun playerPlaying() {
        paparazzi.snapshot {
            LyricsM3ETheme(themeMode = AppThemeMode.DARK) {
                PlayerContent(
                    state = playerState(),
                    onTogglePlayPause = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onSeekTo = {},
                    onRetryLyrics = {},
                    onOpenNotificationAccessSettings = {},
                    onUserScrolled = {},
                    onReturnToCurrentLyric = {},
                )
            }
        }
    }

    @Test
    fun playerDark() {
        paparazzi.snapshot {
            LyricsM3ETheme(themeMode = AppThemeMode.DARK) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column {
                    demoLyrics().lines.forEachIndexed { index, line ->
                        LyricRow(
                            line = line,
                            isActiveLine = index == 2,
                            wordIndex = if (index == 2) 1 else -1,
                            wordProgress = 0.5f,
                            textSizeSp = 20f,
                        )
                    }
                    }
                }
            }
        }
    }

    @Test
    fun playerNoAccess() {
        paparazzi.snapshot {
            LyricsM3ETheme(themeMode = AppThemeMode.LIGHT) {
                PlayerContent(
                    state = PlayerUiState(notificationAccessGranted = false),
                    onTogglePlayPause = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onSeekTo = {},
                    onRetryLyrics = {},
                    onOpenNotificationAccessSettings = {},
                    onUserScrolled = {},
                    onReturnToCurrentLyric = {},
                )
            }
        }
    }
}
