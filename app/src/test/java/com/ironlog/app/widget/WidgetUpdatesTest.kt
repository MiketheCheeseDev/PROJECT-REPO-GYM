package com.ironlog.app.widget

import android.content.Context
import androidx.test.core.app.ActivityScenario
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
}
