package com.ironlog.app.ui.body

import androidx.compose.ui.geometry.Offset
import com.ironlog.app.data.model.MuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyAtlasTest {
    private fun silhouette(view: FigureView) = parsePathData(BodySilhouettes.getValue(view)).flatten()

    @Test fun everyTrackedMuscleHasParts() {
        val tracked = MuscleGroup.entries - MuscleGroup.FULL_BODY - MuscleGroup.CARDIO - MuscleGroup.OTHER
        val withParts = BodyParts.mapNotNull { it.muscle }.toSet()
        assertEquals(tracked.toSet(), withParts)
        tracked.forEach { muscle ->
            assertTrue("$muscle has no part in its preferred view", partsOf(preferredView(muscle)).any { it.part.muscle == muscle })
        }
    }

    @Test fun partsStayInsideTheGrid() {
        FigureView.entries.forEach { view ->
            (partsOf(view).flatMap { it.polygons } + silhouette(view)).flatten().forEach { p ->
                assertTrue("$view point $p is off the grid", p.x in 0f..100f && p.y in 0f..220f)
            }
        }
    }

    @Test fun musclesDoNotOverlap() {
        FigureView.entries.forEach { view ->
            val parts = partsOf(view)
            for (row in 0 until 440) for (col in 0 until 200) {
                val x = col * 0.5f + 0.25f
                val y = row * 0.5f + 0.25f
                val hits = parts.filter { it.polygons.containsPoint(x, y) }
                assertTrue("$view ($x, $y) lies in ${hits.map { it.part.name }}", hits.size <= 1)
            }
        }
    }

    @Test fun musclesLieOnTheBody() {
        FigureView.entries.forEach { view ->
            val body = silhouette(view)
            partsOf(view).forEach { shaped ->
                val c = shaped.polygons.first().centroid()
                assertTrue("$view ${shaped.part.name} lies off the body", body.containsPoint(c.x, c.y))
            }
        }
    }

    @Test fun everyMusclePartIsTappable() {
        FigureView.entries.forEach { view ->
            partsOf(view).filter { it.part.muscle != null }.forEach { shaped ->
                val c = shaped.polygons.first().centroid()
                assertEquals("$view ${shaped.part.name}", shaped.part.muscle, atlasMuscleAt(view, c.x, c.y))
            }
        }
    }

    @Test fun neutralPartsPickNothing() {
        FigureView.entries.forEach { view ->
            val ends = partsOf(view).filter { it.part.name == "hand" || it.part.name == "foot" }
            assertEquals(4, ends.size)
            ends.forEach { shaped ->
                val c = shaped.polygons.first().centroid()
                assertNull("$view ${shaped.part.name}", atlasMuscleAt(view, c.x, c.y))
            }
        }
    }

    @Test fun tapsBetweenMusclesPickTheNearest() {
        val parts = partsOf(FigureView.FRONT)
        val outer = parts.first { it.part.name == "quads outer" }
        val middle = parts.first { it.part.name == "quads middle" }
        // Walk from one centre to the other and find where one part ends: the drawn gap is there.
        val a = outer.polygons.first().centroid()
        val b = middle.polygons.first().centroid()
        var lo = 0f
        var hi = 1f
        repeat(40) {
            val mid = (lo + hi) / 2
            val p = a + (b - a) * mid
            if (outer.polygons.containsPoint(p.x, p.y)) lo = mid else hi = mid
        }
        val gap = a + (b - a) * lo
        assertEquals(MuscleGroup.QUADS, atlasMuscleAt(FigureView.FRONT, gap.x, gap.y))
        assertEquals(MuscleGroup.QUADS, atlasMuscleAt(FigureView.FRONT, gap.x + 0.4f, gap.y))
        assertEquals(MuscleGroup.QUADS, atlasMuscleAt(FigureView.FRONT, gap.x - 0.4f, gap.y))

        // Beside the head, 10 units off the body.
        val head = Offset(59.6f + 10f, 15f)
        assertTrue(silhouette(FigureView.FRONT).distanceTo(head.x, head.y) >= 10f)
        assertNull(atlasMuscleAt(FigureView.FRONT, head.x, head.y))
    }

    @Test fun moreDetailThanBefore() {
        val front = partsOf(FigureView.FRONT).count { it.part.muscle != null }
        val back = partsOf(FigureView.BACK).count { it.part.muscle != null }
        assertTrue("front has $front muscle parts", front >= 30)
        assertTrue("back has $back muscle parts", back >= 26)
    }
}
