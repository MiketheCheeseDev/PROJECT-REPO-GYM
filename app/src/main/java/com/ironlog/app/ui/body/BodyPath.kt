package com.ironlog.app.ui.body

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.abs
import kotlin.math.hypot

/**
 * A small part of SVG path data, enough for the body figure: move, line, horizontal, vertical,
 * cubic and quadratic curves and close, absolute or relative. One parsed shape feeds three uses:
 * drawing in Compose, drawing on an Android canvas (widget bitmaps) and tap tests on polygons.
 */
sealed interface PathCmd {
    data class Move(val x: Float, val y: Float) : PathCmd
    data class Line(val x: Float, val y: Float) : PathCmd
    data class Cubic(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val x: Float, val y: Float) : PathCmd
    data class Quad(val x1: Float, val y1: Float, val x: Float, val y: Float) : PathCmd
    data object Close : PathCmd
}

private val Token = Regex("[A-Za-z]|[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?")

/** Parses path data into absolute commands. Throws [IllegalArgumentException] on anything else. */
fun parsePathData(data: String): List<PathCmd> {
    val tokens = Token.findAll(data).map { it.value }.toList()
    val out = mutableListOf<PathCmd>()
    var i = 0
    var command = ' '
    var x = 0f
    var y = 0f
    var startX = 0f
    var startY = 0f

    fun number(): Float {
        require(i < tokens.size && !tokens[i][0].isLetter()) { "Number expected in path data at token $i" }
        return tokens[i++].toFloat()
    }

    fun hasNumber() = i < tokens.size && !tokens[i][0].isLetter()

    while (i < tokens.size) {
        if (tokens[i][0].isLetter()) {
            command = tokens[i++][0]
        } else {
            require(command != ' ' && command !in "Zz") { "Path data must start with a command" }
        }
        val relative = command.isLowerCase()
        val ox = if (relative) x else 0f
        val oy = if (relative) y else 0f
        when (command.uppercaseChar()) {
            'M' -> {
                x = ox + number(); y = oy + number()
                startX = x; startY = y
                out += PathCmd.Move(x, y)
                // Further pairs after a move are lines.
                command = if (relative) 'l' else 'L'
            }
            'L' -> { x = ox + number(); y = oy + number(); out += PathCmd.Line(x, y) }
            'H' -> { x = ox + number(); out += PathCmd.Line(x, y) }
            'V' -> { y = oy + number(); out += PathCmd.Line(x, y) }
            'C' -> {
                val c = PathCmd.Cubic(ox + number(), oy + number(), ox + number(), oy + number(), ox + number(), oy + number())
                x = c.x; y = c.y; out += c
            }
            'Q' -> {
                val q = PathCmd.Quad(ox + number(), oy + number(), ox + number(), oy + number())
                x = q.x; y = q.y; out += q
            }
            'Z' -> {
                out += PathCmd.Close
                x = startX; y = startY
                require(!hasNumber()) { "Close takes no numbers" }
            }
            else -> throw IllegalArgumentException("Unsupported path command '$command'")
        }
    }
    return out
}

/** The same shape mirrored around the vertical middle of a grid [width] wide. */
fun List<PathCmd>.mirroredX(width: Float = 100f): List<PathCmd> = map {
    when (it) {
        is PathCmd.Move -> PathCmd.Move(width - it.x, it.y)
        is PathCmd.Line -> PathCmd.Line(width - it.x, it.y)
        is PathCmd.Cubic -> PathCmd.Cubic(width - it.x1, it.y1, width - it.x2, it.y2, width - it.x, it.y)
        is PathCmd.Quad -> PathCmd.Quad(width - it.x1, it.y1, width - it.x, it.y)
        PathCmd.Close -> PathCmd.Close
    }
}

fun List<PathCmd>.toComposePath(scale: Float, origin: Offset): Path = Path().also { p ->
    fun px(v: Float) = origin.x + v * scale
    fun py(v: Float) = origin.y + v * scale
    forEach {
        when (it) {
            is PathCmd.Move -> p.moveTo(px(it.x), py(it.y))
            is PathCmd.Line -> p.lineTo(px(it.x), py(it.y))
            is PathCmd.Cubic -> p.cubicTo(px(it.x1), py(it.y1), px(it.x2), py(it.y2), px(it.x), py(it.y))
            is PathCmd.Quad -> p.quadraticTo(px(it.x1), py(it.y1), px(it.x), py(it.y))
            PathCmd.Close -> p.close()
        }
    }
}

