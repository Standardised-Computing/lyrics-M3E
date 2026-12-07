package io.github.standardisedcomputing.lyricsm3e.ui.player

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.standardisedcomputing.lyricsm3e.LyricsApplication
import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.trackKey
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppPreferences
import io.github.standardisedcomputing.lyricsm3e.data.datastore.PreferencesRepository
import io.github.standardisedcomputing.lyricsm3e.lyrics.LyricsLookup
import io.github.standardisedcomputing.lyricsm3e.lyrics.LyricsRepository
import io.github.standardisedcomputing.lyricsm3e.lyrics.sync.LyricsSynchronizer
import io.github.standardisedcomputing.lyricsm3e.lyrics.sync.PlaybackClock
import io.github.standardisedcomputing.lyricsm3e.playback.NotificationAccess
import io.github.standardisedcomputing.lyricsm3e.playback.PlaybackController
import io.github.standardisedcomputing.lyricsm3e.playback.model.PlaybackActions
import io.github.standardisedcomputing.lyricsm3e.playback.model.PlaybackSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val trackTitle: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long? = null,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val playbackAvailable: Boolean = false,
    val canSeek: Boolean = false,
    val notificationAccessGranted: Boolean = false,
    val lyrics: Lyrics? = null,
    val isLoadingLyrics: Boolean = false,
    val lyricsUnavailable: Boolean = false,
    val lyricsError: String? = null,
    val activeIndex: Int = -1,
    val wordIndex: Int = -1,
    val wordProgress: Float = 0f,
    val autoFollow: Boolean = true,
    val lyricTextSizeSp: Float = 20f,
) {
    val isSynced: Boolean get() = lyrics?.isSynced == true
}

/**
 * Full-screen player state (plan §8). High-frequency sampling (position +
 * word progress) runs only while [onPlayerVisible] reports the player
 * started; when hidden the ticker is cancelled and only low-frequency
 * playback/lyrics/preference changes publish. All synchroniser access is
 * confined to the viewModelScope (main) dispatcher.
 */
