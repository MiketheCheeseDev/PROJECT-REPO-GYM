package com.ironlog.app.domain

import com.ironlog.app.data.model.GoalKind
import com.ironlog.app.data.model.WeightUnit

/** A record value (kg, reps or seconds, by [kind]) as shown to the user. */
fun formatRecordValue(kind: RecordKind, value: Double, unit: WeightUnit): String = when (kind) {
    RecordKind.HEAVIEST -> formatWeight(value, unit)
    RecordKind.ONE_REP_MAX -> "${formatDecimal(kgToUnit(value, unit), 1)} ${unit.label}"
    RecordKind.SET_VOLUME -> formatVolume(value, unit)
    RecordKind.REPS -> "${value.toInt()} reps"
    RecordKind.DURATION -> formatSeconds(value.toInt())
}

/** A goal's target or current value with its unit: "100 kg", "12 reps", "1:30", "80 cm", "3". */
fun formatGoalValue(p: GoalProgress, value: Double, unit: WeightUnit): String = when (p.goal.kind) {
    GoalKind.WEEKLY_WORKOUTS -> value.toInt().toString()
    GoalKind.LIFT -> formatRecordValue(p.goal.recordKind ?: RecordKind.HEAVIEST, value, unit)
    GoalKind.MEASUREMENT -> "${formatDecimal(value, 1)} ${p.unit}".trim()
}

fun goalTitle(p: GoalProgress): String = when (p.goal.kind) {
    GoalKind.WEEKLY_WORKOUTS -> "Workouts per week"
    GoalKind.LIFT -> p.subject
    GoalKind.MEASUREMENT -> p.subject
}

/** "2 of 3 this week · 4 week streak", "Heaviest weight 92.5 kg of 100 kg", "84 cm, target 80 cm". */
fun goalDetail(p: GoalProgress, unit: WeightUnit): String = when (p.goal.kind) {
    GoalKind.WEEKLY_WORKOUTS -> {
        val count = "${(p.current ?: 0.0).toInt()} of ${p.goal.target.toInt()} this week"
        if (p.streak > 0) "$count · ${p.streak} week streak" else count
    }
    GoalKind.LIFT -> {
        val kind = p.goal.recordKind ?: RecordKind.HEAVIEST
        val now = p.current?.let { formatGoalValue(p, it, unit) } ?: "no sets yet"
        "${kind.label}: $now, target ${formatGoalValue(p, p.goal.target, unit)}"
    }
    GoalKind.MEASUREMENT -> {
        val now = p.current?.let { formatGoalValue(p, it, unit) } ?: "–"
        "Now $now, target ${formatGoalValue(p, p.goal.target, unit)}"
    }
}
