package io.github.standardisedcomputing.lyricsm3e.widget

import android.content.Context
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import io.github.standardisedcomputing.lyricsm3e.appContainer

/**
 * Widget transport actions. Every invocation re-resolves the active media
 * session through the container's controller (plan §7.5); failures are
 * logged and surface as the next state snapshot rather than a crash.
 */
class PlayPauseActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val result = context.appContainer().playbackController.togglePlayback()
        result.exceptionOrNull()?.let { error ->
            Log.w(TAG, "togglePlayback failed", error)
            context.appContainer().crashReporter.breadcrumb(
                "widget-action",
                "togglePlayback failed: ${error.javaClass.simpleName}",
            )
        }
    }
}

class PreviousActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val result = context.appContainer().playbackController.skipPrevious()
        result.exceptionOrNull()?.let { error ->
            Log.w(TAG, "skipPrevious failed", error)
            context.appContainer().crashReporter.breadcrumb(
                "widget-action",
                "skipPrevious failed: ${error.javaClass.simpleName}",
            )
        }
    }
}

class NextActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val result = context.appContainer().playbackController.skipNext()
        result.exceptionOrNull()?.let { error ->
            Log.w(TAG, "skipNext failed", error)
            context.appContainer().crashReporter.breadcrumb(
                "widget-action",
                "skipNext failed: ${error.javaClass.simpleName}",
            )
        }
    }
}

class RefreshLyricsActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        context.appContainer().widgetStateRepository.refreshCurrentTrack()
        LyricsWidget().updateAll(context)
    }
}

private const val TAG = "LyricsWidgetActions"