fun List<PathCmd>.toAndroidPath(scale: Float, dx: Float, dy: Float): android.graphics.Path = android.graphics.Path().also { p ->
    fun px(v: Float) = dx + v * scale
    fun py(v: Float) = dy + v * scale
    forEach {
        when (it) {
            is PathCmd.Move -> p.moveTo(px(it.x), py(it.y))
            is PathCmd.Line -> p.lineTo(px(it.x), py(it.y))
            is PathCmd.Cubic -> p.cubicTo(px(it.x1), py(it.y1), px(it.x2), py(it.y2), px(it.x), py(it.y))
            is PathCmd.Quad -> p.quadTo(px(it.x1), py(it.y1), px(it.x), py(it.y))
            PathCmd.Close -> p.close()
        }
    }
}

/** One polygon per subpath; curves become [stepsPerCurve] straight pieces. */
fun List<PathCmd>.flatten(stepsPerCurve: Int = 8): List<List<Offset>> {
    val polygons = mutableListOf<List<Offset>>()
    var current = mutableListOf<Offset>()
    fun finish() {
        if (current.size >= 2) polygons += current
        current = mutableListOf()
    }
    forEach { cmd ->
        val from = current.lastOrNull() ?: Offset.Zero
        when (cmd) {
            is PathCmd.Move -> { finish(); current += Offset(cmd.x, cmd.y) }
            is PathCmd.Line -> current += Offset(cmd.x, cmd.y)
            is PathCmd.Cubic -> for (s in 1..stepsPerCurve) {
                val t = s.toFloat() / stepsPerCurve
                val u = 1 - t
                current += Offset(
                    u * u * u * from.x + 3 * u * u * t * cmd.x1 + 3 * u * t * t * cmd.x2 + t * t * t * cmd.x,
                    u * u * u * from.y + 3 * u * u * t * cmd.y1 + 3 * u * t * t * cmd.y2 + t * t * t * cmd.y,
                )
            }
            is PathCmd.Quad -> for (s in 1..stepsPerCurve) {
                val t = s.toFloat() / stepsPerCurve
                val u = 1 - t
                current += Offset(
                    u * u * from.x + 2 * u * t * cmd.x1 + t * t * cmd.x,
                    u * u * from.y + 2 * u * t * cmd.y1 + t * t * cmd.y,
                )
            }
            PathCmd.Close -> finish()
        }
    }
    finish()
    return polygons
}

/** Even odd test over all polygons, so a subpath inside another is a hole. */
fun List<List<Offset>>.containsPoint(x: Float, y: Float): Boolean {
    var inside = false
    forEach { polygon ->
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val a = polygon[i]
            val b = polygon[j]
            if ((a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / (b.y - a.y) + a.x) inside = !inside
            j = i
        }
    }
    return inside
}

/** Distance to the nearest edge; 0 inside. */
fun List<List<Offset>>.distanceTo(x: Float, y: Float): Float {
    if (containsPoint(x, y)) return 0f
    var best = Float.MAX_VALUE
    forEach { polygon ->
        for (i in polygon.indices) {
            val a = polygon[i]
            val b = polygon[(i + 1) % polygon.size]
            best = minOf(best, segmentDistance(x, y, a, b))
        }
    }
    return best
}

private fun segmentDistance(x: Float, y: Float, a: Offset, b: Offset): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val length = dx * dx + dy * dy
    val t = if (abs(length) < 1e-9f) 0f else (((x - a.x) * dx + (y - a.y) * dy) / length).coerceIn(0f, 1f)
    return hypot(x - (a.x + t * dx), y - (a.y + t * dy))
}

/** Area-weighted centre of the first polygon; the mean of its points when the area is zero. */
fun List<Offset>.centroid(): Offset {
    var area = 0f
    var cx = 0f
    var cy = 0f
    for (i in indices) {
        val a = this[i]
        val b = this[(i + 1) % size]
        val cross = a.x * b.y - b.x * a.y
        area += cross
        cx += (a.x + b.x) * cross
        cy += (a.y + b.y) * cross
    }
    if (abs(area) < 1e-6f) return Offset(map { it.x }.average().toFloat(), map { it.y }.average().toFloat())
    return Offset(cx / (3 * area), cy / (3 * area))
}
