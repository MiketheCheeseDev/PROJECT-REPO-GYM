package com.ironlog.app.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.IronlogApp
import com.ironlog.app.TourApp
import com.ironlog.app.data.db.CoachMessageEntity
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.ui.coach.CoachScreen
import com.ironlog.app.ui.theme.IronlogTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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

    private val c get() = ApplicationProvider.getApplicationContext<IronlogApp>().container

    private fun open() {
        runBlocking {
            c.coach.saveKey("key")
            c.settings.setCoachConsent(true)
            c.exercises.ensureSeeded()
        }
        val settings = Settings(coachConsent = true)
        rule.setContent {
            IronlogTheme(settings) { CompositionLocalProvider(LocalSettings provides settings) { CoachScreen(onBack = {}) } }
        }
    }

    private fun build() {
        rule.onNodeWithText("Build me a routine").performClick()
        waitForText("What should it be?")
        rule.onNode(hasSetTextAction() and isFocused()).performTextInput("4 days, upper/lower")
        rule.onNodeWithText("Build").performClick()
        waitForText("Upper A")
    }

    private fun scrollTo(text: String) {
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text, substring = true))
        waitForText(text)
    }

    @Test fun chipOpensBuildDialogAndCardsShow() {
        open()
        build()
        scrollTo("Build a routine: 4 days, upper/lower")
        scrollTo("Bench Press (Barbell)  4 × 8  80 kg")
        scrollTo("Lower A")
    }

    /** A long answer with cards opens at the start of its text, not at the last card. */
    @Test fun answerWithRoutinesOpensAtItsText() {
        open()
        build()
        waitForText("Two upper and two lower days")
    }

    @Test fun menuOffersBuildARoutine() {
        open()
        rule.onNodeWithContentDescription("Coach options").performClick()
        rule.onNodeWithText("Build a routine").performClick()
        waitForText("What should it be?")
    }

    @Test fun saveRoutineBecomesSavedAndCanBeSavedAgainAfterDeleting() {
        open()
        build()
        scrollTo("Save routine")
        rule.onAllNodesWithText("Save routine")[0].performClick()
        waitForText("Saved")
        val saved = runBlocking { c.routines.observeAll().first() }.single { it.routine.name == "Upper A" }
        assertEquals(5, saved.orderedExercises.size)
        runBlocking { c.routines.delete(saved.routine.id) }
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Saved").fetchSemanticsNodes().isEmpty() }
        rule.onAllNodesWithText("Save routine")[0].assertIsEnabled()
    }

    @Test fun bubblesSayWhoWrote() {
        runBlocking {
            c.database.coachDao().insert(CoachMessageEntity(role = CoachMessageEntity.USER, text = "Hi there", createdAt = 1L))
            c.database.coachDao().insert(CoachMessageEntity(role = CoachMessageEntity.MODEL, text = "Hello back", createdAt = 2L))
        }
        open()
        rule.waitUntil(10_000) { rule.onAllNodes(hasContentDescription("Coach: Hello back")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasContentDescription("You: Hi there")).assertExists()
    }
}
