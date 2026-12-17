package com.ironlog.app.widget

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ironlog.app.R
import com.ironlog.app.data.model.ThemeMode
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.ui.theme.ironlogColorScheme
import androidx.glance.material3.ColorProviders as MaterialColorProviders

/** Padding inside every widget. */
internal val WidgetPad = 16.dp
internal val TitleSize = 14.sp
internal val BodySize = 14.sp
internal val LabelSize = 12.sp

/** A measured value, the one big number of a widget. */
internal val ValueSize = 22.sp

/** Heights of one line of text in the sizes above at font scale 1, for room left to a bitmap. */
internal val LabelLine = 16.dp
internal val BodyLine = 20.dp
internal val ValueLine = 30.dp

/** The phone's font scale: text lines grow with it, a bitmap beside them has to shrink. */
@Composable
internal fun fontScale(): Float = androidx.glance.LocalContext.current.resources.configuration.fontScale
private val PillPadH = 16.dp
private val PillPadV = 6.dp

/** The colours one placed widget uses in light and in dark mode (the same scheme twice when it stays one). */
data class WidgetLook(val light: ColorScheme, val dark: ColorScheme) {
    fun of(dark: Boolean): ColorScheme = if (dark) this.dark else light
}

private val DefaultLook = Settings().let { WidgetLook(ironlogColorScheme(it.accent, false), ironlogColorScheme(it.accent, true)) }

val LocalWidgetLook = staticCompositionLocalOf { DefaultLook }

/** The wallpaper's colours on Android 12 and later, else null. */
fun wallpaperLook(context: Context): WidgetLook? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        WidgetLook(dynamicLightColorScheme(context), dynamicDarkColorScheme(context))
    } else {
        null
    }

/**
 * The colours of a widget with [options], given the app's [settings] and the [wallpaper] colours (null
 * before Android 12, where wallpaper choices fall back to the app's colours). "Like the app" follows
 * the app's theme setting; the app accent is the wallpaper's when the app itself uses wallpaper colours.
 */
fun widgetLook(settings: Settings, options: CommonOptions, wallpaper: WidgetLook?): WidgetLook {
    val app = if (settings.dynamicColor && wallpaper != null) {
        wallpaper
    } else {
        WidgetLook(ironlogColorScheme(settings.accent, false), ironlogColorScheme(settings.accent, true))
    }
    val (dayIsDark, nightIsDark) = when (options.theme) {
        WidgetTheme.APP -> when (settings.themeMode) {
            ThemeMode.SYSTEM -> false to true
            ThemeMode.LIGHT -> false to false
            ThemeMode.DARK -> true to true
        }
        WidgetTheme.LIGHT -> false to false
        WidgetTheme.DARK -> true to true
        WidgetTheme.WALLPAPER -> false to true
    }
    val neutral = if (options.theme == WidgetTheme.WALLPAPER) wallpaper ?: app else app
    val accent = if (options.accent == WidgetAccent.WALLPAPER) wallpaper ?: app else app
    fun scheme(dark: Boolean) = neutral.of(dark).withAccentOf(accent.of(dark))
    return WidgetLook(scheme(dayIsDark), scheme(nightIsDark))
}

private fun ColorScheme.withAccentOf(other: ColorScheme) = copy(
    primary = other.primary,
    onPrimary = other.onPrimary,
    primaryContainer = other.primaryContainer,
    onPrimaryContainer = other.onPrimaryContainer,
    inversePrimary = other.inversePrimary,
    surfaceTint = other.surfaceTint,
)

/** Makes [look] the colours of everything in [content]. */
@Composable
fun WidgetTheme(look: WidgetLook, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalWidgetLook provides look) {
        GlanceTheme(colors = MaterialColorProviders(light = look.light, dark = look.dark), content = content)
    }
}

/**
 * The colours the widget is drawn in right now, for bitmaps (a figure, a line chart): unlike text,
 * a bitmap cannot follow the day and night colours by itself.
 */
fun WidgetLook.now(context: Context): ColorScheme {
    val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    return of(night)
}

/**
 * The outside of every widget: the launcher's corner radius (24 dp before Android 12), the surface at
 * the chosen opacity, 16 dp padding (less for a one row widget), and a tap that does [onClick].
 */
@Composable
fun WidgetFrame(
    options: CommonOptions,
    onClick: Action?,
    horizontalPad: Dp = WidgetPad,
    verticalPad: Dp = WidgetPad,
    content: @Composable ColumnScope.() -> Unit,
) {
    val look = LocalWidgetLook.current
    val alpha = options.background.alpha
    val fill = ColorProvider(day = look.light.surface.copy(alpha = alpha), night = look.dark.surface.copy(alpha = alpha))
    val ground = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        GlanceModifier.cornerRadius(android.R.dimen.system_app_widget_background_radius).background(fill)
    } else {
        GlanceModifier.background(ImageProvider(R.drawable.widget_background), colorFilter = ColorFilter.tint(fill))
    }
    val tap = onClick?.let { GlanceModifier.clickable(it) } ?: GlanceModifier
    Column(GlanceModifier.fillMaxSize().appWidgetBackground().then(ground).then(tap).padding(horizontal = horizontalPad, vertical = verticalPad), content = content)
}

/** A rounded accent button with its label in sentence case (Glance's Button upper-cases it). */
@Composable
fun PillButton(text: String, onClick: Action, modifier: GlanceModifier = GlanceModifier) {
    val colors = GlanceTheme.colors
    Box(
        modifier
            .background(ImageProvider(R.drawable.widget_pill), colorFilter = ColorFilter.tint(colors.primary))
            .clickable(onClick)
            .padding(horizontal = PillPadH, vertical = PillPadV),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = TextStyle(color = colors.onPrimary, fontSize = BodySize, fontWeight = FontWeight.Medium), maxLines = 1)
    }
}
