package com.ironlog.app.ui.workout

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.domain.RecordKind
import com.ironlog.app.ui.theme.IronlogTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A set that holds a record carries a trophy that TalkBack reads with the records' names. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RecordTrophyTest {
    @get:Rule val rule = createComposeRule()

    @Test fun namesTheRecords() {
        rule.setContent { IronlogTheme(Settings()) { RecordTrophy(listOf(RecordKind.HEAVIEST, RecordKind.ONE_REP_MAX)) } }
        rule.onNodeWithContentDescription("Record: heaviest weight, best est. 1RM").assertExists()
    }

    @Test fun nothingWithoutARecord() {
        rule.setContent { IronlogTheme(Settings()) { RecordTrophy(emptyList()) } }
        assertEquals(0, rule.onAllNodesWithContentDescription("Record", substring = true).fetchSemanticsNodes().size)
    }
}
