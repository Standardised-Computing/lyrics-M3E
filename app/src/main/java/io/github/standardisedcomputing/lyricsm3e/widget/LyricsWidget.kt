package io.github.standardisedcomputing.lyricsm3e.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import io.github.standardisedcomputing.lyricsm3e.MainActivity
import io.github.standardisedcomputing.lyricsm3e.appContainer

/**
 * Home-screen lyrics widget (plan §7). Renders only the compact snapshot
 * persisted by [WidgetStateRepository] — it never queries Room, the network
 * or media sessions. Updates are discrete line-level snapshots pushed by
 * the application; there is no periodic refresh (`updatePeriodMillis=0`).
 *
 * Colours are static placeholders until PR7 swaps in the M3E semantic
 * palette; the layout model (which lines/controls per size) is PR5's.
 */
class LyricsWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(120.dp, 120.dp),
            DpSize(250.dp, 160.dp),
            DpSize(360.dp, 300.dp),
        ),
    )

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val container = context.appContainer()
        val widgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }
            .getOrDefault(0)
        val state = container.widgetSnapshotStore.load() ?: LyricsWidgetState()
        val config = container.widgetConfigurationRepository.get(widgetId)
        provideContent {
            WidgetContent(state = state, config = config)
        }
    }
}

class LyricsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LyricsWidget()
}

private val WidgetBackground = ColorProvider(Color(0xFF1B1B1F), Color(0xFFF6F2FA))
private val ActiveLyricColor = ColorProvider(Color(0xFFF6F2FA), Color(0xFF1B1B1F))
private val InactiveLyricColor = ColorProvider(Color(0xFFCAC4D0), Color(0xFF49454F))
private val PlaybackControlColor = ColorProvider(Color(0xFFD0BCFF), Color(0xFF6750A4))

@Composable
private fun WidgetContent(
    state: LyricsWidgetState,
    config: WidgetConfig,
) {
    val size = LocalSize.current
    val model = WidgetLayoutModelFactory.modelFor(
        state = state,
        sizeClass = WidgetLayoutModelFactory.sizeClassFor(size.width.value, size.height.value),
    )
    val textScale = config.textSizeScale

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetBackground)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clickable(
                actionStartActivity<MainActivity>(
                    actionParametersOf(
                        ActionParameters.Key<Boolean>(MainActivity.EXTRA_OPEN_PLAYER) to true,
                    ),
                ),
            ),
    ) {
        when {
            state.isLoading && state.currentLine == null -> {
                Text(
                    text = "Finding lyrics…",
                    style = TextStyle(color = InactiveLyricColor, fontSize = (14 * textScale).sp),
                )
            }

            !state.playbackAvailable -> {
                Text(
                    text = state.trackTitle ?: "No music playing",
                    style = TextStyle(
                        color = ActiveLyricColor,
                        fontSize = (16 * textScale).sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = "Play something in Spotify and lyrics will appear here.",
                    style = TextStyle(color = InactiveLyricColor, fontSize = (13 * textScale).sp),
                )
            }

            !state.hasLyrics -> {
                Header(state, textScale)
                Text(
                    text = "No lyrics found for this track",
                    style = TextStyle(color = InactiveLyricColor, fontSize = (14 * textScale).sp),
                )
                Spacer(modifier = GlanceModifier.height(6.dp))
                Button(
                    text = "Retry",
                    onClick = actionRunCallback<RefreshLyricsActionCallback>(),
                )
            }

            else -> {
                if (model.showTrackHeader) {
                    Header(state, textScale)
                    Spacer(modifier = GlanceModifier.height(4.dp))
                }
                model.previousLines.forEach { line ->
                    Text(
                        text = line.ifBlank { " " },
                        style = TextStyle(color = InactiveLyricColor, fontSize = (13 * textScale).sp),
                        maxLines = 1,
                    )
                }
                Text(
                    text = model.currentLine ?: state.nextLines.firstOrNull().orEmpty(),
                    style = TextStyle(
                        color = ActiveLyricColor,
                        fontSize = (19 * textScale).sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 2,
                )
                model.nextLines.forEach { line ->
                    Text(
                        text = line.ifBlank { " " },
                        style = TextStyle(color = InactiveLyricColor, fontSize = (13 * textScale).sp),
                        maxLines = 1,
                    )
                }
            }
        }

        if (state.playbackAvailable && state.hasLyrics) {
            Spacer(modifier = GlanceModifier.height(8.dp))
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                if (model.showFullControls) {
                    Button(
                        text = "Previous",
                        onClick = actionRunCallback<PreviousActionCallback>(),
                    )
                    Spacer(modifier = GlanceModifier.width(8.dp))
                }
                Button(
                    text = if (state.isPlaying) "Pause" else "Play",
                    onClick = actionRunCallback<PlayPauseActionCallback>(),
                )
                if (model.showFullControls) {
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    Button(
                        text = "Next",
                        onClick = actionRunCallback<NextActionCallback>(),
                    )
                }
            }
        }
    }
}

@Composable
private fun Header(state: LyricsWidgetState, textScale: Float) {
    Text(
        text = state.trackTitle.orEmpty(),
        style = TextStyle(
            color = ActiveLyricColor,
            fontSize = (15 * textScale).sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Start,
        ),
        maxLines = 1,
    )
    state.artist?.takeIf { it.isNotBlank() }?.let { artist ->
        Text(
            text = artist,
            style = TextStyle(color = InactiveLyricColor, fontSize = (12 * textScale).sp),
            maxLines = 1,
        )
    }
}
