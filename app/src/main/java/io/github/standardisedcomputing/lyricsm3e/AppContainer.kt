package io.github.standardisedcomputing.lyricsm3e

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.room.Room
import io.github.standardisedcomputing.lyricsm3e.data.CachePruner
import io.github.standardisedcomputing.lyricsm3e.diag.CrashReporter
import io.github.standardisedcomputing.lyricsm3e.data.database.LyricsDatabase
import io.github.standardisedcomputing.lyricsm3e.data.database.LyricsMigrations
import io.github.standardisedcomputing.lyricsm3e.data.datastore.DataStorePreferencesRepository
import io.github.standardisedcomputing.lyricsm3e.data.repository.RoomLyricsCache
import io.github.standardisedcomputing.lyricsm3e.lyrics.LyricsRepository
import io.github.standardisedcomputing.lyricsm3e.lyrics.net.createLyricsHttpClient
import io.github.standardisedcomputing.lyricsm3e.lyrics.provider.LrcLibProvider
import io.github.standardisedcomputing.lyricsm3e.playback.ActiveSessionPlaybackController
import io.github.standardisedcomputing.lyricsm3e.playback.MediaSessionRepository
import io.github.standardisedcomputing.lyricsm3e.playback.PlaybackController
import io.github.standardisedcomputing.lyricsm3e.playback.PlaybackNotificationListenerService
import io.github.standardisedcomputing.lyricsm3e.playback.model.PlaybackSnapshot
import io.github.standardisedcomputing.lyricsm3e.widget.LyricsWidget
import io.github.standardisedcomputing.lyricsm3e.widget.LyricsWidgetState
import io.github.standardisedcomputing.lyricsm3e.widget.WidgetConfigurationRepository
import io.github.standardisedcomputing.lyricsm3e.widget.WidgetSnapshotStore
import io.github.standardisedcomputing.lyricsm3e.widget.WidgetStateRepository
import io.github.standardisedcomputing.lyricsm3e.widget.WidgetUpdateScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Manual constructor-injection container (ADR-001). Owns the long-lived
 * repositories, the shared HTTP client, and the widget-update pipeline:
 * state snapshots are persisted and rendered only on meaningful changes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppContainer(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Crash diagnostics (docs/DEBUGGING.md); installed before anything else can crash. */
    val crashReporter: CrashReporter = CrashReporter(appContext).apply { install() }

    val database: LyricsDatabase = Room.databaseBuilder(
        appContext,
        LyricsDatabase::class.java,
        "lyrics.db",
    ).addMigrations(*LyricsMigrations.all).build()

    val lyricsCache = RoomLyricsCache(database)

    val preferencesRepository = DataStorePreferencesRepository(appContext)

    private val httpClient = createLyricsHttpClient(
        userAgent = "LyricsM3E/0.1.0 (Android; io.github.standardisedcomputing.lyricsm3e)",
    )

    val lyricsRepository = LyricsRepository(
        cache = lyricsCache,
        providers = listOf(LrcLibProvider(httpClient)),
        onDiagnostic = { message -> crashReporter.breadcrumb("lyrics", message) },
    )

    private val preferredPlayerPackage: StateFlow<String?> =
        preferencesRepository.preferences
            .map { it.preferredPlayerPackage }
            .stateIn(scope, SharingStarted.Eagerly, null)

    val mediaSessionRepository: MediaSessionRepository = MediaSessionRepository(
        context = appContext,
        listenerComponent = ComponentName(
            appContext,
            PlaybackNotificationListenerService::class.java,
        ),
        preferredPlayerPackage = preferredPlayerPackage,
        scope = scope,
    )

    /** Live playback snapshots, empty-unavailable while the listener is disconnected. */
    val playbackSnapshots: StateFlow<PlaybackSnapshot> =
        PlaybackNotificationListenerService.activeRepository()
            .flatMapLatest { repo -> repo?.snapshots ?: flowOf(PlaybackSnapshot()) }
            .stateIn(scope, SharingStarted.Eagerly, PlaybackSnapshot())

    val playbackController: PlaybackController = ActiveSessionPlaybackController {
        PlaybackNotificationListenerService.activeRepository().value
    }

    val widgetSnapshotStore = WidgetSnapshotStore(appContext)

    val widgetConfigurationRepository = WidgetConfigurationRepository(appContext)

    val widgetStateRepository = WidgetStateRepository(
        playbackSnapshots = playbackSnapshots,
        lyricsRepository = lyricsRepository,
        preferencesRepository = preferencesRepository,
        scope = scope,
    )

    init {
        scope.launch { CachePruner(appContext, lyricsCache).maybePrune() }
        widgetStateRepository.start()
        scope.launch {
            publishWidgetUpdates(
                updates = WidgetUpdateScheduler.meaningfulUpdates(widgetStateRepository.states),
                snapshotStore = widgetSnapshotStore,
                updateWidgets = { LyricsWidget().updateAll(appContext) },
            )
        }
    }
}

/**
 * Persists every meaningful update before rendering it. A snapshot save
 * failure must not block the render attempt, and a render failure must not
 * crash the collector.
 */
internal suspend fun publishWidgetUpdates(
    updates: Flow<LyricsWidgetState>,
    snapshotStore: WidgetSnapshotStore,
    updateWidgets: suspend () -> Unit,
) {
    updates.collect { state ->
        runCatching { snapshotStore.save(state) }
            .onFailure { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Widget snapshot save failed", error)
            }
        runCatching { updateWidgets() }
            .onFailure { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Widget update failed", error)
            }
    }
}

private const val TAG = "AppContainer"

class LyricsApplication : android.app.Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

fun Context.appContainer(): AppContainer =
    (applicationContext as LyricsApplication).container
