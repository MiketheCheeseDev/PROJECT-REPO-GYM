package com.ironlog.app.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.action.action
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.model.MuscleGroup
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MusclesContentTest {
    private val trained = mapOf(MuscleGroup.CHEST to 1f, MuscleGroup.TRICEPS to 0.6f, MuscleGroup.FRONT_DELTS to 0.4f, MuscleGroup.QUADS to 0.1f)

    private fun show(intensity: Map<MuscleGroup, Float>, size: DpSize, has: List<String> = emptyList(), hasNot: List<String> = emptyList()) =
        runGlanceAppWidgetUnitTest {
            setContext(ApplicationProvider.getApplicationContext())
            setAppWidgetSize(size)
            provideComposable { MusclesContent(intensity, open = action {}) }
            has.forEach { onNode(hasText(it)).assertExists() }
            hasNot.forEach { onNode(hasText(it)).assertDoesNotExist() }
        }

    @Test fun wideShowsTheTopThree() = show(trained, DpSize(320.dp, 160.dp), has = listOf("Chest", "Triceps", "Front delts", "Last 7 days"), hasNot = listOf("Quads"))

    @Test fun squareShowsNoNames() = show(trained, DpSize(150.dp, 150.dp), has = listOf("Last 7 days"), hasNot = listOf("Chest", "Triceps"))

    @Test fun lowWideShowsNamesBesideOneView() = show(trained, DpSize(200.dp, 115.dp), has = listOf("Chest", "Last 7 days"))

    @Test fun nothingTrained() = show(emptyMap(), DpSize(320.dp, 160.dp), has = listOf("No sets in the last 7 days"))
}
