package com.ironlog.app.ui.widgets

import androidx.compose.material3.MaterialTheme
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.widget.MeasurementOptions
import com.ironlog.app.widget.NextRoutine
import com.ironlog.app.widget.RoutineChoice
import com.ironlog.app.widget.StartOptions
import com.ironlog.app.widget.WeekOptions
import com.ironlog.app.widget.WidgetBackground
import com.ironlog.app.widget.WidgetOptions
import android.graphics.Bitmap
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.ui.theme.IronlogTheme
import org.junit.Assume.assumeTrue
import org.robolectric.annotation.GraphicsMode
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WidgetOptionsScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val routines = listOf(NextRoutine(1, "Push"), NextRoutine(2, "Pull"))
    private val types = listOf(MeasurementTypeEntity(id = 5, name = "Waist", unit = "cm"))
    private var saved: WidgetOptions? = null

    private fun show(options: WidgetOptions, wallpaper: Boolean = true) = rule.setContent {
        MaterialTheme {
            WidgetOptionsScreen(
                title = "Widget",
                options = options,
                routines = routines,
                measurements = types,
                onSave = { saved = it },
                onCancel = {},
                wallpaperAvailable = wallpaper,
            )
        }
    }

    private fun click(text: String) = rule.onNodeWithText(text).performScrollTo().performClick()

    @Test fun pickingABackgroundSavesIt() {
        show(WeekOptions())
        click("60 %")
        rule.onNodeWithText("Save").performClick()
        assertEquals(WidgetBackground.SOFT, (saved as WeekOptions).common.background)
    }

    @Test fun startOffersRoutines() {
        show(StartOptions())
        listOf("Next in order", "Empty workout", "Push", "Pull").forEach { rule.onNodeWithText(it).assertExists() }
        click("Pull")
        rule.onNodeWithText("Save").performClick()
        assertEquals(RoutineChoice.Fixed(2), (saved as StartOptions).routine)
    }

    @Test fun deletedRoutineIsExplained() {
        show(StartOptions(routine = RoutineChoice.Fixed(99)))
        rule.onNodeWithText("The chosen routine was deleted. The widget starts the next routine.").assertExists()
    }

    @Test fun deletedMeasurementIsExplained() {
        show(MeasurementOptions(typeId = 99))
        rule.onNodeWithText("The chosen measurement was deleted. The widget shows body weight.").assertExists()
    }

    @Test fun wallpaperOnlyFrom12() {
        show(WeekOptions(), wallpaper = false)
        rule.onNodeWithText("Wallpaper colours").assertDoesNotExist()
    }

    @Test fun wallpaperOfferedFrom12() {
        show(WeekOptions(), wallpaper = true)
        rule.onNodeWithText("Wallpaper colours").assertExists()
    }

    @Test fun missingChoiceOnlyWhenGone() {
        assertNull(missingChoiceText(StartOptions(routine = RoutineChoice.Fixed(2)), routines, types))
        assertNull(missingChoiceText(MeasurementOptions(typeId = 5), routines, types))
        assertNull(missingChoiceText(MeasurementOptions(typeId = null), routines, types))
        assertEquals(
            "The chosen measurement was deleted. The widget shows body weight.",
            missingChoiceText(MeasurementOptions(typeId = 6), routines, types),
        )
    }

    /** Picture 09h for the screenshot tour: the This week widget's options in the app's dark theme. */
    @Config(qualifiers = "w400dp-h860dp-xhdpi")
    @Test fun picture() {
        assumeTrue(System.getProperty("ironlog.screenshots") == "true")
        rule.setContent {
            IronlogTheme(Settings()) {
                WidgetOptionsScreen("This week", WeekOptions(), routines, types, onSave = {}, onCancel = {}, wallpaperAvailable = true)
            }
        }
        rule.waitForIdle()
        val dir = File(System.getProperty("ironlog.screenshotDir") ?: "build/screenshots").apply { mkdirs() }
        val view = rule.activity.window.decorView
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(android.graphics.Canvas(image)) }
        File(dir, "09h-widget-options.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
