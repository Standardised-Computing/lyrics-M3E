package io.github.standardisedcomputing.lyricsm3e.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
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
import io.github.standardisedcomputing.lyricsm3e.LyricsApplication
import io.github.standardisedcomputing.lyricsm3e.MainActivity
import io.github.standardisedcomputing.lyricsm3e.ui.theme.WidgetPalette
import io.github.standardisedcomputing.lyricsm3e.ui.theme.resolveWidgetPaletteForRender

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

    /** Preview/test state override used by providePreview when set. */
    internal var previewState: LyricsWidgetState? = null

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
        val widgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }
            .getOrDefault(0)
        provideWidget(context, widgetId)
    }

    // Glance previews (Studio widget preview, Paparazzi vision tests) call
    // providePreview instead of provideGlance; render the same content.
    override suspend fun providePreview(
        context: Context,
        appWidgetId: Int,
    ) {
        provideWidget(context, appWidgetId)
    }

    private suspend fun provideWidget(
        context: Context,
        widgetId: Int,
    ) {
        // Resilient cast: Studio/Paparazzi previews run without LyricsApplication.
        val container = (context.applicationContext as? LyricsApplication)?.container
        val state = previewState ?: runCatching { container?.widgetSnapshotStore?.load() }
            .getOrNull() ?: LyricsWidgetState()
        val config = runCatching { container?.widgetConfigurationRepository?.get(widgetId) }
            .getOrNull() ?: WidgetConfig(widgetId)
        val systemInDark = (context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        // A per-widget explicit theme overrides the app-wide preference.
        val effectiveMode = if (config.themeMode != WidgetThemeMode.SYSTEM) {
            config.themeMode
        } else {
            state.themeMode
        }
        val palette = resolveWidgetPaletteForRender(
            context = context,
            mode = effectiveMode,
            dynamicColorEnabled = state.dynamicColor,
            systemInDark = systemInDark,
        )
        provideContent {
            WidgetContent(state = state, config = config, palette = palette)
        }
    }
}

class LyricsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LyricsWidget()
}

@Composable
internal fun WidgetContent(
    state: LyricsWidgetState,
    config: WidgetConfig,
    palette: WidgetPalette,
) {
    val widgetBackground = ColorProvider(day = palette.background, night = palette.background)
    val activeLyricColor = ColorProvider(day = palette.activeLyric, night = palette.activeLyric)
    val inactiveLyricColor = ColorProvider(day = palette.inactiveLyric, night = palette.inactiveLyric)
    val size = LocalSize.current
    val model = WidgetLayoutModelFactory.modelFor(
        state = state,
        sizeClass = WidgetLayoutModelFactory.sizeClassFor(size.width.value, size.height.value),
    )
    val textScale = config.textSizeScale

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(widgetBackground)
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
                    style = TextStyle(color = inactiveLyricColor, fontSize = (14 * textScale).sp),
                )
            }

            !state.playbackAvailable -> {
                Text(
                    text = state.trackTitle ?: "No music playing",
                    style = TextStyle(
                        color = activeLyricColor,
                        fontSize = (16 * textScale).sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = "Play something in Spotify and lyrics will appear here.",
                    style = TextStyle(color = inactiveLyricColor, fontSize = (13 * textScale).sp),
                )
            }

            !state.hasLyrics -> {
                Header(state, textScale, palette)
                Text(
                    text = "No lyrics found for this track",
                    style = TextStyle(color = inactiveLyricColor, fontSize = (14 * textScale).sp),
                )
                Spacer(modifier = GlanceModifier.height(6.dp))
                Button(
                    text = "Retry",
                    onClick = actionRunCallback<RefreshLyricsActionCallback>(),
                )
            }

            else -> {
                if (model.showTrackHeader) {
                    Header(state, textScale, palette)
                    Spacer(modifier = GlanceModifier.height(4.dp))
                }
                model.previousLines.forEach { line ->
                    Text(
                        text = line.ifBlank { " " },
                        style = TextStyle(color = inactiveLyricColor, fontSize = (13 * textScale).sp),
                        maxLines = 1,
                    )
                }
                Text(
                    text = model.currentLine?.takeIf { it.isNotBlank() } ?: "♪",
                    style = TextStyle(
                        color = activeLyricColor,
                        fontSize = (19 * textScale).sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = if (model.sizeClass == WidgetSizeClass.SMALL) 1 else 2,
                )
                model.nextLines.forEach { line ->
                    Text(
                        text = line.ifBlank { " " },
                        style = TextStyle(color = inactiveLyricColor, fontSize = (13 * textScale).sp),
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
private fun Header(state: LyricsWidgetState, textScale: Float, palette: WidgetPalette) {
    Text(
        text = state.trackTitle.orEmpty(),
        style = TextStyle(
            color = ColorProvider(day = palette.activeLyric, night = palette.activeLyric),
            fontSize = (15 * textScale).sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Start,
        ),
        maxLines = 1,
    )
    state.artist?.takeIf { it.isNotBlank() }?.let { artist ->
        Text(
            text = artist,
            style = TextStyle(color = ColorProvider(day = palette.secondaryText, night = palette.secondaryText), fontSize = (12 * textScale).sp),
            maxLines = 1,
        )
    }
}
