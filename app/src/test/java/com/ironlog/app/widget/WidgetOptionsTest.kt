package com.ironlog.app.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetOptionsTest {
    private val loud = CommonOptions(theme = WidgetTheme.LIGHT, background = WidgetBackground.SOFT, accent = WidgetAccent.WALLPAPER)

    /** A sample with values other than the defaults, for each kind. */
    private fun sample(kind: WidgetKind): WidgetOptions = when (kind) {
        WidgetKind.WEEK -> WeekOptions(loud, bottom = WeekBottom.QUICK_START, streak = false)
        WidgetKind.START -> StartOptions(loud, routine = RoutineChoice.Fixed(3))
        WidgetKind.LAST_WORKOUT -> LastWorkoutOptions(loud)
        WidgetKind.MUSCLES -> MuscleOptions(loud, days = 30, views = FigureViews.BACK)
        WidgetKind.MEASUREMENT -> MeasurementOptions(loud, typeId = 4, days = 90)
    }

    @Test fun everyKindRoundTrips() {
        WidgetKind.entries.forEach { kind ->
            val options = sample(kind)
            assertEquals(kind.name, options, decodeOptions(kind, encodeOptions(options)))
        }
    }

    @Test fun missingOrBrokenGivesDefaults() {
        assertEquals(WeekOptions(), decodeOptions(WidgetKind.WEEK, null))
        assertEquals(WeekOptions(), decodeOptions(WidgetKind.WEEK, "{"))
        WidgetKind.entries.forEach { assertEquals(it.defaults(), decodeOptions(it, null)) }
    }

    @Test fun otherKindsOptionsGiveDefaults() {
        assertEquals(WeekOptions(), decodeOptions(WidgetKind.WEEK, encodeOptions(StartOptions(routine = RoutineChoice.Fixed(3)))))
    }

    @Test fun otherOptionsRoundTrip() {
        listOf(
            StartOptions(loud, RoutineChoice.Fixed(7)),
            StartOptions(routine = RoutineChoice.Empty),
            MuscleOptions(loud, days = 30, views = FigureViews.BACK),
            LastWorkoutOptions(loud),
            MeasurementOptions(loud, typeId = 12, days = 90),
        ).forEach { assertEquals(it, decodeAny(encodeOptions(it))) }
    }

    @Test fun noBackgroundBelow60() {
        assertEquals(0.6f, WidgetBackground.entries.minOf { it.alpha })
    }
}
