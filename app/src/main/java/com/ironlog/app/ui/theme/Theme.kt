package com.ironlog.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ironlog.app.R
import com.ironlog.app.data.model.Accent
import com.ironlog.app.data.model.ThemeMode
import com.ironlog.app.data.settings.Settings

/** Spacing on a 4 dp base. Use these instead of writing dp values in screens. */
object Dimens {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val screen = 16.dp
    val fieldHeight = 36.dp
    val touch = 48.dp
    val iconSmall = 18.dp
    /** Height of a day in the week strip on the workout home. */
    val weekDay = 44.dp
    /** Bottom space so the last list row is not hidden behind a floating button. */
    val fabClearance = 88.dp
}

/** Color for completed sets. Kept apart from the accent so "done" always reads as done. */
private val Success = Color(0xFF22C17E)

private fun onColorFor(color: Color): Color = if (color.luminance() > 0.45f) Color(0xFF111318) else Color.White

private fun darkScheme(accent: Color): ColorScheme {
    val surface = Color(0xFF0F1115)
    return darkColorScheme(
        primary = accent,
        onPrimary = onColorFor(accent),
        primaryContainer = accent.copy(alpha = 0.22f).compositeOver(surface),
        onPrimaryContainer = accent,
        secondary = Color(0xFFB9C0CB),
        onSecondary = Color(0xFF111318),
        secondaryContainer = Color(0xFF2A2F38),
        onSecondaryContainer = Color(0xFFE8EAED),
        tertiary = Success,
        onTertiary = Color(0xFF0B1F15),
        tertiaryContainer = Success.copy(alpha = 0.16f).compositeOver(Color(0xFF1A1D23)),
        onTertiaryContainer = Success,
        background = surface,
        onBackground = Color(0xFFE8EAED),
        surface = surface,
        onSurface = Color(0xFFE8EAED),
        surfaceVariant = Color(0xFF22262E),
        onSurfaceVariant = Color(0xFF9AA0A8),
        surfaceContainerLowest = Color(0xFF0B0C10),
        surfaceContainerLow = Color(0xFF15181D),
        surfaceContainer = Color(0xFF1A1D23),
        surfaceContainerHigh = Color(0xFF22262E),
        surfaceContainerHighest = Color(0xFF2A2F38),
        outline = Color(0xFF3A404A),
        outlineVariant = Color(0xFF2A2F38),
        error = Color(0xFFFF5C6C),
        onError = Color.White,
    )
}

private fun lightScheme(accent: Color): ColorScheme {
    val surface = Color(0xFFF5F6F8)
    return lightColorScheme(
        primary = accent,
        onPrimary = onColorFor(accent),
        primaryContainer = accent.copy(alpha = 0.16f).compositeOver(Color.White),
        onPrimaryContainer = Color(0xFF15171B),
        secondary = Color(0xFF4A515C),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE4E6EA),
        onSecondaryContainer = Color(0xFF15171B),
        tertiary = Color(0xFF14965F),
        onTertiary = Color.White,
        tertiaryContainer = Success.copy(alpha = 0.16f).compositeOver(Color.White),
        onTertiaryContainer = Color(0xFF0E6B44),
        background = surface,
        onBackground = Color(0xFF15171B),
        surface = surface,
        onSurface = Color(0xFF15171B),
        surfaceVariant = Color(0xFFE9EBEE),
        onSurfaceVariant = Color(0xFF5F6570),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFAFAFB),
        surfaceContainer = Color.White,
        surfaceContainerHigh = Color(0xFFEFF0F3),
        surfaceContainerHighest = Color(0xFFE6E8EC),
        outline = Color(0xFFC5C9D0),
        outlineVariant = Color(0xFFE1E3E7),
        error = Color(0xFFD3283B),
        onError = Color.White,
    )
}

/** Barlow for reading: road and rail signage letters, calm at small sizes. */
private val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
)

/** Barlow Condensed for numbers and titles: reads like the figures stamped on a plate. */
private val BarlowCondensed = FontFamily(
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold),
)

/** Tabular figures, so weights line up in columns and timers do not jitter. */
private const val TABULAR = "tnum"

private fun TextStyle.text(weight: FontWeight, spacing: Double) =
    copy(fontFamily = Barlow, fontWeight = weight, letterSpacing = spacing.sp, fontFeatureSettings = TABULAR)

private fun TextStyle.numerals(weight: FontWeight, size: Int, line: Int) = copy(
    fontFamily = BarlowCondensed,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = 0.sp,
    fontFeatureSettings = TABULAR,
)

/**
 * Condensed bold for display and headline (the numbers) and for titleLarge (screen titles in the
 * top bar); Barlow for everything else. Screens pick roles, never sizes.
 */
private val AppTypography = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.numerals(FontWeight.Bold, 60, 64),
        displayMedium = t.displayMedium.numerals(FontWeight.Bold, 52, 56),
        displaySmall = t.displaySmall.numerals(FontWeight.Bold, 40, 44),
        headlineLarge = t.headlineLarge.numerals(FontWeight.Bold, 34, 40),
        headlineMedium = t.headlineMedium.numerals(FontWeight.Bold, 30, 36),
        headlineSmall = t.headlineSmall.numerals(FontWeight.Bold, 24, 30),
        titleLarge = t.titleLarge.numerals(FontWeight.SemiBold, 26, 32),
        titleMedium = t.titleMedium.text(FontWeight.SemiBold, 0.1),
        titleSmall = t.titleSmall.text(FontWeight.SemiBold, 0.1),
        bodyLarge = t.bodyLarge.text(FontWeight.Normal, 0.15),
        bodyMedium = t.bodyMedium.text(FontWeight.Normal, 0.15),
        bodySmall = t.bodySmall.text(FontWeight.Normal, 0.2),
        labelLarge = t.labelLarge.text(FontWeight.SemiBold, 0.2),
        labelMedium = t.labelMedium.text(FontWeight.Medium, 0.3),
        labelSmall = t.labelSmall.text(FontWeight.Medium, 0.3),
    )
}

/** Numbers typed into set rows: condensed and larger than body text, inside the same field height. */
val NumberFieldStyle: TextStyle = TextStyle(
    fontFamily = BarlowCondensed,
    fontWeight = FontWeight.SemiBold,
    fontSize = 20.sp,
    lineHeight = 24.sp,
    fontFeatureSettings = TABULAR,
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

fun Accent.color(): Color = Color(argb)

/** The app's colours for an accent, for places outside Compose's MaterialTheme (the home screen widget). */
internal fun ironlogColorScheme(accent: Accent, dark: Boolean): ColorScheme =
    if (dark) darkScheme(accent.color()) else lightScheme(accent.color())

@Composable
fun isDark(settings: Settings): Boolean = when (settings.themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun IronlogTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = isDark(settings)
    val scheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        dark -> darkScheme(settings.accent.color())
        else -> lightScheme(settings.accent.color())
    }
    MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
}
