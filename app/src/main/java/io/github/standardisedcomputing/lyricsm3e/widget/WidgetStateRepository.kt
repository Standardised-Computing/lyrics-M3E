package io.github.standardisedcomputing.lyricsm3e.widget

import android.os.SystemClock
import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.core.model.trackKey
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppPreferences
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppThemeMode
import io.github.standardisedcomputing.lyricsm3e.data.datastore.PreferencesRepository
import io.github.standardisedcomputing.lyricsm3e.lyrics.LyricsLookup
import io.github.standardisedcomputing.lyricsm3e.lyrics.LyricsRepository
import io.github.standardisedcomputing.lyricsm3e.lyrics.sync.LyricsSynchronizer
import io.github.standardisedcomputing.lyricsm3e.lyrics.sync.PlaybackClock
import io.github.standardisedcomputing.lyricsm3e.playback.model.PlaybackSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

fun AppThemeMode.toWidgetThemeMode(): WidgetThemeMode = when (this) {
    AppThemeMode.SYSTEM -> WidgetThemeMode.SYSTEM
    AppThemeMode.LIGHT -> WidgetThemeMode.LIGHT
    AppThemeMode.DARK -> WidgetThemeMode.DARK
    AppThemeMode.DYNAMIC -> WidgetThemeMode.SYSTEM // dynamic colour resolves at render time (PR7)
}

/**
 * Owns the widget-facing state: playback snapshot + lyrics + synchroniser ->
 * [LyricsWidgetState]. Playback-position ticks alone never publish; a single
 * bounded boundary job is rescheduled to the next lyric line start while
 * playing, and re-anchored on every platform callback (plan §10.1–10.2).
 *
 * All synchroniser access happens inside [scope] coroutines on the default
 * (main) dispatcher, respecting the synchroniser's single-thread confinement.
 */
class WidgetStateRepository(
    private val playbackSnapshots: StateFlow<PlaybackSnapshot>,
    private val lyricsRepository: LyricsRepository,
    private val preferencesRepository: PreferencesRepository,
    private val nowElapsedMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) {
    private val _states = MutableStateFlow(LyricsWidgetState())
    val states: StateFlow<LyricsWidgetState> = _states.asStateFlow()

    private var synchronizer = LyricsSynchronizer()
    private var synchronizerOffsetMs = 0L
    private var currentLyrics: Lyrics? = null
    private var currentLyricsKey: String? = null
    private var lastClock: PlaybackClock? = null
    private var lastTrack: Track? = null
    private var lastPreferences: AppPreferences = AppPreferences()
    private var isLoadingLyrics = false

    private var fetchJob: Job? = null
    private var boundaryJob: Job? = null
    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            combine(playbackSnapshots, preferencesRepository.preferences) { snapshot, prefs ->
                snapshot to prefs
            }.collect { (snapshot, prefs) ->
                onPlaybackOrPreferences(snapshot, prefs)
            }
        }
    }

    fun stop() {
        started = false
        fetchJob?.cancel()
        boundaryJob?.cancel()
        fetchJob = null
        boundaryJob = null
        scope.cancel()
    }

    /** Retry lyrics lookup for the current track (widget refresh action). */
    suspend fun refreshCurrentTrack() {
        val track = lastTrack ?: return
        fetchLyrics(track, forceRefresh = true)
    }

    private fun onPlaybackOrPreferences(snapshot: PlaybackSnapshot, prefs: AppPreferences) {
        lastPreferences = prefs
        lastTrack = snapshot.track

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
            synchronizer.setLyrics(null)
            snapshot.track?.let { fetchLyrics(it, forceRefresh = false) }
        }

        publish()
        restartBoundaryJob()
    }

    private fun fetchLyrics(track: Track, forceRefresh: Boolean) {
        fetchJob?.cancel()
        isLoadingLyrics = true
        fetchJob = scope.launch {
            try {
                val lookup = lyricsRepository.getLyrics(track, forceRefresh = forceRefresh)
                if (!currentCoroutineContext().isActive) return@launch
                // Drop results for a track that is no longer current.
                val currentKey = playbackSnapshots.value.track?.let { trackKey(it) }
                if (currentKey == trackKey(track)) {
                    currentLyrics = (lookup as? LyricsLookup.Found)?.lyrics
                    synchronizer.setLyrics(currentLyrics)
                    publish()
                    restartBoundaryJob()
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                isLoadingLyrics = false
            }
        }
    }

    private fun publish() {
        val track = lastTrack
        val prefs = lastPreferences
        val playback = playbackSnapshots.value
        val snapshot = synchronizer.snapshotAt(nowElapsedMs())
        _states.value = WidgetStateReducer.reduce(
            track = track,
            lyrics = currentLyrics,
            activeIndex = snapshot.activeIndex,
            isPlaying = playback.isPlaying,
            isLoading = isLoadingLyrics,
            playbackAvailable = playback.available,
            themeMode = prefs.themeMode.toWidgetThemeMode(),
            lineCount = prefs.widgetLineCount,
            expectedTrackKey = track?.let { trackKey(it) },
            dynamicColor = prefs.dynamicColor,
        )
    }

    private fun restartBoundaryJob() {
        boundaryJob?.cancel()
        boundaryJob = scope.launch {
            while (isActive) {
                val waitMs = nextBoundaryDelayMs() ?: break
                delay(waitMs)
                publish()
            }
        }
    }

    /**
     * Delay until the next line boundary — a single wake-up, however far
     * away the line is (long instrumental gaps coast). Platform callbacks
     * (seek/pause/speed/track) re-anchor the clock and restart this job, so
     * no periodic drift-check wake-ups are needed. Null when nothing should
     * be scheduled (paused, unsynced, or no lyrics).
     */
    private fun nextBoundaryDelayMs(): Long? {
        val clock = lastClock ?: return null
        if (!clock.isPlaying) return null
        val current = currentLyrics ?: return null
        if (!current.isSynced || current.lines.isEmpty()) return null

        val now = nowElapsedMs()
        val snapshot = synchronizer.snapshotAt(now)
        val effectiveMs = clock.estimatePositionAt(now, lastTrack?.durationMs) + synchronizerOffsetMs
        val nextStartMs = if (snapshot.activeIndex >= 0) {
            current.lines.getOrNull(snapshot.activeIndex + 1)?.startMs
        } else {
            current.lines.first().startMs
        } ?: return null

        val remaining = nextStartMs - effectiveMs
        return remaining.coerceAtLeast(MIN_BOUNDARY_DELAY_MS)
    }

    private companion object {
        const val MIN_BOUNDARY_DELAY_MS = 50L
    }
}
