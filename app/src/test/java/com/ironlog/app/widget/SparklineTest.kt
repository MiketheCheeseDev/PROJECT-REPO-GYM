package com.ironlog.app.widget

import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SparklineTest {
    @Test fun oneValueDrawsADot() {
        val bitmap = renderSparkline(listOf(5.0), 100, 40, Color.RED)
        assertTrue("the middle is drawn", Color.alpha(bitmap.getPixel(50, 20)) > 0)
        assertEquals("the edge is not", 0, Color.alpha(bitmap.getPixel(2, 20)))
    }

    @Test fun flatLineStaysInside() {
        val bitmap = renderSparkline(listOf(5.0, 5.0, 5.0), 100, 40, Color.RED)
        val drawnRows = (0 until 40).filter { y -> (0 until 100).any { x -> Color.alpha(bitmap.getPixel(x, y)) > 0 } }
        assertTrue("something is drawn", drawnRows.isNotEmpty())
        assertTrue("only the middle rows: $drawnRows", drawnRows.all { it in 14..26 })
        assertTrue("it runs across", Color.alpha(bitmap.getPixel(10, 20)) > 0 && Color.alpha(bitmap.getPixel(90, 20)) > 0)
    }

    @Test fun risingLineEndsHigh() {
        val bitmap = renderSparkline(listOf(1.0, 3.0, 2.0, 9.0), 100, 40, Color.RED)
        fun rows(columns: IntRange) = (0 until 40).filter { y -> columns.any { x -> Color.alpha(bitmap.getPixel(x, y)) > 0 } }
        assertTrue("starts in the bottom quarter", rows(0..6).isNotEmpty() && rows(0..6).all { it >= 30 })
        assertTrue("ends in the top quarter", rows(93..99).isNotEmpty() && rows(93..99).all { it <= 10 })
    }
}
