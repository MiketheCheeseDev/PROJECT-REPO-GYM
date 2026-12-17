package com.ironlog.app.ui.body

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Pictures of the bare atlas, each muscle in its own hue, to check the shapes by eye. Run with the
 * screenshot tour: -Pscreenshots.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BodyAtlasPictureTest {
    private val outDir = File(System.getProperty("ironlog.screenshotDir") ?: "build/screenshots")

    @Before fun checkEnabled() = assumeTrue(System.getProperty("ironlog.screenshots") == "true")

    @Test fun frontView() = write("50-figure-front", listOf(FigureView.FRONT), scale = 6f)

    @Test fun backView() = write("51-figure-back", listOf(FigureView.BACK), scale = 6f)

    // 56 dp tall on the owner's phone (about 446 ppi, so 2.75 px per dp).
    @Test fun bothViewsSmall() = write("52-figure-small", FigureView.entries, scale = 56f * 2.75f / 220f)

    private fun write(name: String, views: List<FigureView>, scale: Float) {
        val margin = (8 * scale).toInt().coerceAtLeast(8)
        val width = (views.size * 100 * scale).toInt() + 2 * margin
        val height = (220 * scale).toInt() + 2 * margin
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        views.forEachIndexed { i, view -> drawView(canvas, view, scale, margin + i * 100 * scale, margin.toFloat()) }
        outDir.mkdirs()
        File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun drawView(canvas: Canvas, view: FigureView, scale: Float, dx: Float, dy: Float) {
        val body = silhouetteOf(view).toAndroidPath(scale, dx, dy)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = BODY
            strokeJoin = Paint.Join.ROUND
        }
        fill.color = BODY
        canvas.drawPath(body, fill)
        canvas.save()
        canvas.clipPath(body)
        val parts = partsOf(view)
        parts.forEach { shaped ->
            fill.color = shaped.part.muscle?.let { Color.HSVToColor(floatArrayOf(it.ordinal * 360f / 18f, 0.55f, 0.92f)) } ?: NEUTRAL
            canvas.drawPath(shaped.cmds.toAndroidPath(scale, dx, dy), fill)
        }
        edge.strokeWidth = 0.8f * scale
        parts.forEach { canvas.drawPath(it.cmds.toAndroidPath(scale, dx, dy), edge) }
        edge.strokeWidth = 1.6f * scale
        canvas.drawPath(body, edge)
        canvas.restore()
    }

    private companion object {
        val BODY = Color.rgb(0xDD, 0xDD, 0xE2)
        val NEUTRAL = Color.rgb(0xB8, 0xB8, 0xC2)
    }
}
