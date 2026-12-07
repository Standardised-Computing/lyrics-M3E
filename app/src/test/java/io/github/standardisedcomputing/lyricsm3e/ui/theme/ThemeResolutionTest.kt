package io.github.standardisedcomputing.lyricsm3e.ui.theme

import androidx.compose.ui.graphics.Color
import io.github.standardisedcomputing.lyricsm3e.data.datastore.AppThemeMode
import io.github.standardisedcomputing.lyricsm3e.widget.WidgetThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeResolutionTest {

    private fun assertScheme(
        expected: EffectiveColorScheme,
        mode: AppThemeMode,
        dynamic: Boolean,
        systemDark: Boolean,
        supported: Boolean
    ) {
        assertEquals(expected, resolveEffectiveScheme(mode, dynamic, systemDark, supported))
    }

    // --- resolveDarkTheme ---

    @Test
    fun resolveDarkTheme_lightIsNeverDark() {
        assertFalse(resolveDarkTheme(AppThemeMode.LIGHT, systemInDark = false))
        assertFalse(resolveDarkTheme(AppThemeMode.LIGHT, systemInDark = true))
    }

    @Test
    fun resolveDarkTheme_darkIsAlwaysDark() {
        assertTrue(resolveDarkTheme(AppThemeMode.DARK, systemInDark = false))
        assertTrue(resolveDarkTheme(AppThemeMode.DARK, systemInDark = true))
    }

    @Test
    fun resolveDarkTheme_systemFollowsSystem() {
        assertFalse(resolveDarkTheme(AppThemeMode.SYSTEM, systemInDark = false))
        assertTrue(resolveDarkTheme(AppThemeMode.SYSTEM, systemInDark = true))
    }

    @Test
    fun resolveDarkTheme_dynamicFollowsSystem() {
        assertFalse(resolveDarkTheme(AppThemeMode.DYNAMIC, systemInDark = false))
        assertTrue(resolveDarkTheme(AppThemeMode.DYNAMIC, systemInDark = true))
    }

    // --- resolveEffectiveScheme: SYSTEM (wallpaper by default) ---

    @Test
    fun resolveEffectiveScheme_systemUsesWallpaperWhenEnabledAndSupported() {
        assertScheme(EffectiveColorScheme.DYNAMIC_LIGHT, AppThemeMode.SYSTEM, true, false, true)
        assertScheme(EffectiveColorScheme.DYNAMIC_DARK, AppThemeMode.SYSTEM, true, true, true)
        assertScheme(EffectiveColorScheme.STATIC_LIGHT, AppThemeMode.SYSTEM, true, false, false)
        assertScheme(EffectiveColorScheme.STATIC_DARK, AppThemeMode.SYSTEM, true, true, false)
        assertScheme(EffectiveColorScheme.STATIC_LIGHT, AppThemeMode.SYSTEM, false, false, true)
        assertScheme(EffectiveColorScheme.STATIC_DARK, AppThemeMode.SYSTEM, false, true, true)
    }

    // --- resolveEffectiveScheme: LIGHT / DARK (forced static) ---

    @Test
    fun resolveEffectiveScheme_lightIsAlwaysStaticLight() {
        assertScheme(EffectiveColorScheme.STATIC_LIGHT, AppThemeMode.LIGHT, true, true, true)
        assertScheme(EffectiveColorScheme.STATIC_LIGHT, AppThemeMode.LIGHT, true, false, true)
        assertScheme(EffectiveColorScheme.STATIC_LIGHT, AppThemeMode.LIGHT, false, true, false)
    }

    @Test
    fun resolveEffectiveScheme_darkIsAlwaysStaticDark() {
        assertScheme(EffectiveColorScheme.STATIC_DARK, AppThemeMode.DARK, true, false, true)
        assertScheme(EffectiveColorScheme.STATIC_DARK, AppThemeMode.DARK, true, true, true)
        assertScheme(EffectiveColorScheme.STATIC_DARK, AppThemeMode.DARK, false, false, false)
    }

    // --- resolveEffectiveScheme: DYNAMIC ---

    @Test
    fun resolveEffectiveScheme_dynamicWhenEnabledAndSupported() {
        assertScheme(EffectiveColorScheme.DYNAMIC_LIGHT, AppThemeMode.DYNAMIC, true, false, true)
        assertScheme(EffectiveColorScheme.DYNAMIC_DARK, AppThemeMode.DYNAMIC, true, true, true)
    }

    @Test
    fun resolveEffectiveScheme_dynamicFallsBackWhenUnsupported() {
        assertScheme(EffectiveColorScheme.STATIC_LIGHT, AppThemeMode.DYNAMIC, true, false, false)
        assertScheme(EffectiveColorScheme.STATIC_DARK, AppThemeMode.DYNAMIC, true, true, false)
    }

    @Test
    fun resolveEffectiveScheme_dynamicFallsBackWhenDisabled() {
        assertScheme(EffectiveColorScheme.STATIC_LIGHT, AppThemeMode.DYNAMIC, false, false, true)
        assertScheme(EffectiveColorScheme.STATIC_DARK, AppThemeMode.DYNAMIC, false, true, true)
        assertScheme(EffectiveColorScheme.STATIC_LIGHT, AppThemeMode.DYNAMIC, false, false, false)
        assertScheme(EffectiveColorScheme.STATIC_DARK, AppThemeMode.DYNAMIC, false, true, false)
    }

    // --- resolveWidgetPalette ---

    @Test
    fun resolveWidgetPalette_systemFollowsSystem() {
        assertSame(LightWidgetPalette, resolveWidgetPalette(WidgetThemeMode.SYSTEM, systemInDark = false))
        assertSame(DarkWidgetPalette, resolveWidgetPalette(WidgetThemeMode.SYSTEM, systemInDark = true))
    }

    @Test
    fun resolveWidgetPalette_forcedModesIgnoreSystem() {
        assertSame(LightWidgetPalette, resolveWidgetPalette(WidgetThemeMode.LIGHT, systemInDark = true))
        assertSame(DarkWidgetPalette, resolveWidgetPalette(WidgetThemeMode.DARK, systemInDark = false))
        assertSame(MonochromeWidgetPalette, resolveWidgetPalette(WidgetThemeMode.MONOCHROME, systemInDark = false))
        assertSame(MonochromeWidgetPalette, resolveWidgetPalette(WidgetThemeMode.MONOCHROME, systemInDark = true))
    }

    @Test
    fun widgetPalettes_haveExpectedAnchorColors() {
        assertEquals(Color(0xFFFFFBFE), LightWidgetPalette.background)
        assertEquals(Color(0xFF1C1B1F), LightWidgetPalette.onBackground)
        assertEquals(Color(0xFF6750A4), LightWidgetPalette.activeLyric)
        assertEquals(Color(0xFF141218), DarkWidgetPalette.background)
        assertEquals(Color(0xFFE6E0E9), DarkWidgetPalette.onBackground)
        assertEquals(Color(0xFFD0BCFF), DarkWidgetPalette.activeLyric)
        assertEquals(Color(0xFFFFFFFF), MonochromeWidgetPalette.background)
        assertEquals(Color(0xFF000000), MonochromeWidgetPalette.onBackground)
        assertEquals(Color(0xFF000000), MonochromeWidgetPalette.activeLyric)
    }
}
