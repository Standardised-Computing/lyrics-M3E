package io.github.standardisedcomputing.lyricsm3e.widget

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import io.github.standardisedcomputing.lyricsm3e.publishWidgetUpdates
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WidgetSnapshotPersistenceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `line-only meaningful updates overwrite the persisted snapshot`() = runBlocking {
        val file: File = tempFolder.newFile("widget-state.preferences_pb")
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(produceFile = { file })
        val store = WidgetSnapshotStore(dataStore)

        val arrival = LyricsWidgetState(
            trackTitle = "Song",
            artist = "Artist",
            currentLine = "line 0",
            nextLines = listOf("line 1"),
            isPlaying = true,
            hasLyrics = true,
            playbackAvailable = true,
            trackKey = "artist|song|200000",
            lyricsId = "lrclib:1",
        )
        val advanced = arrival.copy(
            previousLines = listOf("line 0"),
            currentLine = "line 1",
            nextLines = listOf("line 2"),
        )
        val states = MutableStateFlow(arrival)
        val rendered = Channel<Unit>(Channel.UNLIMITED)
        val job = launch {
            publishWidgetUpdates(
                updates = WidgetUpdateScheduler.meaningfulUpdates(states, debounceMs = 10L),
                snapshotStore = store,
                updateWidgets = { rendered.send(Unit) },
            )
        }

        rendered.receive()
        states.value = advanced
        rendered.receive()

        job.cancelAndJoin()
        assertEquals(advanced, store.load())
    }
}
