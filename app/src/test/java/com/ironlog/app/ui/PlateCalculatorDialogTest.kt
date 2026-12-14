package com.ironlog.app.ui

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.ui.theme.IronlogTheme
import com.ironlog.app.ui.workout.PlateCalculatorDialog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

/**
 * Plate calculator dialog. Uses the default screen size: under Robolectric a text field inside a
 * dialog never settles when the test sets a screen width and height (a plain Material dialog
 * does the same), so this cannot run inside the screenshot tour.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "xhdpi")
class PlateCalculatorDialogTest {
    @get:Rule val rule = createComposeRule()

    private fun show(initial: Double?, settings: Settings = Settings()) {
        rule.setContent {
            CompositionLocalProvider(LocalSettings provides settings) {
                IronlogTheme(settings) { PlateCalculatorDialog(initial = initial, onDismiss = {}) }
            }
        }
    }

    @Test fun exactLoad() {
        show(100.0)
        rule.onNodeWithText("1 × 25   1 × 15 kg").assertExists()
        if (System.getProperty("ironlog.screenshots") == "true") {
            val dir = File(System.getProperty("ironlog.screenshotDir") ?: "build/screenshots").apply { mkdirs() }
            // captureToImage cannot wait for a dialog frame under Robolectric; draw the window instead.
            rule.waitForIdle()
            val view = ShadowDialog.getLatestDialog().window!!.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            rule.runOnUiThread { view.draw(android.graphics.Canvas(image)) }
            File(dir, "02b-plate-calculator.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun closestLowerWeight() {
        show(101.0)
        rule.onNodeWithText("Closest is 100 kg, 1 kg short", substring = true).assertExists()
    }

    @Test fun belowTheBar() {
        show(15.0)
        rule.onNodeWithText("That is less than the bar.").assertExists()
    }

    @Test fun barCanBeChangedForOneLift() {
        show(60.0)
        rule.onNodeWithText("1 × 20 kg").assertExists()
        rule.onNodeWithText("20").performTextReplacement("10")
        rule.onNodeWithText("1 × 25 kg").assertExists()
    }

    @Test fun usesThePoundPlates() {
        show(225.0, Settings(unit = WeightUnit.LB))
        rule.onNodeWithText("2 × 45 lb").assertExists()
    }
}
