package com.ironlog.app.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.action.action
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.GlanceNodeMatcher
import androidx.glance.testing.unit.MappedNode
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasText
import androidx.glance.text.EmittableText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class StartContentTest {
    private fun show(state: StartState, size: DpSize = DpSize(150.dp, 60.dp), check: WidgetContentTest.Checks.() -> Unit) =
        runGlanceAppWidgetUnitTest {
            setContext(ApplicationProvider.getApplicationContext())
            setAppWidgetSize(size)
            provideComposable {
                val tap = action {}
                StartContent(state, runningTime = state.runningSince?.let { "18:05" }, launch = { tap })
            }
            WidgetContentTest.Checks(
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

    private val routine = StartState(runningSince = null, routine = NextRoutine(1, "Push day heavy"), empty = false, missingChoice = false)

    @Test fun runningShowsSince() = show(routine.copy(runningSince = 1L)) {
        has("Running since"); oneLine("18:05"); hasNot("Push day heavy")
    }

    @Test fun lowRunningIsOneLine() = show(routine.copy(runningSince = 1L), size = DpSize(150.dp, 40.dp)) { oneLine("Running since 18:05") }

    @Test fun routineShowsItsNameOnOneLine() = show(routine) { oneLine("Push day heavy"); has("Start") }

    @Test fun emptyShowsEmptyWorkout() = show(StartState(null, null, empty = true, missingChoice = false)) { has("Empty workout") }

    @Test fun tinyWidgetIsOnlyTheButton() = runGlanceAppWidgetUnitTest {
        setContext(ApplicationProvider.getApplicationContext())
        setAppWidgetSize(DpSize(60.dp, 60.dp))
        provideComposable {
            val tap = action {}
            StartContent(routine, runningTime = null, launch = { tap })
        }
        onNode(hasText("Push day heavy")).assertDoesNotExist()
        onNode(hasContentDescription("Start Push day heavy")).assertExists()
    }

    @Test fun squareWidgetShowsTheName() = show(routine, size = DpSize(110.dp, 110.dp)) { has("Push day heavy"); has("Start") }
}
