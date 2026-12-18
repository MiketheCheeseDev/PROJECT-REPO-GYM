package com.ironlog.app.timer

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.TourApp
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.widget.LAUNCH_EXTRA
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** While a workout runs, a quiet notification counts its time and leads back to it, like Hevy's live activity. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = TourApp::class)
class WorkoutNotificationTest {
    private val app get() = ApplicationProvider.getApplicationContext<TourApp>()
    private val manager get() = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun running(): Notification? = shadowOf(manager).allNotifications.firstOrNull {
        it.channelId == WorkoutNotification.CHANNEL
    }

    private fun idleUntil(condition: () -> Boolean) {
        repeat(300) {
            ShadowLooper.idleMainLooper()
            if (condition()) return
            Thread.sleep(10)
        }
        error("timed out")
    }

    @Test fun showsWhileAWorkoutRunsAndGoesWhenItEnds() {
        val c = app.container
        val id = runBlocking { c.workouts.startEmpty() }
        idleUntil { running() != null }
        val n = running()!!
        val workout = runBlocking { c.workouts.getFull(id)!!.workout }
        assertEquals(workout.name, n.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Workout running", n.extras.getString(Notification.EXTRA_TEXT))
        assertTrue("counts up", n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals(workout.startedAt, n.`when`)
        assertTrue("ongoing", n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals("open", shadowOf(n.contentIntent).savedIntent.getStringExtra(LAUNCH_EXTRA))

        runBlocking { c.workouts.finish(id) }
        idleUntil { running() == null }
        assertNull(running())
    }

    @Test fun allowingNotificationsShowsTheRunningWorkoutAtOnce() {
        val legs = WorkoutEntity(id = 7, name = "Legs", startedAt = 1_000L)
        WorkoutNotification.onAllowed(app, legs.copy(endedAt = 2_000L))
        assertNull("a finished workout has no notification", running())
        WorkoutNotification.onAllowed(app, legs)
        assertEquals("Legs", running()!!.extras.getString(Notification.EXTRA_TITLE))
    }
}
