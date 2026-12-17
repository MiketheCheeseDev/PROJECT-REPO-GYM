package com.ironlog.app.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.action.action
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.GlanceNodeMatcher
import androidx.glance.testing.unit.MappedNode
import androidx.glance.testing.unit.hasText
import androidx.glance.text.EmittableText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.domain.thisWeek
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WidgetContentTest {
    private val monday = LocalDate.of(2026, 12, 14)
    private val week = thisWeek(
        listOf(monday, monday.plusDays(2), monday.plusDays(4)).map { it.atTime(7, 0).toInstant(ZoneOffset.UTC).toEpochMilli() },
        today = monday.plusDays(5), zone = ZoneOffset.UTC,
    )

    private fun snapshot(goal: Int? = null, running: Long? = null, next: NextRoutine? = NextRoutine(1, "Push day"), streak: Int = 0) =
        WidgetSnapshot(week, goal, running, next, streak)

    private fun show(
        snapshot: WidgetSnapshot,
        size: DpSize = DpSize(300.dp, 150.dp),
        options: WeekOptions = WeekOptions(),
        check: Checks.() -> Unit,
    ) =
        runGlanceAppWidgetUnitTest {
            setContext(ApplicationProvider.getApplicationContext())
            setAppWidgetSize(size)
            provideComposable {
                val tap = action {}
                WidgetContent(snapshot, runningTime = snapshot.runningSince?.let { "18:05" }, launch = { tap }, open = tap, options = options)
            }
            Checks(
                has = { onNode(hasText(it)).assertExists() },
                hasNot = { onNode(hasText(it)).assertDoesNotExist() },
                oneLine = { text ->
                    onNode(
                        GlanceNodeMatcher<MappedNode>("one line: $text") { node ->
                            (node.value.emittable as? EmittableText)?.let { it.text.contains(text) && it.maxLines == 1 } == true
                        },
                    ).assertExists()
                },
            ).check()
        }

    class Checks(val has: (String) -> Unit, val hasNot: (String) -> Unit, val oneLine: (String) -> Unit)

    @Test fun showsGoalCountAndNextRoutine() = show(snapshot(goal = 4)) {
        has("This week"); has("3 of 4"); has("Next: Push day"); has("Start"); has("M")
    }

    @Test fun showsCountWithoutGoal() = show(snapshot()) { has("3 workouts") }

    @Test fun runningWorkoutOffersOpen() = show(snapshot(running = 1L)) {
        has("Workout running since 18:05"); has("Open"); hasNot("Start")
    }

    @Test fun noRoutinesOffersQuickStart() = show(snapshot(next = null)) {
        has("Quick start"); hasNot("Start")
    }

    @Test fun shortWidgetDropsDayLetters() = show(snapshot(), size = DpSize(300.dp, 110.dp)) {
        hasNot("M"); has("Start")
    }

    @Test fun oldWidgetLooksAsBefore() = show(snapshot(next = NextRoutine(2, "Pull day")), options = WeekOptions()) {
        has("This week"); has("Next: Pull day"); has("Start")
    }

    @Test fun bottomRowCanBeHidden() = show(snapshot(), options = WeekOptions(bottom = WeekBottom.NOTHING)) {
        hasNot("Start"); hasNot("Quick start"); hasNot("Next:")
    }

    @Test fun bottomRowCanAlwaysQuickStart() = show(snapshot(), options = WeekOptions(bottom = WeekBottom.QUICK_START)) {
        has("Quick start"); hasNot("Next:")
    }

    @Test fun streakShows() = show(snapshot(goal = 4, streak = 3)) { has("3 weeks in a row") }

    @Test fun noStreakNoLine() = show(snapshot(goal = 4, streak = 0)) { hasNot("in a row") }

    @Test fun streakCanBeHidden() = show(snapshot(goal = 4, streak = 3), options = WeekOptions(streak = false)) { hasNot("in a row") }

    @Test fun routineNameIsOneLine() = show(snapshot(next = NextRoutine(2, "Pull day"))) { oneLine("Pull day") }

    @Test fun lowWidgetShowsTheCountAndDays() = show(snapshot(goal = 4), size = DpSize(180.dp, 60.dp)) {
        has("3 of 4"); hasNot("Start"); hasNot("This week")
    }
}
