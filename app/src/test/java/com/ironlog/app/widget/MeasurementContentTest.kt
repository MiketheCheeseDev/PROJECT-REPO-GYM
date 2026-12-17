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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MeasurementContentTest {
    private val state = MeasurementState(
        name = "Body weight", unit = "kg", latest = 79.5, change = -1.5, values = listOf(81.0, 80.2, 79.5), missingChoice = false, typeId = 1,
    )

    private fun show(state: MeasurementState, size: DpSize, has: List<String> = emptyList(), hasNot: List<String> = emptyList(), oneLine: String? = null) =
        runGlanceAppWidgetUnitTest {
            setContext(ApplicationProvider.getApplicationContext())
            setAppWidgetSize(size)
            provideComposable {
                val tap = action {}
                MeasurementContent(state, MeasurementOptions(days = 30), open = { tap }, openApp = tap)
            }
            has.forEach { onNode(hasText(it)).assertExists() }
            hasNot.forEach { onNode(hasText(it)).assertDoesNotExist() }
            oneLine?.let { text ->
                onNode(
                    GlanceNodeMatcher<MappedNode>("one line: $text") { node ->
                        (node.value.emittable as? EmittableText)?.let { it.text.contains(text) && it.maxLines == 1 } == true
                    },
                ).assertExists()
            }
        }

    @Test fun wideShowsValueAndChange() = show(state, DpSize(320.dp, 160.dp), has = listOf("79.5 kg", "-1.5 kg in 30 days"), oneLine = "Body weight")

    @Test fun squareShowsValueAndChange() = show(state, DpSize(150.dp, 150.dp), has = listOf("79.5 kg", "-1.5 kg in 30 days"), oneLine = "Body weight")

    @Test fun lowShowsTheValueOnly() = show(state, DpSize(180.dp, 60.dp), has = listOf("79.5 kg"), hasNot = listOf("in 30 days"))

    @Test fun middleShowsNameOverValue() = show(state, DpSize(150.dp, 90.dp), has = listOf("Body weight", "79.5 kg"), hasNot = listOf("in 30 days"))

    @Test fun noEntriesYet() = show(state.copy(latest = null, change = null, values = emptyList()), DpSize(150.dp, 150.dp), has = listOf("No entries yet"))
}
