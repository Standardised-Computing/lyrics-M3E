package io.github.standardisedcomputing.lyricsm3e.ui.player

import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.PlaybackStatus
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.core.model.trackKey
import io.github.standardisedcomputing.lyricsm3e.data.database.LookupFailure
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppPreferences
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppThemeMode
import io.github.standardisedcomputing.lyricsm3e.data.datastore.PreferencesRepository
import io.github.standardisedcomputing.lyricsm3e.data.repository.LyricsCache
import io.github.standardisedcomputing.lyricsm3e.lyrics.LyricsRepository
import io.github.standardisedcomputing.lyricsm3e.lyrics.provider.LyricsCandidate
import io.github.standardisedcomputing.lyricsm3e.lyrics.provider.LyricsProvider
import io.github.standardisedcomputing.lyricsm3e.playback.PlaybackController
import io.github.standardisedcomputing.lyricsm3e.playback.model.PlaybackActions
import io.github.standardisedcomputing.lyricsm3e.playback.model.PlaybackSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicLong
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LyricsPlayerViewModelTest {

    private class FakeCache : LyricsCache {
        val lyricsByKey = mutableMapOf<String, Lyrics>()
        val failuresByKey = mutableMapOf<String, LookupFailure>()
        override fun observeLyrics(trackKey: String): Flow<Lyrics?> = flowOf(lyricsByKey[trackKey])
        override suspend fun getLyrics(trackKey: String): Lyrics? = lyricsByKey[trackKey]
        override suspend fun put(track: Track, lyrics: Lyrics, rawContent: String) {
            lyricsByKey[trackKey(track)] = lyrics
        }
        override suspend fun delete(trackKey: String) {
            lyricsByKey.remove(trackKey); failuresByKey.remove(trackKey)
        }
        override suspend fun pruneFetchedBefore(cutoffEpochMs: Long): Int = 0
        override suspend fun clearAll(): Int { val n = lyricsByKey.size; lyricsByKey.clear(); failuresByKey.clear(); return n }
        override suspend fun getFailure(trackKey: String): LookupFailure? = failuresByKey[trackKey]
        override suspend fun recordFailure(failure: LookupFailure) { failuresByKey[failure.trackKey] = failure }
        override suspend fun clearFailure(trackKey: String) { failuresByKey.remove(trackKey) }
    }

    private class FakePreferences : PreferencesRepository {
        val flow = MutableStateFlow(AppPreferences())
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

    private class FakeController : PlaybackController {
        val seeks = mutableListOf<Long>()
        var toggles = 0
        var nexts = 0
        var prevs = 0
        override suspend fun play(): Result<Unit> { toggles++; return Result.success(Unit) }
        override suspend fun pause(): Result<Unit> { toggles++; return Result.success(Unit) }
        override suspend fun togglePlayback(): Result<Unit> { toggles++; return Result.success(Unit) }
        override suspend fun skipNext(): Result<Unit> { nexts++; return Result.success(Unit) }
        override suspend fun skipPrevious(): Result<Unit> { prevs++; return Result.success(Unit) }
        override suspend fun seekTo(positionMs: Long): Result<Unit> {
            seeks += positionMs
            return Result.success(Unit)
        }
    }

    private fun providerReturning(syncedFor: (Track) -> String) = object : LyricsProvider {
        override val id = "fake"
        override val priority = 0
        override suspend fun search(track: Track): Result<List<LyricsCandidate>> =
            Result.success(
                listOf(
                    LyricsCandidate(
                        providerId = "fake",
                        providerLyricsId = track.title,
                        trackName = track.title,
                        artistName = track.artist,
                        albumName = track.album,
                        durationMs = track.durationMs,
                        instrumental = false,
                        plainLyrics = null,
                        syncedLyrics = syncedFor(track),
                    ),
                ),
            )
    }

    @Before
    fun setUpMain() = Unit

    @After
    fun tearDownMain() {
        Dispatchers.resetMain()
    }

    private val trackA = Track("Song A", "Artist", "Album", 200_000L, "com.spotify.music")
    private val trackB = Track("Song B", "Artist", "Album", 190_000L, "com.spotify.music")

    private fun playingSnapshot(track: Track, positionMs: Long = 500L, sampledAt: Long = 9_500L) =
        PlaybackSnapshot(
            track = track,
            status = PlaybackStatus.PLAYING,
            positionMs = positionMs,
            sampledAtElapsedMs = sampledAt,
            speed = 1f,
            supportedActions = PlaybackActions.PLAY_PAUSE or PlaybackActions.SEEK_TO,
            available = true,
        )

    private class Fixture(
        val viewModel: LyricsPlayerViewModel,
        val playback: MutableStateFlow<PlaybackSnapshot>,
        val preferences: FakePreferences,
        val controller: FakeController,
        val fakeNow: AtomicLong,
    )

    private fun fixture(
        syncedFor: (Track) -> String = {
            "[00:01.00]<00:01.00>hello <00:01.50>world\n[00:03.00]next line"
        },
    ): Fixture {
        val playback = MutableStateFlow(playingSnapshot(trackA))
        val preferences = FakePreferences()
        val controller = FakeController()
        val fakeNow = AtomicLong(10_000L)
        val viewModel = LyricsPlayerViewModel(
            application = RuntimeEnvironment.getApplication(),
            playbackSnapshots = playback,
            lyricsRepository = LyricsRepository(
                FakeCache(),
                listOf(providerReturning(syncedFor)),
            ),
            preferencesRepository = preferences,
            playbackController = controller,
            notificationAccessGrantedProvider = { true },
            nowElapsedMs = { fakeNow.get() },
        )
        return Fixture(viewModel, playback, preferences, controller, fakeNow)
    }

    @Test
    fun `loads lyrics and highlights first word`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fixture = fixture()
        runCurrent()

        val state = fixture.viewModel.uiState.value
        assertEquals("Song A", state.trackTitle)
        assertEquals("hello world", state.lyrics?.lines?.first()?.text)
        assertEquals(0, state.activeIndex)
        assertEquals(0, state.wordIndex)
        assertFalse(state.isLoadingLyrics)
        assertTrue(state.canSeek)
    }

    @Test
    fun `ticker advances word progress only while visible`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fixture = fixture()
        runCurrent()

        fixture.viewModel.onPlayerVisible(true)
        fixture.fakeNow.set(11_700L) // effective position 2700ms: second word
        advanceTimeBy(60L)
        runCurrent()
        var state = fixture.viewModel.uiState.value
        assertEquals(1, state.wordIndex)
        assertEquals(0.8f, state.wordProgress, 0.01f)
        assertEquals(2_700L, state.positionMs)

        fixture.viewModel.onPlayerVisible(false)
        fixture.fakeNow.set(13_500L) // would be past line 2 if ticker ran
        advanceTimeBy(500L)
        runCurrent()
        state = fixture.viewModel.uiState.value
        assertEquals(0, state.activeIndex)
        assertEquals(2_700L, state.positionMs)
    }

    @Test
    fun `seek delegates and updates active line optimistically`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fixture = fixture()
        runCurrent()

        fixture.viewModel.seekTo(3_100L)
        runCurrent()

        assertEquals(listOf(3_100L), fixture.controller.seeks)
        val state = fixture.viewModel.uiState.value
        assertEquals(3_100L, state.positionMs)
        assertEquals(1, state.activeIndex)
    }

    @Test
    fun `user scroll suspends auto-follow and return re-enables it`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fixture = fixture()
        runCurrent()
        assertTrue(fixture.viewModel.uiState.value.autoFollow)

        fixture.viewModel.onUserScrolled()
        runCurrent()
        assertFalse(fixture.preferences.flow.value.autoFollow)
        assertFalse(fixture.viewModel.uiState.value.autoFollow)

        fixture.viewModel.returnToCurrentLyric()
        runCurrent()
        assertTrue(fixture.preferences.flow.value.autoFollow)
        assertTrue(fixture.viewModel.uiState.value.autoFollow)
    }

    @Test
    fun `track change fetches new lyrics`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fixture = fixture { track ->
            if (track.title == "Song A") "[00:01.00]aaa" else "[00:01.00]bbb"
        }
        runCurrent()
        assertEquals("aaa", fixture.viewModel.uiState.value.lyrics?.lines?.single()?.text)

        fixture.playback.value = playingSnapshot(trackB, positionMs = 1_500L, sampledAt = 10_000L)
        runCurrent()

        val state = fixture.viewModel.uiState.value
        assertEquals("Song B", state.trackTitle)
        assertEquals("bbb", state.lyrics?.lines?.single()?.text)
    }
}
