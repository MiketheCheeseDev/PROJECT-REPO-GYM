package com.ironlog.app.ui.body

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.TourApp
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.ui.theme.IronlogTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The "+" button never sits on top of the "Add measurements" button, wherever the list is scrolled. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = TourApp::class, qualifiers = "w411dp-h914dp-xxhdpi")
class BodyFabTest {
    @get:Rule val rule = createComposeRule()
    private val c get() = ApplicationProvider.getApplicationContext<TourApp>().container

    @Test fun addMeasurementsStaysClearOfThePlusButton() {
        runBlocking { c.body.addTypes(listOf("Body weight" to "kg", "Waist" to "cm", "Chest" to "cm", "Left arm" to "cm")) }
        rule.setContent {
            IronlogTheme(Settings()) {
                BodyScreen(onOpenMeasurement = {}, onLogMeasurements = {}, onAddMeasurementTypes = {}, onOpenPhoto = {}, onCompare = { _, _ -> })
            }
        }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Chest").fetchSemanticsNodes().isNotEmpty() }
        val add = rule.onNode(hasText("Add measurements") and hasClickAction())
        add.performScrollTo()
        rule.waitForIdle()
        val button = add.fetchSemanticsNode().boundsInRoot
        val fab = rule.onNodeWithContentDescription("Log measurements").fetchSemanticsNode().boundsInRoot
        // The list scrolls under the + button, so the button must stay out of its column at any scroll position.
        assertTrue("button $button reaches under the + button $fab", button.right <= fab.left)
    }
}
