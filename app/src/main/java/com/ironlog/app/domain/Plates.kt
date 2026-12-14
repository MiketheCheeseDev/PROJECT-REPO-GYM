package com.ironlog.app.domain

import kotlin.math.roundToLong

/**
 * Plates for each side of the bar, biggest first. [total] is what the bar then weighs; [short] is
 * how much is missing to the target (0 when exact, negative when the target is below the bar).
 */
data class PlateLoad(val perSide: List<Double>, val total: Double, val short: Double) {
    val exact: Boolean get() = kotlin.math.abs(short) < 1e-6
}

/**
 * Loads [target] onto a bar of [bar] with any number of each plate size in [plates] (all in the
 * same unit). When the target cannot be made exactly, the result is the closest lower weight.
 */
fun loadPlates(target: Double, bar: Double, plates: List<Double>): PlateLoad {
    if (target < bar - 1e-9) return PlateLoad(emptyList(), bar, target - bar)
    // Work in thousandths so 1.25 + 1.25 never turns into 2.4999.
    fun milli(v: Double) = (v * 1000).roundToLong()
    var remaining = milli((target - bar) / 2)
    val perSide = mutableListOf<Double>()
    plates.filter { it > 0 }.distinct().sortedDescending().forEach { plate ->
        val p = milli(plate)
        while (remaining >= p) {
            perSide += plate
            remaining -= p
        }
    }
    val total = bar + 2 * perSide.sum()
    return PlateLoad(perSide, total, target - total)
}
