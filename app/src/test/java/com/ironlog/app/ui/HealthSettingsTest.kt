package com.ironlog.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.TourApp
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.health.HealthAccess
import com.ironlog.app.health.HealthStatus
import com.ironlog.app.ui.health.HealthSettingsSection
import com.ironlog.app.ui.theme.IronlogTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The Health Connect section of Settings against TourApp's Health Connect in memory. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = TourApp::class)
class HealthSettingsTest {
    @get:Rule val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<TourApp>()
    private val fake get() = app.healthFake
    private val c get() = app.container

    private fun show() = rule.setContent {
        IronlogTheme(Settings()) {
            val snackbar = remember { SnackbarHostState() }
            Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
                Column(Modifier.padding(padding)) { HealthSettingsSection(Modifier, snackbar) }
            }
        }
    }

    private fun waitForText(text: String) =
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun finishedWorkout() = runBlocking {
        c.database.workoutDao().insertWorkout(WorkoutEntity(name = "Push day", startedAt = 1_000, endedAt = 3_600_000))
    }

    private fun enabled() = runBlocking { c.health.state.first().enabled }

    @Test fun notInstalledOffersPlayStore() {
        fake.status = HealthStatus.NOT_INSTALLED
        show()
        rule.onNodeWithText("Sync with Health Connect").performClick()
        waitForText("Get Health Connect")
        assertEquals(false, enabled())
    }

    @Test fun switchingOnAsksAndSyncs() {
        finishedWorkout()
        show()
        rule.onNodeWithText("Sync with Health Connect").performClick()
        waitForText("Sent 1 workout")
        waitForText("Last synced")
        assertEquals(true, enabled())
        assertEquals(1, fake.sessions.size)
    }

    @Test fun nothingAllowedKeepsItOff() {
        fake.allowed = emptySet()
        show()
        rule.onNodeWithText("Sync with Health Connect").performClick()
        waitForText("Nothing was allowed, so sync stays off.")
        assertEquals(false, enabled())
    }

    @Test fun missingAccessOffersAllowMore() {
        fake.allowed = setOf(HealthAccess.WRITE_EXERCISE)
        runBlocking { c.health.setEnabled(true) }
        show()
        waitForText("Sends workouts. Not allowed:")
        waitForText("Allow more")
    }

    @Test fun syncNowShowsWhatHappened() {
        runBlocking { c.health.setEnabled(true) }
        show()
        waitForText("Not synced yet")
        finishedWorkout()
        rule.onNodeWithText("Sync now").performClick()
        waitForText("Sent 1 workout")
    }
}
