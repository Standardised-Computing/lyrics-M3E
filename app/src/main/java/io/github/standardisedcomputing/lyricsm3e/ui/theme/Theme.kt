package io.github.standardisedcomputing.lyricsm3e.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppThemeMode

object UiVersion {
    val supportsDynamicColor: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}

@Composable
fun LyricsM3ETheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    systemInDark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val effective = resolveEffectiveScheme(
        mode = themeMode,
        dynamicColorEnabled = dynamicColor,
        systemInDark = systemInDark,
        dynamicSupported = UiVersion.supportsDynamicColor
    )
    val colorScheme = when (effective) {
        EffectiveColorScheme.STATIC_LIGHT -> LyricsLightColorScheme
        EffectiveColorScheme.STATIC_DARK -> LyricsDarkColorScheme
        // Inline SDK guards: lint cannot prove the helper-based check above.
        EffectiveColorScheme.DYNAMIC_LIGHT ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicLightColorScheme(context)
            } else {
                LyricsLightColorScheme
            }

        EffectiveColorScheme.DYNAMIC_DARK ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicDarkColorScheme(context)
            } else {
                LyricsDarkColorScheme
            }
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = LyricsMotion.scheme,
        typography = AppTypography,
        shapes = AppShapes,
    ) {
        // Screens paint colorScheme.background themselves; default text must
        // follow the scheme instead of the platform window's content colour.
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onBackground,
        ) {
            content()
        }
    }
}
