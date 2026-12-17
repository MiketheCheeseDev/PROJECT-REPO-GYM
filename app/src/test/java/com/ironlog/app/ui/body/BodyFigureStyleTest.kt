package com.ironlog.app.ui.body

import com.ironlog.app.data.model.MuscleGroup.CHEST
import com.ironlog.app.data.model.MuscleGroup.LATS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyFigureStyleTest {
    @Test fun selectionDimsTheOthers() {
        assertEquals(1f, partAlpha(CHEST, null))
        assertEquals(1f, partAlpha(CHEST, CHEST))
        assertEquals(0.6f, partAlpha(LATS, CHEST))
        assertEquals(0.6f, partAlpha(null, CHEST))
    }

    @Test fun smallFiguresDropTheGaps() {
        assertFalse(detailed(56f))
        assertTrue(detailed(120f))
    }
}
