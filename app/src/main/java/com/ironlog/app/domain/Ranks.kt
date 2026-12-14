package com.ironlog.app.domain

import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.data.model.WeightUnit

/** Which threshold table ranks use. Asked once, changeable. */
enum class RankStandard(val label: String) { MEN("Men"), WOMEN("Women") }

enum class RankLevel(val label: String) {
    BEGINNER("Beginner"),
    NOVICE("Novice"),
    INTERMEDIATE("Intermediate"),
    ADVANCED("Advanced"),
    ELITE("Elite"),
}

/** The ranked lifts, matched to the built-in exercise by [exerciseName]. */
enum class RankLift(val exerciseName: String, val label: String) {
    BENCH("Bench Press (Barbell)", "Bench press"),
    SQUAT("Squat (Barbell)", "Squat"),
    DEADLIFT("Deadlift (Barbell)", "Deadlift"),
    OVERHEAD_PRESS("Overhead Press (Barbell)", "Overhead press"),
}

/**
 * Best estimated 1RM as a multiple of body weight needed to reach Novice, Intermediate, Advanced and
 * Elite. Rough rule-of-thumb numbers chosen for this app, not a published table.
 */
fun thresholds(lift: RankLift, standard: RankStandard): List<Double> = when (standard) {
    RankStandard.MEN -> when (lift) {
        RankLift.BENCH -> listOf(0.75, 1.0, 1.5, 2.0)
        RankLift.SQUAT -> listOf(1.0, 1.5, 2.0, 2.5)
        RankLift.DEADLIFT -> listOf(1.25, 1.75, 2.25, 2.75)
        RankLift.OVERHEAD_PRESS -> listOf(0.5, 0.7, 0.9, 1.15)
    }
    RankStandard.WOMEN -> when (lift) {
        RankLift.BENCH -> listOf(0.5, 0.7, 0.95, 1.25)
        RankLift.SQUAT -> listOf(0.75, 1.1, 1.5, 1.9)
        RankLift.DEADLIFT -> listOf(1.0, 1.35, 1.75, 2.25)
        RankLift.OVERHEAD_PRESS -> listOf(0.35, 0.5, 0.65, 0.85)
    }
}

/**
 * Where a lift stands. [level] is null before the lift is logged. [nextLevel] and [kgToNext] are
 * null at Elite.
 */
data class LiftRank(
    val lift: RankLift,
    val oneRepMaxKg: Double?,
    val level: RankLevel?,
    val nextLevel: RankLevel?,
    val kgToNext: Double?,
)

/** Weight needed for each level from Novice up, at [bodyWeightKg]. */
fun levelWeightsKg(lift: RankLift, bodyWeightKg: Double, standard: RankStandard): List<Double> =
    thresholds(lift, standard).map { it * bodyWeightKg }

fun rankLift(lift: RankLift, oneRepMaxKg: Double?, bodyWeightKg: Double, standard: RankStandard): LiftRank {
    val weights = levelWeightsKg(lift, bodyWeightKg, standard)
    if (oneRepMaxKg == null) return LiftRank(lift, null, null, RankLevel.NOVICE, weights.first())
    // A hair of slack so 60 kg at 0.75 × 80 kg counts as reached despite rounding.
    val passed = weights.count { oneRepMaxKg >= it - Epsilon }
    val level = RankLevel.entries[passed]
    val next = RankLevel.entries.getOrNull(passed + 1)
    return LiftRank(lift, oneRepMaxKg, level, next, next?.let { weights[passed] - oneRepMaxKg })
}

private const val Epsilon = 1e-9

private val BodyWeightUnits = mapOf("kg" to WeightUnit.KG, "kgs" to WeightUnit.KG, "lb" to WeightUnit.LB, "lbs" to WeightUnit.LB)

/** The weight unit of a measurement named "Body weight" (any letter case) in kg or lb, else null. */
fun bodyWeightUnit(type: MeasurementTypeEntity): WeightUnit? =
    if (type.name.trim().equals("body weight", ignoreCase = true)) BodyWeightUnits[type.unit.trim().lowercase()] else null

/** Latest value of a measurement named "Body weight" (any letter case) in kg or lb, in kg. */
fun latestBodyWeightKg(types: List<MeasurementTypeEntity>, values: List<MeasurementEntity>): Double? {
    val units = types.mapNotNull { t -> bodyWeightUnit(t)?.let { t.id to it } }.toMap()
    val latest = values.filter { it.typeId in units }.maxWithOrNull(compareBy({ it.takenAt }, { it.id })) ?: return null
    return unitToKg(latest.value, units.getValue(latest.typeId))
}
