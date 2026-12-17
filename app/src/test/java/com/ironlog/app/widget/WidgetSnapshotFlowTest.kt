package com.ironlog.app.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.AppContainer
import com.ironlog.app.data.coach.HttpResponse
import com.ironlog.app.data.coach.HttpTransport
import com.ironlog.app.data.coach.MemoryKeyStore
import com.ironlog.app.data.db.IronlogDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The widget's snapshot follows the database: start, finish. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WidgetSnapshotFlowTest {
    private lateinit var c: AppContainer

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        c = AppContainer(context, IronlogDatabase.inMemory(context), MemoryKeyStore(), HttpTransport { HttpResponse(500, "") })
    }

    @After fun tearDown() = c.database.close()

    @Test fun snapshotsFollowTheDatabase() = runBlocking {
        val flow = widgetSnapshots(c)
        val before = flow.first()
        assertNull(before.runningSince)
        assertNull(before.next)

        val id = c.workouts.startEmpty()
        assertNotNull(flow.first().runningSince)

        c.workouts.finish(id)
        val after = flow.first()
        assertNull(after.runningSince)
        assertEquals(before.week.workouts + 1, after.week.workouts)
    }
}
