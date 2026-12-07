package io.github.standardisedcomputing.lyricsm3e.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationAccessTest {

    private val pkg = "io.github.standardisedcomputing.lyricsm3e"
    private val cls = "io.github.standardisedcomputing.lyricsm3e.playback.PlaybackNotificationListenerService"

    @Test
    fun `matches fully qualified and abbreviated class names`() {
        assertTrue(NotificationAccess.isComponentEnabled("$pkg/$cls", pkg, cls))
        assertTrue(
            NotificationAccess.isComponentEnabled(
                "com.other.app/com.other.app.Listener:$pkg/.playback.PlaybackNotificationListenerService",
                pkg,
                cls,
            ),
        )
    }

    @Test
    fun `rejects other packages, malformed entries and empty values`() {
        assertFalse(NotificationAccess.isComponentEnabled("com.other.app/com.other.app.Listener", pkg, cls))
        assertFalse(NotificationAccess.isComponentEnabled("garbage-entry", pkg, cls))
        assertFalse(NotificationAccess.isComponentEnabled("", pkg, cls))
        assertFalse(NotificationAccess.isComponentEnabled(null, pkg, cls))
    }
}
