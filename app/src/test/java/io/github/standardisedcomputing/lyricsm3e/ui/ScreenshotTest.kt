package io.github.standardisedcomputing.lyricsm3e.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricLine
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricWord
import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricsFormat
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppPreferences
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppThemeMode
import io.github.standardisedcomputing.lyricsm3e.data.datastore.PreferencesRepository
import io.github.standardisedcomputing.lyricsm3e.data.repository.LyricsCache
import io.github.standardisedcomputing.lyricsm3e.ui.onboarding.OnboardingScreen
import io.github.standardisedcomputing.lyricsm3e.ui.player.LyricRow
import io.github.standardisedcomputing.lyricsm3e.ui.player.PlayerContent
import io.github.standardisedcomputing.lyricsm3e.ui.player.PlayerUiState
import io.github.standardisedcomputing.lyricsm3e.ui.settings.SettingsScreen
import io.github.standardisedcomputing.lyricsm3e.ui.theme.LyricsM3ETheme
import io.github.standardisedcomputing.lyricsm3e.widget.LyricsWidgetState
import io.github.standardisedcomputing.lyricsm3e.widget.WidgetThemeMode
import io.github.standardisedcomputing.lyricsm3e.widget.LyricsWidget
import androidx.glance.appwidget.composeForPreview
import kotlinx.coroutines.runBlocking
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test

/**
 * Vision (screenshot) tests. Golden images live in src/test/snapshots and
 * double as the README screenshots (docs/screenshots). Regenerate with
 * `./gradlew recordPaparazziDebug` via scripts/gradle-nix.sh; CI verifies.
 */
class ScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6)

    private class FakePreferences(
        initial: AppPreferences = AppPreferences(),
    ) : PreferencesRepository {
        val flow = MutableStateFlow(initial)
        override val preferences: Flow<AppPreferences> = flow
        override suspend fun setThemeMode(mode: AppThemeMode) { flow.value = flow.value.copy(themeMode = mode) }
        override suspend fun setDynamicColor(enabled: Boolean) { flow.value = flow.value.copy(dynamicColor = enabled) }
        override suspend fun setLyricTextSizeSp(sp: Float) { flow.value = flow.value.copy(lyricTextSizeSp = sp) }
        override suspend fun setWidgetLineCount(count: Int) { flow.value = flow.value.copy(widgetLineCount = count) }
        override suspend fun setPreferredPlayerPackage(packageName: String?) {
            flow.value = flow.value.copy(preferredPlayerPackage = packageName)
        }
        override suspend fun setLyricsOffsetMs(offsetMs: Long) { flow.value = flow.value.copy(lyricsOffsetMs = offsetMs) }
        override suspend fun setAutoFollow(enabled: Boolean) { flow.value = flow.value.copy(autoFollow = enabled) }
    }

    private class FakeCache : LyricsCache {
        override fun observeLyrics(trackKey: String): Flow<Lyrics?> = MutableStateFlow(null)
        override suspend fun getLyrics(trackKey: String): Lyrics? = null
        override suspend fun put(
            track: io.github.standardisedcomputing.lyricsm3e.core.model.Track,
            lyrics: Lyrics,
            rawContent: String,
        ) = Unit
        override suspend fun delete(trackKey: String) = Unit
        override suspend fun clearAll(): Int = 0
        override suspend fun pruneFetchedBefore(cutoffEpochMs: Long): Int = 0
        override suspend fun getFailure(trackKey: String) = null
        override suspend fun recordFailure(failure: io.github.standardisedcomputing.lyricsm3e.data.database.LookupFailure) = Unit
        override suspend fun clearFailure(trackKey: String) = Unit
    }

    private fun demoLyrics() = Lyrics(
        id = "lrclib:123",
        trackKey = "billie eilish|bad guy|194",
        source = "lrclib",
        format = LyricsFormat.ENHANCED_LRC,
        isSynced = true,
        lines = listOf(
            LyricLine(
                startMs = 1_000L,
                endMs = 4_200L,
                text = "White shirt now red, my bloody nose",
                words = listOf(
                    LyricWord("White ", 1_000L, 1_400L),
                    LyricWord("shirt ", 1_400L, 1_800L),
                    LyricWord("now ", 1_800L, 2_200L),
                    LyricWord("red, ", 2_200L, 2_600L),
                    LyricWord("my bloody nose", 2_600L, 4_200L),
                ),
            ),
            LyricLine(startMs = 4_200L, endMs = 7_400L, text = "Sleepin', you're on your tippy toes"),
            LyricLine(
                startMs = 7_400L,
                endMs = 10_600L,
                text = "Creepin' around like no one knows",
                words = listOf(
                    LyricWord("Creepin' ", 7_400L, 8_200L),
                    LyricWord("around ", 8_200L, 9_000L),
                    LyricWord("like ", 9_000L, 9_600L),
                    LyricWord("no one knows", 9_600L, 10_600L),
                ),
            ),
            LyricLine(startMs = 10_600L, endMs = 13_800L, text = "Think you're so criminal"),
            LyricLine(startMs = 13_800L, endMs = 17_000L, text = "Bruises on both my knees for you"),
            LyricLine(startMs = 17_000L, endMs = 20_200L, text = "Don't say thank you or please"),
        ),
        providerLyricsId = "123",
    )

    private fun playerState() = PlayerUiState(
        trackTitle = "bad guy",
        artist = "Billie Eilish",
        album = "WHEN WE ALL FALL ASLEEP, WHERE DO WE GO?",
        durationMs = 194_000L,
        positionMs = 8_600L,
        isPlaying = true,
        playbackAvailable = true,
        canSeek = true,
        notificationAccessGranted = true,
        lyrics = demoLyrics(),
        activeIndex = 2,
        wordIndex = 1,
        wordProgress = 0.5f,
        autoFollow = true,
        lyricTextSizeSp = 20f,
    )

    @Test
    fun onboarding() {
        paparazzi.snapshot {
            LyricsM3ETheme(themeMode = AppThemeMode.LIGHT) {
                OnboardingScreen(onGrantAccess = {}, onContinueWithoutAccess = {})
            }
        }
    }

    @Test
    fun settings() {
        paparazzi.snapshot {
            LyricsM3ETheme(themeMode = AppThemeMode.LIGHT) {
                SettingsScreen(
                    preferencesRepository = FakePreferences(),
                    lyricsCache = FakeCache(),
                    onBack = {},
                )
            }
        }
    }

    @Test
    fun playerPlaying() {
        paparazzi.snapshot {
            LyricsM3ETheme(themeMode = AppThemeMode.DARK) {
                PlayerContent(
                    state = playerState(),
                    onTogglePlayPause = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onSeekTo = {},
                    onRetryLyrics = {},
                    onOpenNotificationAccessSettings = {},
                    onUserScrolled = {},
                    onReturnToCurrentLyric = {},
                )
            }
        }
    }

    @Test
    fun playerDark() {
        paparazzi.snapshot {
            LyricsM3ETheme(themeMode = AppThemeMode.DARK) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column {
                    demoLyrics().lines.forEachIndexed { index, line ->
                        LyricRow(
                            line = line,
                            isActiveLine = index == 2,
                            wordIndex = if (index == 2) 1 else -1,
                            wordProgress = 0.5f,
                            textSizeSp = 20f,
                        )
                    }
                    }
                }
            }
        }
    }

    @Test
    fun playerNoAccess() {
        paparazzi.snapshot {
            LyricsM3ETheme(themeMode = AppThemeMode.LIGHT) {
                PlayerContent(
                    state = PlayerUiState(notificationAccessGranted = false),
                    onTogglePlayPause = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onSeekTo = {},
                    onRetryLyrics = {},
                    onOpenNotificationAccessSettings = {},
                    onUserScrolled = {},
                    onReturnToCurrentLyric = {},
                )
            }
        }
    }

    @Test
    fun widgetOnHomeScreen() {
        val context = paparazzi.context
        val density = context.resources.displayMetrics.density
        val info = android.appwidget.AppWidgetProviderInfo().apply {
            provider = android.content.ComponentName(
                context,
                io.github.standardisedcomputing.lyricsm3e.widget.LyricsWidgetReceiver::class.java,
            )
            // AppWidgetProviderInfo dimensions are pixels, not dp.
            minWidth = (350 * density).toInt()
            minHeight = (205 * density).toInt()
            minResizeWidth = (350 * density).toInt()
            minResizeHeight = (205 * density).toInt()
            targetCellWidth = 4
            targetCellHeight = 3
            initialLayout = io.github.standardisedcomputing.lyricsm3e.R.layout.widget_initial_layout
            previewLayout = initialLayout
            resizeMode = android.appwidget.AppWidgetProviderInfo.RESIZE_BOTH
            widgetCategory = android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
        }
        val widget = LyricsWidget().apply {
            previewState = LyricsWidgetState(
                trackTitle = "bad guy",
                artist = "Billie Eilish",
                previousLines = demoLyrics().lines.take(2).map { it.text },
                currentLine = demoLyrics().lines[2].text,
                nextLines = demoLyrics().lines.drop(3).take(2).map { it.text },
                isPlaying = true,
                hasLyrics = true,
                playbackAvailable = true,
                themeMode = WidgetThemeMode.DARK,
                dynamicColor = false,
            )
        }
        val remoteViews = runBlocking { widget.composeForPreview(context, 1, info) }
        paparazzi.snapshot(buildHomeScreen(context, remoteViews))
    }
}

