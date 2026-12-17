package com.ironlog.app.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.action.action
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.model.WeightUnit
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class LastWorkoutContentTest {
    private val day = 86_400_000L
    private val last = LastWorkout(id = 7, name = "Push day", endedAt = 10 * day, durationMs = 56 * 60_000L, sets = 15, volumeKg = 1500.0, records = 1)

    private fun show(last: LastWorkout?, size: DpSize = DpSize(250.dp, 110.dp), texts: List<String>, missing: List<String> = emptyList()) =
        runGlanceAppWidgetUnitTest {
            setContext(ApplicationProvider.getApplicationContext())
            setAppWidgetSize(size)
            provideComposable {
                val tap = action {}
                LastWorkoutContent(last, WeightUnit.KG, now = 11 * day, open = { tap }, openApp = tap)
            }
            texts.forEach { onNode(hasText(it)).assertExists() }
            missing.forEach { onNode(hasText(it)).assertDoesNotExist() }
        }

    @Test fun showsTheNumbers() = show(last, texts = listOf("Push day", "Yesterday", "56min", "15 sets", "1,500 kg", "1 record"))

    @Test fun smallShowsTheNumbers() = show(last, DpSize(110.dp, 110.dp), listOf("Push day", "56min", "1,500 kg", "1 record"))

    @Test fun noRecordsNoLine() = show(last.copy(records = 0), texts = listOf("Push day"), missing = listOf("record"))

    @Test fun manyRecords() = show(last.copy(records = 3), texts = listOf("3 records"))

    @Test fun noWorkoutsYet() = show(null, texts = listOf("No workouts yet"))
}
