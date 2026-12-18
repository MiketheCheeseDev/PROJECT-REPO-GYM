package com.ironlog.app.ui.workout

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.ui.theme.IronlogTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Like Hevy, the exercise's name in a workout opens its history, charts and records. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ExerciseTitleTest {
    @get:Rule val rule = createComposeRule()

    @Test fun tappingTheNameOpensTheExercise() {
        var opened = 0
        rule.setContent { IronlogTheme(Settings()) { ExerciseTitle("Bench Press (Barbell)", superset = "Superset A", onOpen = { opened++ }) } }
        val node = rule.onNodeWithText("Bench Press (Barbell)", useUnmergedTree = false)
        assertEquals("Show history", node.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
        node.performClick()
        assertEquals(1, opened)
    }
}
