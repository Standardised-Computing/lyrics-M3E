package io.github.standardisedcomputing.lyricsm3e.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppPreferences
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppThemeMode
import io.github.standardisedcomputing.lyricsm3e.data.datastore.DataStorePreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PreferencesRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun repository(): DataStorePreferencesRepository {
        val file: File = tempFolder.newFile("test.preferences_pb")
        val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(produceFile = { file })
        return DataStorePreferencesRepository(store)
    }

    @Test
    fun `defaults are emitted first`() = runTest {
        assertEquals(AppPreferences(), repository().preferences.first())
    }

    @Test
    fun `updates round-trip and clamp`() = runTest {
        val repo = repository()
        repo.setThemeMode(AppThemeMode.DARK)
        repo.setLyricTextSizeSp(100f)
        repo.setWidgetLineCount(99)
        repo.setLyricsOffsetMs(-99_999L)
        repo.setPreferredPlayerPackage("com.spotify.music")

        val prefs = repo.preferences.first()
        assertEquals(AppThemeMode.DARK, prefs.themeMode)
        assertEquals(40f, prefs.lyricTextSizeSp)
        assertEquals(9, prefs.widgetLineCount)
        assertEquals(-10_000L, prefs.lyricsOffsetMs)
        assertEquals("com.spotify.music", prefs.preferredPlayerPackage)

        repo.setPreferredPlayerPackage(null)
        assertNull(repo.preferences.first().preferredPlayerPackage)
    }
}