/** Simulated launcher home screen hosting the real Glance widget RemoteViews. */
private fun buildHomeScreen(
    context: android.content.Context,
    widgetRemoteViews: android.widget.RemoteViews,
): android.view.View {
    val density = context.resources.displayMetrics.density
    fun dp(value: Float): Int = (value * density).roundToInt()

    fun roundedRect(color: Int, cornerDp: Float) = android.graphics.drawable.GradientDrawable().apply {
        shape = android.graphics.drawable.GradientDrawable.RECTANGLE
        cornerRadius = dp(cornerDp).toFloat()
        setColor(color)
    }

    fun circle(color: Int) = android.graphics.drawable.GradientDrawable().apply {
        shape = android.graphics.drawable.GradientDrawable.OVAL
        setColor(color)
    }

    fun label(text: String, sizeSp: Float, color: Int, bold: Boolean = false): android.widget.TextView =
        android.widget.TextView(context).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(color)
            if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
        }

    fun appIcon(labelText: String, color: Int, showLabel: Boolean): android.view.View {
        val cell = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER_HORIZONTAL
        }
        val tile = android.widget.FrameLayout(context).apply {
            background = roundedRect(color, 16f)
            layoutParams = android.view.ViewGroup.LayoutParams(dp(56f), dp(56f))
        }
        tile.addView(
            android.widget.TextView(context).apply {
                text = labelText.first().toString()
                textSize = 22f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(android.graphics.Color.WHITE)
                gravity = android.view.Gravity.CENTER
                layoutParams = android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                )
            },
        )
        cell.addView(tile)
        if (showLabel) {
            cell.addView(
                label(labelText, 11f, android.graphics.Color.WHITE).apply {
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = dp(4f) }
                },
            )
        }
        cell.layoutParams = android.widget.LinearLayout.LayoutParams(0, -2, 1f)
        return cell
    }

    fun iconRow(icons: List<Pair<String, Int>>, showLabels: Boolean = true): android.view.View {
        val row = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
        icons.forEach { (name, color) -> row.addView(appIcon(name, color, showLabels)) }
        return row
    }

    fun signalBars(): android.view.View {
        val bars = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.BOTTOM
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { marginEnd = dp(6f) }
        }
        listOf(4f, 6f, 8f, 11f).forEach { barHeight ->
            bars.addView(
                android.view.View(context).apply {
                    background = roundedRect(android.graphics.Color.WHITE, 1f)
                    layoutParams = android.widget.LinearLayout.LayoutParams(dp(3f), dp(barHeight)).apply {
                        marginEnd = if (barHeight == 11f) 0 else dp(2f)
                    }
                },
            )
        }
        return bars
    }

    fun battery(): android.view.View {
        val outer = android.widget.FrameLayout(context).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(dp(24f), dp(12f))
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = dp(4f).toFloat()
                setStroke(dp(1f), android.graphics.Color.argb(200, 255, 255, 255))
                setColor(android.graphics.Color.TRANSPARENT)
            }
        }
        outer.addView(
            android.view.View(context).apply {
                background = roundedRect(android.graphics.Color.WHITE, 2f)
                layoutParams = android.widget.FrameLayout.LayoutParams(
                    dp(15f),
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                ).apply {
                    setMargins(dp(2f), dp(2f), 0, dp(2f))
                }
            },
        )
        return outer
    }

    val column = android.widget.LinearLayout(context).apply {
        orientation = android.widget.LinearLayout.VERTICAL
        layoutParams = android.view.ViewGroup.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
        )
        setPadding(dp(18f), dp(14f), dp(18f), dp(14f))
    }

    // Status bar
    val statusRow = android.widget.LinearLayout(context).apply {
        orientation = android.widget.LinearLayout.HORIZONTAL
        gravity = android.view.Gravity.CENTER_VERTICAL
        layoutParams = android.widget.LinearLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
        )
    }
    statusRow.addView(label("9:41", 14f, android.graphics.Color.WHITE, bold = true))
    statusRow.addView(
        android.view.View(context).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(0, 1, 1f)
        },
    )
    statusRow.addView(signalBars())
    statusRow.addView(label("5G", 11f, android.graphics.Color.WHITE, bold = true).apply {
        layoutParams = android.widget.LinearLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { marginEnd = dp(6f) }
    })
    statusRow.addView(battery())
    column.addView(statusRow)

    column.addView(
        android.view.View(context).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                dp(24f),
            )
        },
    )

    // Widget
    val widgetHolder = android.widget.FrameLayout(context).apply {
        layoutParams = android.widget.LinearLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            dp(205f),
        )
        background = roundedRect(0xFF141218.toInt(), 24f)
        outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        clipToOutline = true
    }
    val widgetView = widgetRemoteViews.apply(context, widgetHolder)
    widgetHolder.addView(
        widgetView,
        android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
        ),
    )
    column.addView(widgetHolder)

    column.addView(
        android.view.View(context).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                dp(30f),
            )
        },
    )

    column.addView(
        iconRow(
            listOf(
                "Messages" to 0xFF34C759.toInt(),
                "Photos" to 0xFFFB8C00.toInt(),
                "Camera" to 0xFF616161.toInt(),
                "Maps" to 0xFF1E88E5.toInt(),
            ),
        ),
    )
    column.addView(
        android.view.View(context).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                dp(18f),
            )
        },
    )
    column.addView(
        iconRow(
            listOf(
                "Clock" to 0xFF212121.toInt(),
                "Files" to 0xFF8E24AA.toInt(),
                "Notes" to 0xFFF9A825.toInt(),
                "Health" to 0xFFE53935.toInt(),
            ),
        ),
    )

    // Weight spacer pushes dock to the bottom
    column.addView(
        android.view.View(context).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
        },
    )

    // Page dots
    val dots = android.widget.LinearLayout(context).apply {
        orientation = android.widget.LinearLayout.HORIZONTAL
        gravity = android.view.Gravity.CENTER_HORIZONTAL
        layoutParams = android.widget.LinearLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
        )
    }
    listOf(18f to android.graphics.Color.WHITE, 6f to android.graphics.Color.argb(115, 255, 255, 255), 6f to android.graphics.Color.argb(115, 255, 255, 255))
        .forEachIndexed { index, (widthDp, dotColor) ->
            dots.addView(
                android.view.View(context).apply {
                    background = circle(dotColor)
                    layoutParams = android.widget.LinearLayout.LayoutParams(dp(widthDp), dp(6f)).apply {
                        if (index > 0) marginStart = dp(6f)
                    }
                },
            )
        }
    column.addView(dots)

    column.addView(
        android.view.View(context).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                dp(12f),
            )
        },
    )

    // Dock
    val dock = android.widget.LinearLayout(context).apply {
        orientation = android.widget.LinearLayout.HORIZONTAL
        background = roundedRect(android.graphics.Color.argb(36, 255, 255, 255), 28f)
        setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        layoutParams = android.widget.LinearLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
        )
    }
    listOf(
        "Phone" to 0xFF34C759.toInt(),
        "Browser" to 0xFF1E88E5.toInt(),
        "Chat" to 0xFFFB8C00.toInt(),
        "Songs" to 0xFF6750A4.toInt(),
    ).forEach { (name, color) -> dock.addView(appIcon(name, color, showLabel = false)) }
    column.addView(dock)

    return android.widget.FrameLayout(context).apply {
        layoutParams = android.view.ViewGroup.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
        )
        background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF2B1B4D.toInt(), 0xFF6750A4.toInt(), 0xFF1B3A5C.toInt()),
        )
        addView(column)
    }
}
