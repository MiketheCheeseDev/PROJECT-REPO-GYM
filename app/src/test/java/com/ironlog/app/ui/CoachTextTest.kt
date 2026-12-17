package com.ironlog.app.ui

import com.ironlog.app.data.coach.CoachError
import com.ironlog.app.ui.coach.CoachLine
import com.ironlog.app.ui.coach.coachErrorText
import com.ironlog.app.ui.coach.coachLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachTextTest {
    @Test fun stripsBoldMarkers() {
        assertEquals(listOf(CoachLine.Text("Bench went up")), coachLines("**Bench** went up"))
    }

    @Test fun detectsBullets() {
        assertEquals(
            listOf(CoachLine.Text("Good week:"), CoachLine.Bullet("Bench +5 kg"), CoachLine.Bullet("Squat steady")),
            coachLines("Good week:\n- Bench +5 kg\n* Squat steady"),
        )
    }

    @Test fun dropsBlankLinesAndHeadingMarks() {
        assertEquals(
            listOf(CoachLine.Text("Summary"), CoachLine.Text("All good.")),
            coachLines("## Summary\n\n\nAll good.\n"),
        )
    }

    @Test fun errorTextNamesTheModel() {
        assertTrue(coachErrorText(CoachError.UnknownModel("x")).contains("\"x\""))
    }

    @Test fun timeoutAndKeyErrorsSayWhatHappened() {
        assertEquals("The answer took too long. Try again.", coachErrorText(CoachError.Timeout))
        assertTrue(coachErrorText(CoachError.KeyNotSaved).contains("couldn't store the key"))
    }
}
