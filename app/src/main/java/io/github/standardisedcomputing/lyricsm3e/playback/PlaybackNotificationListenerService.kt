package io.github.standardisedcomputing.lyricsm3e.playback

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Bridges notification-listener access to [MediaSessionManager] (plan §4.1):
 * the system binds this service while the user has granted access, and its
 * [ComponentName] authorises `getActiveSessions`. It records nothing and
 * reads no notification content — only its connection state is exposed.
 *
 * The live repository is published via [currentRepository] so the widget and
 * player (which only run while a session exists, i.e. while this service is
 * connected) can resolve transport controls at action time.
 */
class PlaybackNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var repository: MediaSessionRepository? = null

    override fun onCreate() {
        super.onCreate()
        repository = MediaSessionRepository(
            context = applicationContext,
            listenerComponent = ComponentName(this, PlaybackNotificationListenerService::class.java),
            scope = scope,
        )
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _connected.value = true
        repository?.let { repo ->
            currentRepository.value = repo
            repo.start()
        }
    }

    override fun onListenerDisconnected() {
        _connected.value = false
        currentRepository.value = null
        repository?.stop()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        repository?.stop()
        repository = null
        currentRepository.value = null
        _connected.value = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected.asStateFlow()

        private val currentRepository = MutableStateFlow<MediaSessionRepository?>(null)

        /** The repository owned by the currently connected listener service. */
        fun activeRepository(): StateFlow<MediaSessionRepository?> = currentRepository
    }
}
