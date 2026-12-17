package com.ironlog.app.widget

import androidx.compose.ui.graphics.Color
import com.ironlog.app.data.model.ThemeMode
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.ui.theme.ironlogColorScheme
import androidx.compose.material3.ColorScheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** ColorScheme has no equals; its text lists every colour. */
private fun assertColours(expected: ColorScheme, actual: ColorScheme) = assertEquals(expected.toString(), actual.toString())

class WidgetLookTest {
    private val settings = Settings(themeMode = ThemeMode.DARK)
    private val appLight = ironlogColorScheme(settings.accent, false)
    private val appDark = ironlogColorScheme(settings.accent, true)
    private val wallpaper = WidgetLook(
        appLight.copy(primary = Color(0xFF3366CC), surface = Color(0xFFF0F0FF)),
        appDark.copy(primary = Color(0xFF99BBFF), surface = Color(0xFF101020)),
    )

    @Test fun likeTheAppFollowsTheAppSetting() {
        val look = widgetLook(settings, CommonOptions(), wallpaper)
        assertColours(appDark, look.light)
        assertColours(appDark, look.dark)
    }

    @Test fun lightStaysLight() {
        val look = widgetLook(settings, CommonOptions(theme = WidgetTheme.LIGHT), wallpaper)
        assertColours(appLight, look.light)
        assertColours(appLight, look.dark)
    }

    @Test fun wallpaperFollowsThePhone() {
        val look = widgetLook(settings, CommonOptions(theme = WidgetTheme.WALLPAPER, accent = WidgetAccent.WALLPAPER), wallpaper)
        assertColours(wallpaper.light, look.light)
        assertColours(wallpaper.dark, look.dark)
    }

    @Test fun wallpaperAccentOnAppColours() {
        val look = widgetLook(settings, CommonOptions(accent = WidgetAccent.WALLPAPER), wallpaper)
        assertEquals(wallpaper.dark.primary, look.dark.primary)
        assertEquals(appDark.surface, look.dark.surface)
    }

    @Test fun beforeAndroid12WallpaperChoicesUseTheAppColours() {
        val look = widgetLook(settings, CommonOptions(theme = WidgetTheme.WALLPAPER, accent = WidgetAccent.WALLPAPER), null)
        assertColours(appLight, look.light)
        assertColours(appDark, look.dark)
    }
}
