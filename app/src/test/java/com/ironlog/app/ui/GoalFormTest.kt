package com.ironlog.app.ui

import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.GoalEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.GoalKind
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.RecordKind
import com.ironlog.app.ui.goals.GoalForm
import com.ironlog.app.ui.goals.formOf
import com.ironlog.app.ui.goals.toGoal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoalFormTest {
    private val bench = ExerciseEntity(id = 7, name = "Bench Press", muscle = MuscleGroup.CHEST, equipment = Equipment.BARBELL)
    private val plank = ExerciseEntity(id = 8, name = "Plank", muscle = MuscleGroup.ABS, equipment = Equipment.BODYWEIGHT, type = ExerciseType.DURATION)

    @Test
    fun weeklyGoalStoresTheCount() {
        val goal = GoalForm(loaded = true, kind = GoalKind.WEEKLY_WORKOUTS, perWeek = 4).toGoal(WeightUnit.KG, now = 100)!!
        assertEquals(GoalKind.WEEKLY_WORKOUTS, goal.kind)
        assertEquals(4.0, goal.target, 0.0)
        assertNull(goal.deadline)
        assertEquals(100L, goal.createdAt)
    }

    @Test
    fun liftTargetInPoundsIsStoredInKg() {
        val form = GoalForm(
            loaded = true, kind = GoalKind.LIFT, exercise = bench, recordKind = RecordKind.HEAVIEST,
            target = "220,46", current = 90.0, deadline = 500,
        )
        val goal = form.toGoal(WeightUnit.LB, now = 100)!!
        assertEquals(7L, goal.exerciseId)
        assertEquals(RecordKind.HEAVIEST, goal.recordKind)
        assertEquals(100.0, goal.target, 0.01)
        assertEquals(90.0, goal.startValue, 0.0)
        assertEquals(500L, goal.deadline)
    }

    @Test
    fun repsAndTimeTargetsAreNotConverted() {
        val form = GoalForm(loaded = true, kind = GoalKind.LIFT, exercise = plank, recordKind = RecordKind.DURATION, target = "120")
        val goal = form.toGoal(WeightUnit.LB, now = 100)!!
        assertEquals(120.0, goal.target, 0.0)
        assertEquals("a lift with no history starts at zero", 0.0, goal.startValue, 0.0)
    }

    @Test
    fun incompleteFormsGiveNoGoal() {
        assertNull("no exercise", GoalForm(loaded = true, kind = GoalKind.LIFT, recordKind = RecordKind.HEAVIEST, target = "100").toGoal(WeightUnit.KG, 1))
        assertNull("no target", GoalForm(loaded = true, kind = GoalKind.LIFT, exercise = bench, recordKind = RecordKind.HEAVIEST).toGoal(WeightUnit.KG, 1))
        assertNull("zero target", GoalForm(loaded = true, kind = GoalKind.LIFT, exercise = bench, recordKind = RecordKind.HEAVIEST, target = "0").toGoal(WeightUnit.KG, 1))
        assertNull(
            "body goal needs a logged value to start from",
            GoalForm(loaded = true, kind = GoalKind.MEASUREMENT, typeId = 3, target = "80", current = null).toGoal(WeightUnit.KG, 1),
        )
    }

    @Test
    fun editingKeepsIdentityAndClearsAchievedOnlyWhenTheTargetChanges() {
        val saved = GoalEntity(
            id = 5, kind = GoalKind.MEASUREMENT, measurementTypeId = 3, target = 80.0, startValue = 86.0,
            createdAt = 10, achievedAt = 20,
        )
        val same = formOf(saved, exercise = null, unit = WeightUnit.KG).copy(current = 79.0, deadline = 900)
        val kept = same.toGoal(WeightUnit.KG, now = 100)!!
        assertEquals(5L, kept.id)
        assertEquals(10L, kept.createdAt)
        assertEquals("start stays where the goal began", 86.0, kept.startValue, 0.0)
        assertEquals(20L, kept.achievedAt)
        assertEquals(900L, kept.deadline)

        val moved = same.copy(target = "76").toGoal(WeightUnit.KG, now = 100)!!
        assertEquals(76.0, moved.target, 0.0)
        assertNull(moved.achievedAt)
    }

    @Test
    fun formShowsALiftTargetInTheUsersUnit() {
        val saved = GoalEntity(id = 1, kind = GoalKind.LIFT, exerciseId = 7, recordKind = RecordKind.HEAVIEST, target = 100.0, createdAt = 1)
        assertEquals("220.46", formOf(saved, bench, WeightUnit.LB).target)
        assertEquals("100", formOf(saved, bench, WeightUnit.KG).target)
    }
}
