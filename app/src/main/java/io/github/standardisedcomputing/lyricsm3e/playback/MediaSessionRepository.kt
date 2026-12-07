package io.github.standardisedcomputing.lyricsm3e.playback

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.standardisedcomputing.lyricsm3e.core.model.PlaybackStatus
import io.github.standardisedcomputing.lyricsm3e.playback.model.PlaybackSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

interface PlaybackRepository {
    val snapshots: StateFlow<PlaybackSnapshot>
}

/**
 * Event-driven media-session monitor (plan §4.1). Discovers sessions through
 * [MediaSessionManager]'s active-session listener — never by polling — and
 * tracks the selected session via MediaController callbacks.
 *
 * Main-thread confined: [start]/[stop] and all callbacks are delivered on the
 * main looper. A [SecurityException] from the framework (notification-listener
 * permission revoked) publishes an unavailable snapshot instead of crashing.
 */
class MediaSessionRepository(
    context: Context,
    private val listenerComponent: ComponentName,
    private val preferredPlayerPackage: StateFlow<String?> = MutableStateFlow(null),
    private val nowElapsedMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : PlaybackRepository {

    private val appContext = context.applicationContext
    private val sessionManager =
        appContext.getSystemService(MediaSessionManager::class.java)

    private val _snapshots = MutableStateFlow(PlaybackSnapshot())
    override val snapshots: StateFlow<PlaybackSnapshot> = _snapshots.asStateFlow()

    private val controllers = mutableMapOf<String, MediaController>()
    private val callbacks = mutableMapOf<String, MediaController.Callback>()
    private val lastSeenElapsedMs = mutableMapOf<String, Long>()

    private var currentPackage: String? = null
    private var started = false
    private var preferredJob: Job? = null

    private val activeSessionsListener = MediaSessionManager.OnActiveSessionsChangedListener {
        refreshSessions()
    }

    fun start() {
        if (started) return
        started = true
        sessionManager?.addOnActiveSessionsChangedListener(
            activeSessionsListener,
            listenerComponent,
            Handler(Looper.getMainLooper()),
        )
        preferredJob = scope.launch {
            // StateFlow already conflates equal values.
            preferredPlayerPackage.collect { reselect() }
        }
        refreshSessions()
    }

    fun stop() {
        if (!started) return
        started = false
        preferredJob?.cancel()
        preferredJob = null
        sessionManager?.removeOnActiveSessionsChangedListener(activeSessionsListener)
        controllers.entries.forEach { (pkg, controller) ->
            callbacks[pkg]?.let { callback -> runCatching { controller.unregisterCallback(callback) } }
        }
        callbacks.clear()
        controllers.clear()
        lastSeenElapsedMs.clear()
        currentPackage = null
        _snapshots.value = PlaybackSnapshot()
        // The injected scope is owned by the caller (the listener service);
        // cancelling it here would break a later start() after reconnect.
    }

    /** Currently selected controller, or null. Re-resolved on every session change. */
    fun activeController(): MediaController? = currentPackage?.let { controllers[it] }

    fun refreshSessions() {
        if (!started) return
        val manager = sessionManager ?: run {
            publishUnavailable()
            return
        }
        val sessions = try {
            manager.getActiveSessions(listenerComponent)
        } catch (e: SecurityException) {
            // Permission revoked (or listener not yet connected): degrade.
            publishUnavailable()
            return
        } catch (e: RuntimeException) {
            publishUnavailable()
            return
        }

        val now = nowElapsedMs()
        val seenPackages = sessions.map { it.packageName }.toSet()

        // Drop controllers whose sessions disappeared.
        controllers.keys.filter { it !in seenPackages }.forEach { pkg ->
            val staleController = controllers[pkg]
            callbacks.remove(pkg)?.let { callback ->
                if (staleController != null) {
                    runCatching { staleController.unregisterCallback(callback) }
                }
            }
            controllers.remove(pkg)
            lastSeenElapsedMs.remove(pkg)
            if (currentPackage == pkg) currentPackage = null
        }

        for (controller in sessions) {
            val pkg = controller.packageName ?: continue
            lastSeenElapsedMs[pkg] = now
            if (pkg !in controllers) {
                controllers[pkg] = controller
                val callback = SessionCallback(pkg)
                callbacks[pkg] = callback
                runCatching { controller.registerCallback(callback) }
            }
        }

        reselect()
    }

    private fun reselect() {
        if (!started) return
        val now = nowElapsedMs()
        val candidates = controllers.values.map { controller ->
            SessionCandidate(
                packageName = controller.packageName,
                status = controller.playbackState?.let { MediaMetadataMapper.statusFromState(it.state) }
                    ?: PlaybackStatus.NONE,
                lastSeenElapsedMs = lastSeenElapsedMs[controller.packageName] ?: now,
            )
        }
        val selected = PlayerSelectionPolicy.select(
            candidates = candidates,
            preferredPackage = preferredPlayerPackage.value,
            nowElapsedMs = now,
        )
        val selectedPackage = selected?.packageName

        if (selectedPackage == null) {
            if (currentPackage != null || _snapshots.value.available) {
                currentPackage = null
                publishUnavailable()
            }
            return
        }

        val switched = selectedPackage != currentPackage
        currentPackage = selectedPackage
        lastSeenElapsedMs[selectedPackage] = now
        if (switched) {
            val controller = controllers[selectedPackage]
            if (controller != null) applyControllerSnapshot(controller)
        }
    }

    private fun applyControllerSnapshot(controller: MediaController) {
        val now = nowElapsedMs()
        MediaMetadataMapper.trackFromMetadata(controller.metadata, controller.packageName)
            ?.let { track ->
                _snapshots.value = PlaybackReducer.reduce(
                    _snapshots.value,
                    PlaybackEvent.Metadata(track),
                    now,
                )
            }
        controller.playbackState?.let { state ->
            _snapshots.value = PlaybackReducer.reduce(
                _snapshots.value,
                PlaybackEvent.State(
                    status = MediaMetadataMapper.statusFromState(state.state),
                    positionMs = state.position,
                    speed = state.playbackSpeed.toFloat(),
                    supportedActions = state.actions,
                ),
                now,
            )
        }
        if (_snapshots.value.track == null && controller.metadata != null) {
            // Metadata existed but produced no track (blank title): stay unavailable.
            _snapshots.value = PlaybackSnapshot()
            currentPackage = null
        }
    }

    private fun publishUnavailable() {
        currentPackage = null
        _snapshots.value = PlaybackSnapshot()
    }

    private fun applyMetadata(packageName: String, metadata: MediaMetadata?) {
        if (packageName != currentPackage) return
        val track = MediaMetadataMapper.trackFromMetadata(metadata, packageName) ?: return
        _snapshots.value = PlaybackReducer.reduce(
            _snapshots.value,
            PlaybackEvent.Metadata(track),
            nowElapsedMs(),
        )
    }

    private fun applyPlaybackState(packageName: String, state: PlaybackState?) {
        if (packageName != currentPackage || state == null) return
        _snapshots.value = PlaybackReducer.reduce(
            _snapshots.value,
            PlaybackEvent.State(
                status = MediaMetadataMapper.statusFromState(state.state),
                positionMs = state.position,
                speed = state.playbackSpeed.toFloat(),
                supportedActions = state.actions,
            ),
            nowElapsedMs(),
        )
    }

    private inner class SessionCallback(
        private val packageName: String,
    ) : MediaController.Callback() {

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            lastSeenElapsedMs[packageName] = nowElapsedMs()
            reselect()
            applyMetadata(packageName, metadata)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            lastSeenElapsedMs[packageName] = nowElapsedMs()
            reselect()
            applyPlaybackState(packageName, state)
        }

        override fun onSessionDestroyed() {
            lastSeenElapsedMs.remove(packageName)
            if (packageName == currentPackage) {
                _snapshots.value = PlaybackReducer.reduce(
                    _snapshots.value,
                    PlaybackEvent.SessionDestroyed(packageName),
                    nowElapsedMs(),
                )
                currentPackage = null
            }
            refreshSessions()
        }
    }
}
