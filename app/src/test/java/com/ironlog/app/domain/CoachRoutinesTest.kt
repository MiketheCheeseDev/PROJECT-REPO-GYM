package com.ironlog.app.domain

import com.ironlog.app.data.coach.CoachError
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.WeightUnit
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CoachRoutinesTest {
    private val library = listOf(
        ExerciseEntity(1, "Bench Press (Barbell)", MuscleGroup.CHEST, Equipment.BARBELL),
        ExerciseEntity(2, "Squat (Barbell)", MuscleGroup.QUADS, Equipment.BARBELL),
        ExerciseEntity(3, "Plank", MuscleGroup.ABS, Equipment.BODYWEIGHT, ExerciseType.DURATION),
        ExerciseEntity(4, "Chest Dip", MuscleGroup.CHEST, Equipment.BODYWEIGHT, ExerciseType.REPS_ONLY),
    )

    private fun exercise(name: String, sets: Int = 3, reps: Int = 8, weight: String = "null", superset: String = "null") =
        """{"exercise":"$name","superset":$superset,"sets":$sets,"reps":$reps,"weightKg":$weight,"restSeconds":90}"""

    private fun answer(message: String, vararg routines: String) = """{"message":"$message","routines":[${routines.joinToString(",")}]}"""

    private fun routine(name: String, vararg exercises: String) = """{"name":"$name","notes":"","exercises":[${exercises.joinToString(",")}]}"""

    @Test fun schemaListsEveryExerciseName() {
        val schema = routineSchema(library.map { it.name } + "Plank")
        val exercise = schema["properties"]!!.jsonObject["routines"]!!.jsonObject["items"]!!.jsonObject["properties"]!!
            .jsonObject["exercises"]!!.jsonObject["items"]!!.jsonObject["properties"]!!.jsonObject["exercise"]!!.jsonObject
        assertEquals("string", exercise["type"]!!.jsonPrimitive.content)
        assertEquals(
            listOf("Bench Press (Barbell)", "Chest Dip", "Plank", "Squat (Barbell)"),
            exercise["enum"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
        assertEquals(listOf("message", "routines"), schema["required"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test fun parsesRoutinesAndKeepsLibraryNames() {
        val json = answer(
            "Two days.",
            routine("Upper A", exercise("bench press (barbell)", sets = 4, weight = "80", superset = "\"a\""), exercise("Chest Dip", superset = "\"A\"")),
            routine("Lower A", exercise("Squat (Barbell)", sets = 5, reps = 5, weight = "100")),
        )
        val parsed = parseRoutines(json, library)
        assertEquals("Two days.", parsed.message)
        assertEquals(listOf("Upper A", "Lower A"), parsed.routines.map { it.name })
        val bench = parsed.routines[0].exercises[0]
        assertEquals(PlannedExercise("Bench Press (Barbell)", superset = "A", sets = 4, reps = 8, weightKg = 80.0, restSeconds = 90), bench)
        assertEquals("A", parsed.routines[0].exercises[1].superset)
    }

    @Test fun limitsAreApplied() {
        val many = (1..13).map { exercise("Squat (Barbell)", sets = if (it == 1) 0 else 14, reps = 80) }.toTypedArray()
        val json = answer("Lots.", *(1..8).map { routine("Day $it", *many) }.toTypedArray())
        val parsed = parseRoutines(json, library)
        assertEquals(7, parsed.routines.size)
        assertEquals(12, parsed.routines[0].exercises.size)
        assertEquals(1, parsed.routines[0].exercises[0].sets)
        assertEquals(10, parsed.routines[0].exercises[1].sets)
        assertEquals(50, parsed.routines[0].exercises[0].reps)
    }

    @Test fun unknownExercisesAndEmptyRoutinesAreDropped() {
        val json = answer("Hm.", routine("Only unknown", exercise("Cable Fly")), routine("Mixed", exercise("Cable Fly"), exercise("Plank", reps = 30)))
        val parsed = parseRoutines(json, library)
        assertEquals(listOf("Mixed"), parsed.routines.map { it.name })
        assertEquals(listOf("Plank"), parsed.routines[0].exercises.map { it.exercise })
    }

    @Test fun durationTakesSecondsAndRepsOnlyDropsWeight() {
        val json = answer("Core.", routine("Core", exercise("Plank", reps = 45, weight = "10"), exercise("Plank", reps = 2), exercise("Chest Dip", reps = 12, weight = "20")))
        val e = parseRoutines(json, library).routines.single().exercises
        assertEquals(45, e[0].reps)
        assertNull(e[0].weightKg)
        assertEquals(5, e[1].reps)
        assertEquals(12, e[2].reps)
        assertNull(e[2].weightKg)
    }

    @Test fun notJsonThrowsUnreadable() {
        try {
            parseRoutines("Here is your routine: bench 4x8", library)
            fail("Expected an error")
        } catch (e: CoachError.Server) {
            assertTrue(e.detail, e.detail.contains("Unreadable answer"))
        }
    }

    @Test fun nothingUsableThrowsEmptyAnswer() {
        try {
            parseRoutines(answer("", routine("x", exercise("Cable Fly"))), library)
            fail("Expected an error")
        } catch (e: CoachError.EmptyAnswer) {
            // expected
        }
    }

    @Test fun roundTripKeepsSavedAs() {
        val routines = listOf(PlannedRoutine("Upper A", "Heavy", listOf(PlannedExercise("Plank", sets = 3, reps = 45)), savedAs = 7))
        assertEquals(routines, decodeRoutines(encodeRoutines(routines)))
        assertEquals(emptyList<PlannedRoutine>(), decodeRoutines(null))
        assertEquals(emptyList<PlannedRoutine>(), decodeRoutines("not json"))
    }

    @Test fun linesReadLikeTheSpec() {
        assertEquals(
            "Bench Press (Barbell)  4 × 8  80 kg",
            routineLine(PlannedExercise("Bench Press (Barbell)", sets = 4, reps = 8, weightKg = 80.0), ExerciseType.WEIGHT_REPS, WeightUnit.KG),
        )
        assertEquals("Plank  3 × 45 s", routineLine(PlannedExercise("Plank", sets = 3, reps = 45), ExerciseType.DURATION, WeightUnit.KG))
        assertEquals("Chest Dip  3 × 12", routineLine(PlannedExercise("Chest Dip", sets = 3, reps = 12), ExerciseType.REPS_ONLY, WeightUnit.KG))
        assertEquals(
            "Bench Press (Barbell)  4 × 8  176.37 lb",
            routineLine(PlannedExercise("Bench Press (Barbell)", sets = 4, reps = 8, weightKg = 80.0), ExerciseType.WEIGHT_REPS, WeightUnit.LB),
        )
        val text = routinesText(listOf(PlannedRoutine("Upper A", "Heavy", listOf(PlannedExercise("Plank", superset = "A", sets = 3, reps = 45)))), library, WeightUnit.KG)
        assertTrue(text, text.contains("Upper A"))
        assertTrue(text, text.contains("Plank  3 × 45 s, superset A"))
    }
}
