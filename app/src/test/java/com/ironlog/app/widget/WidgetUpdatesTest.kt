package com.ironlog.app.widget

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.ironlog.app.IronlogApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import android.os.Looper

/** HyperOS can stop the hourly update; opening the app redraws every widget kind. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WidgetUpdatesTest {
    private val original = widgetRedraw

    @After fun restore() {
        widgetRedraw = original
    }

    @Test fun openingTheAppRedrawsEveryKind() {
        val redrawn = mutableSetOf<WidgetKind>()
        widgetRedraw = { _: Context, kind: WidgetKind -> redrawn += kind }
        ActivityScenario.launch(MainActivity::class.java).use {
            redrawn.clear()
            it.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            it.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(WidgetKind.entries.toSet(), redrawn)
        }
    }

    @Test fun loggingAMeasurementRedraws() {
        val c = ApplicationProvider.getApplicationContext<IronlogApp>().container
        val redrawn = mutableSetOf<WidgetKind>()
        widgetRedraw = { _: Context, kind: WidgetKind -> redrawn += kind }
        runBlocking { c.body.addTypes(listOf("Body weight" to "kg")) }
        val type = runBlocking { c.body.observeTypes().first() }.first().id
        settle()
        redrawn.clear()
        runBlocking { c.body.log(mapOf(type to 80.0), takenAt = 1_000L) }
        settle()
        assertTrue("redrawn: $redrawn", WidgetKind.MEASUREMENT in redrawn)
    }

    @Test fun editingAFinishedWorkoutRedraws() {
        val c = ApplicationProvider.getApplicationContext<IronlogApp>().container
        val redrawn = mutableSetOf<WidgetKind>()
        widgetRedraw = { _: Context, kind: WidgetKind -> redrawn += kind }
        val id = runBlocking { c.workouts.startEmpty().also { c.workouts.finish(it) } }
        settle()
        redrawn.clear()
        runBlocking { c.workouts.setWorkoutName(id, "Push day") }
        settle()
        assertTrue("redrawn: $redrawn", WidgetKind.LAST_WORKOUT in redrawn)
    }

    @Test fun changingTheUnitRedraws() {
        val c = ApplicationProvider.getApplicationContext<IronlogApp>().container
        val redrawn = mutableSetOf<WidgetKind>()
        widgetRedraw = { _: Context, kind: WidgetKind -> redrawn += kind }
        runBlocking { c.settings.setUnit(com.ironlog.app.data.model.WeightUnit.KG) }
        settle()
        settle()
        redrawn.clear()
        runBlocking { c.settings.setUnit(com.ironlog.app.data.model.WeightUnit.LB) }
        settle()
        assertTrue("redrawn: $redrawn", WidgetKind.MEASUREMENT in redrawn)
    }

    /** Lets Room's queries and the collectors on the main thread run. */
    private fun settle() = repeat(40) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(25)
    }
}
