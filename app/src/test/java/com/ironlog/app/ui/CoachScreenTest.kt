package com.ironlog.app.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.IronlogApp
import com.ironlog.app.TourApp
import com.ironlog.app.data.db.CoachMessageEntity
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.ui.coach.CoachScreen
import com.ironlog.app.ui.theme.IronlogTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The Coach screen against TourApp's canned Gemini answer. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = TourApp::class)
class CoachScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun waitForText(text: String) =
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    /** Leaving the screen while it waits cancels the request: the question must not be stranded. */
    @Test fun unansweredQuestionOffersRetry() {
        val c = ApplicationProvider.getApplicationContext<IronlogApp>().container
        runBlocking {
            c.coach.saveKey("key")
            c.database.coachDao().insert(CoachMessageEntity(role = CoachMessageEntity.USER, text = "Is my squat stuck?", createdAt = 1L))
        }
        rule.setContent { IronlogTheme(Settings()) { CoachScreen(onBack = {}) } }
        waitForText("Is my squat stuck?")
        waitForText("No answer yet")
        rule.onNodeWithText("Retry").performClick()
        waitForText("Solid progress")
    }
}
