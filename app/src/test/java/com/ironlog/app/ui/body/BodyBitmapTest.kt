package com.ironlog.app.ui.body

import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.model.MuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.graphics.Color as ComposeColor

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BodyBitmapTest {
    private val colors = FigureColors(
        body = Color.rgb(0x22, 0x26, 0x2E),
        untrained = Color.rgb(0x2A, 0x2F, 0x38),
        accent = Color.rgb(0xFF, 0x7A, 0x30),
        gap = Color.rgb(0x22, 0x26, 0x2E),
    )

    private fun centroidOf(name: String) =
        partsOf(FigureView.FRONT).first { it.part.name == name }.polygons.first().centroid()

    @Test fun trainedMuscleTakesTheAccent() {
        val bitmap = renderBodyBitmap(mapOf(MuscleGroup.CHEST to 1f), listOf(FigureView.FRONT), 300, 660, colors)
        val layout = FigureLayout(300f, 660f, 1, 0f)
        fun pixel(grid: Offset): Int = layout.toCanvas(0, grid).let { bitmap.getPixel(it.x.toInt(), it.y.toInt()) }

        val full = figureShade(ComposeColor(colors.untrained), ComposeColor(colors.accent), 1f).toArgb()
        assertEquals(full, pixel(centroidOf("chest lower")))
        assertEquals(colors.untrained, pixel(centroidOf("quads middle")))
    }

    @Test fun bothViewsFitSideBySide() {
        val bitmap = renderBodyBitmap(emptyMap(), FigureView.entries, 400, 440, colors)
        val drawn = (0 until bitmap.width).filter { x -> (0 until bitmap.height).any { y -> Color.alpha(bitmap.getPixel(x, y)) != 0 } }
        assertTrue(drawn.isNotEmpty())
        assertTrue(drawn.first() > 0 && drawn.last() < 399)
        assertTrue("the middle column is empty", (0 until bitmap.height).all { y -> Color.alpha(bitmap.getPixel(200, y)) == 0 })
    }
}
