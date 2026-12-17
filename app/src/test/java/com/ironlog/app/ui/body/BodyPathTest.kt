package com.ironlog.app.ui.body

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyPathTest {
    @Test fun relativeCommandsBecomeAbsolute() {
        assertEquals(
            listOf(PathCmd.Move(10f, 10f), PathCmd.Line(15f, 10f), PathCmd.Line(15f, 15f), PathCmd.Line(10f, 15f), PathCmd.Close),
            parsePathData("m10 10 l5 0 v5 h-5 z"),
        )
    }

    @Test fun commasAndNegativeNumbersParse() {
        assertEquals(
            listOf(PathCmd.Move(1.5f, -2f), PathCmd.Quad(3f, 4f, -5f, 6f)),
            parsePathData("M1.5,-2Q3,4-5,6"),
        )
    }

    @Test fun curvesFlattenThroughTheirEnds() {
        val polygon = parsePathData("M0 0 C10 0 10 10 0 10 Z").flatten(4).single()
        assertEquals(5, polygon.size)
        assertEquals(Offset(0f, 0f), polygon.first())
        assertEquals(Offset(0f, 10f), polygon.last())
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownCommandThrows() {
        parsePathData("M0 0 A1 1 0 0 1 2 2")
    }

    @Test fun holesUseEvenOdd() {
        val shape = parsePathData("M0 0 H10 V10 H0 Z M3 3 H7 V7 H3 Z").flatten()
        assertTrue(shape.containsPoint(1f, 1f))
        assertFalse(shape.containsPoint(5f, 5f))
    }

    @Test fun distanceIsZeroInsideAndToTheEdgeOutside() {
        val square = parsePathData("M0 0 H10 V10 H0 Z").flatten()
        assertEquals(0f, square.distanceTo(5f, 5f))
        assertEquals(3f, square.distanceTo(13f, 5f), 1e-4f)
    }

    @Test fun mirrorFlipsX() {
        assertEquals(listOf(PathCmd.Move(90f, 0f), PathCmd.Line(80f, 5f)), parsePathData("M10 0 L20 5").mirroredX())
    }
}
