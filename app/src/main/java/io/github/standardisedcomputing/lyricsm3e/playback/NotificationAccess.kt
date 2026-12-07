package io.github.standardisedcomputing.lyricsm3e.playback

import android.content.Context
import android.content.Intent
import android.provider.Settings

object NotificationAccess {

    fun isEnabled(context: Context): Boolean {
        // No public constant exists for this secure-settings key.
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners",
        )
        return isComponentEnabled(
            enabledListenersCsv = enabledListeners,
            packageName = context.packageName,
            className = PlaybackNotificationListenerService::class.java.name,
        )
    }

    /**
     * Pure check against the colon-separated flattened component list stored
     * in Settings.Secure. Malformed entries are skipped, never fatal.
     */
    fun isComponentEnabled(
        enabledListenersCsv: String?,
        packageName: String,
        className: String,
    ): Boolean {
        if (enabledListenersCsv.isNullOrBlank()) return false
        return enabledListenersCsv.split(':').any { entry ->
            val parts = entry.trim().split('/', limit = 2)
            if (parts.size != 2) {
                false
            } else {
                val entryPackage = parts[0]
                val entryClass = parts[1].let { raw ->
                    if (raw.startsWith(".")) entryPackage + raw else raw
                }
                entryPackage == packageName && entryClass == className
            }
        }
    }

    fun settingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
