package com.ironlog.app.ui

import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.ui.body.FigureMuscles
import com.ironlog.app.ui.body.FigureView
import com.ironlog.app.ui.body.muscleAt
import com.ironlog.app.ui.body.preferredView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyFigureTest {
    private val notOnTheBody = setOf(MuscleGroup.FULL_BODY, MuscleGroup.CARDIO, MuscleGroup.OTHER)

    @Test fun everyBodyMuscleHasARegion() {
        val missing = MuscleGroup.entries.filter { it !in notOnTheBody && it !in FigureMuscles }
        assertEquals(emptyList<MuscleGroup>(), missing)
        assertTrue(notOnTheBody.none { it in FigureMuscles })
    }

    @Test fun hitTestFindsMuscles() {
        assertEquals(MuscleGroup.CHEST, muscleAt(FigureView.FRONT, 42f, 47f))
        assertEquals(MuscleGroup.CHEST, muscleAt(FigureView.FRONT, 58f, 47f)) // mirrored side
        assertEquals(MuscleGroup.LATS, muscleAt(FigureView.BACK, 40f, 60f))
        assertEquals(null, muscleAt(FigureView.FRONT, 50f, 12f)) // head
        assertEquals(null, muscleAt(FigureView.FRONT, 5f, 200f)) // beside the figure
    }

    @Test fun everyRegionCanBeHit() {
        // Each muscle's region must be reachable by a tap somewhere, in the view that shows it best.
        FigureMuscles.forEach { muscle ->
            val view = preferredView(muscle)
            val hit = (0..100).any { x -> (0..220).any { y -> muscleAt(view, x.toFloat(), y.toFloat()) == muscle } }
            assertTrue("$muscle cannot be tapped in $view", hit)
        }
    }
}
