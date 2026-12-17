package com.ironlog.app.ui

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.ui.coach.ApiKeyDialog
import com.ironlog.app.ui.coach.BuildRoutineDialog
import com.ironlog.app.ui.coach.ModelPickerDialog
import com.ironlog.app.ui.theme.IronlogTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * The API key dialog. Like [PlateCalculatorDialogTest] it uses the default screen size, because a
 * text field inside a dialog never settles under Robolectric when the test sets one, so the
 * screenshot tour cannot open it.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "xhdpi")
class CoachDialogsTest {
    @get:Rule val rule = createComposeRule()

    private var saved: String? = null
    private var removed = false

    private fun show(hasKey: Boolean) {
        rule.setContent {
            IronlogTheme(Settings()) {
                ApiKeyDialog(hasKey = hasKey, onSave = { saved = it }, onRemove = { removed = true }, onDismiss = {})
            }
        }
    }

    @Test fun saveStaysOffUntilAKeyIsTyped() {
        show(hasKey = false)
        rule.onNodeWithText("Save").assertIsNotEnabled()
        rule.onNodeWithText("API key").performTextInput("my-key")
        rule.onNodeWithText("Save").assertIsEnabled()
        if (System.getProperty("ironlog.screenshots") == "true") {
            val dir = File(System.getProperty("ironlog.screenshotDir") ?: "build/screenshots").apply { mkdirs() }
            rule.waitForIdle()
            val view = ShadowDialog.getLatestDialog().window!!.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            rule.runOnUiThread { view.draw(android.graphics.Canvas(image)) }
            File(dir, "29a-coach-key.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        rule.onNodeWithText("Save").performClick()
        assertEquals("my-key", saved)
    }

    @Test fun removeIsOfferedOnlyWhenAKeyIsSaved() {
        show(hasKey = true)
        rule.onNodeWithText("A key is saved", substring = true).assertExists()
        rule.onNodeWithText("Remove").performClick()
        assertTrue(removed)
    }

    @Test fun noRemoveWithoutAKey() {
        show(hasKey = false)
        rule.onNodeWithText("Remove").assertDoesNotExist()
    }

    /** Build waits for a wish; the empty field shows an example of one. */
    @Test fun buildDialogWaitsForAWish() {
        var wish: String? = null
        rule.setContent { IronlogTheme(Settings()) { BuildRoutineDialog(onBuild = { wish = it }, onDismiss = {}) } }
        rule.onNodeWithText("What should it be?").assertExists()
        rule.onNodeWithText("4 days, upper/lower, 60 minutes, dumbbells only").assertExists()
        rule.onNodeWithText("Build").assertIsNotEnabled()
        if (System.getProperty("ironlog.screenshots") == "true") {
            val dir = File(System.getProperty("ironlog.screenshotDir") ?: "build/screenshots").apply { mkdirs() }
            rule.waitForIdle()
            val view = ShadowDialog.getLatestDialog().window!!.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            rule.runOnUiThread { view.draw(android.graphics.Canvas(image)) }
            File(dir, "34-coach-build.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        rule.onNodeWithText("4 days, upper/lower, 60 minutes, dumbbells only").performTextInput("3 days, full body")
        rule.onNodeWithText("Build").performClick()
        assertEquals("3 days, full body", wish)
    }

    @Test fun modelPickerShowsAnyFailure() {
        rule.setContent {
            IronlogTheme(Settings()) {
                ModelPickerDialog(current = "gemini-x", load = { throw IllegalStateException("boom") }, onPick = {}, onDismiss = {})
            }
        }
        rule.onNodeWithText("Check key").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Something went wrong. boom").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Check key").assertIsEnabled()
    }
}
