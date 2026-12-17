package com.ironlog.app.ui.widgets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.widget.WidgetKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WidgetSettingsTest {
    @get:Rule val rule = createComposeRule()

    private var edited: PlacedWidget? = null

    private fun show(placed: List<PlacedWidget> = emptyList(), canPin: Boolean = true, xiaomi: Boolean = false) = rule.setContent {
        MaterialTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                WidgetSettingsSection(placed, canPin, xiaomi, onEdit = { edited = it }, onAdd = {}, onOpenAppSettings = {})
            }
        }
    }

    @Test fun xiaomiFamily() {
        assertTrue(isXiaomiFamily("Xiaomi", "Xiaomi"))
        assertTrue(isXiaomiFamily("Xiaomi", "Redmi"))
        assertTrue(isXiaomiFamily("Xiaomi", "POCO"))
        assertTrue(isXiaomiFamily("xiaomi", "poco"))
        assertFalse(isXiaomiFamily("Google", "google"))
    }

    @Test fun noteOnlyOnXiaomi() {
        show(xiaomi = true)
        rule.onNodeWithText("Open app settings").assertExists()
    }

    @Test fun noNoteElsewhere() {
        show(xiaomi = false)
        rule.onNodeWithText("Open app settings").assertDoesNotExist()
    }

    @Test fun withoutPinningSaysWhereToLook() {
        show(canPin = false)
        rule.onNodeWithText("Long press the home screen, then Widgets, then Ironlog.").assertExists()
        rule.onAllNodesWithText("Add to home screen").assertCountEquals(0)
    }

    @Test fun pinningOffersEveryKind() {
        show(canPin = true)
        rule.onAllNodesWithText("Add to home screen").assertCountEquals(WidgetKind.entries.size)
    }

    @Test fun placedWidgetsCanBeEdited() {
        val week = PlacedWidget(7, WidgetKind.WEEK, "Like the app, solid")
        show(placed = listOf(week))
        rule.onNodeWithText("Like the app, solid").assertExists()
        rule.onNodeWithText("Edit").performClick()
        assertEquals(week, edited)
    }
}