class LyricsPlayerViewModel(
    application: Application,
    private val playbackSnapshots: StateFlow<PlaybackSnapshot>,
    private val lyricsRepository: LyricsRepository,
    private val preferencesRepository: PreferencesRepository,
    private val playbackController: PlaybackController,
    private val notificationAccessGrantedProvider: () -> Boolean,
    private val nowElapsedMs: () -> Long = { SystemClock.elapsedRealtime() },
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application = application,
        playbackSnapshots = containerOf(application).playbackSnapshots,
        lyricsRepository = containerOf(application).lyricsRepository,
        preferencesRepository = containerOf(application).preferencesRepository,
        playbackController = containerOf(application).playbackController,
        notificationAccessGrantedProvider = { NotificationAccess.isEnabled(application) },
    )

    private val _uiState = MutableStateFlow(
        PlayerUiState(notificationAccessGranted = notificationAccessGrantedProvider()),
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var synchronizer = LyricsSynchronizer()
    private var synchronizerOffsetMs = 0L
    private var currentLyrics: Lyrics? = null
    private var currentLyricsKey: String? = null
    private var isLoadingLyrics = false
    private var lyricsUnavailable = false
    private var lyricsError: String? = null
    private var notificationAccessGranted = notificationAccessGrantedProvider()

    private var lastPlayback = PlaybackSnapshot()
    private var lastPreferences = AppPreferences()
    private var lastClock: PlaybackClock? = null

    private var fetchJob: Job? = null
    private var tickerJob: Job? = null

    init {
        viewModelScope.launch {
            combine(playbackSnapshots, preferencesRepository.preferences) { snapshot, prefs ->
                snapshot to prefs
            }.collect { (snapshot, prefs) -> onPlaybackOrPreferences(snapshot, prefs) }
        }
    }

    fun onPlayerVisible(visible: Boolean) {
        if (visible) {
            if (tickerJob?.isActive == true) return
            tickerJob = viewModelScope.launch {
                while (isActive) {
                    publish()
                    delay(TICK_INTERVAL_MS)
                }
            }
            refreshNotificationAccess()
        } else {
            tickerJob?.cancel()
            tickerJob = null
        }
    }

    fun refreshNotificationAccess() {
        notificationAccessGranted = notificationAccessGrantedProvider()
        _uiState.value = _uiState.value.copy(
            notificationAccessGranted = notificationAccessGranted,
        )
    }

    fun openNotificationAccessSettings() {
        getApplication<Application>().startActivity(NotificationAccess.settingsIntent())
    }

    fun togglePlayPause() {
        viewModelScope.launch { playbackController.togglePlayback() }
    }

    fun skipNext() {
        viewModelScope.launch { playbackController.skipNext() }
    }

    fun skipPrevious() {
        viewModelScope.launch { playbackController.skipPrevious() }
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        lastClock = PlaybackClock(
            positionMs = target,
            sampledAtElapsedMs = nowElapsedMs(),
            speed = lastClock?.speed ?: 0f,
            isPlaying = lastPlayback.isPlaying,
        )
        lastClock?.let { synchronizer.updateClock(it) }
        publish()
        viewModelScope.launch { playbackController.seekTo(target) }
    }

    fun retryLyrics() {
        lastPlayback.track?.let { fetchLyrics(it, forceRefresh = true) }
    }

    fun onUserScrolled() {
        if (!lastPreferences.autoFollow) return
        viewModelScope.launch { preferencesRepository.setAutoFollow(false) }
    }

    fun returnToCurrentLyric() {
        _uiState.value = _uiState.value.copy(autoFollow = true)
        viewModelScope.launch { preferencesRepository.setAutoFollow(true) }
    }

    private fun onPlaybackOrPreferences(snapshot: PlaybackSnapshot, prefs: AppPreferences) {
        lastPlayback = snapshot
        lastPreferences = prefs

        if (prefs.lyricsOffsetMs != synchronizerOffsetMs) {
            synchronizerOffsetMs = prefs.lyricsOffsetMs
            synchronizer = LyricsSynchronizer(lyricsOffsetMs = prefs.lyricsOffsetMs).apply {
                setLyrics(currentLyrics)
                lastClock?.let { updateClock(it) }
            }
        }

        val clock = PlaybackClock(
            positionMs = snapshot.positionMs,
            sampledAtElapsedMs = snapshot.sampledAtElapsedMs,
            speed = snapshot.speed,
            isPlaying = snapshot.isPlaying,
        )
        lastClock = clock
        synchronizer.setDuration(snapshot.track?.durationMs)
        synchronizer.updateClock(clock)

        val key = snapshot.track?.let { trackKey(it) }
        if (key != currentLyricsKey) {
            currentLyricsKey = key
            currentLyrics = null
            lyricsUnavailable = false
            lyricsError = null
            synchronizer.setLyrics(null)
            snapshot.track?.let { fetchLyrics(it, forceRefresh = false) }
        }

        publish()
    }

    private fun fetchLyrics(
        track: io.github.standardisedcomputing.lyricsm3e.core.model.Track,
        forceRefresh: Boolean,
    ) {
        fetchJob?.cancel()
        isLoadingLyrics = true
        publish()
        fetchJob = viewModelScope.launch {
            try {
                val lookup = lyricsRepository.getLyrics(track, forceRefresh = forceRefresh)
                val currentKey = lastPlayback.track?.let { trackKey(it) }
                if (currentKey == trackKey(track)) {
                    when (lookup) {
                        is LyricsLookup.Found -> {
                            currentLyrics = lookup.lyrics
                            lyricsUnavailable = false
                            lyricsError = null
                            synchronizer.setLyrics(lookup.lyrics)
                        }

                        LyricsLookup.NotFound -> {
                            currentLyrics = null
                            lyricsUnavailable = true
                            lyricsError = null
                        }

                        is LyricsLookup.Failed -> {
                            currentLyrics = null
                            lyricsUnavailable = true
                            lyricsError = lookup.error.message
                        }
                    }
                    isLoadingLyrics = false
                    publish()
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    private fun publish() {
        val now = nowElapsedMs()
        val track = lastPlayback.track
        val snapshot = synchronizer.snapshotAt(now)
        val estimatedPosition = lastClock?.estimatePositionAt(now, track?.durationMs)
            ?: lastPlayback.positionMs
        _uiState.value = PlayerUiState(
            trackTitle = track?.title,
            artist = track?.artist,
            album = track?.album,
            durationMs = track?.durationMs,
            positionMs = estimatedPosition,
            isPlaying = lastPlayback.isPlaying,
            playbackAvailable = lastPlayback.available,
            canSeek = lastPlayback.available && lastPlayback.supports(PlaybackActions.SEEK_TO),
            notificationAccessGranted = notificationAccessGranted,
            lyrics = currentLyrics,
            isLoadingLyrics = isLoadingLyrics,
            lyricsUnavailable = lyricsUnavailable,
            lyricsError = lyricsError,
            activeIndex = snapshot.activeIndex,
            wordIndex = snapshot.wordIndex,
            wordProgress = snapshot.wordProgress,
            autoFollow = lastPreferences.autoFollow,
            lyricTextSizeSp = lastPreferences.lyricTextSizeSp,
        )
    }

    override fun onCleared() {
        tickerJob?.cancel()
        fetchJob?.cancel()
        super.onCleared()
    }

    private companion object {
        const val TICK_INTERVAL_MS = 50L

        fun containerOf(application: Application) =
            (application.applicationContext as LyricsApplication).container
    }
}
