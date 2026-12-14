package com.ironlog.app.ui

import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.ExerciseUse
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MuscleArea
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.ui.exercises.ExerciseSort
import com.ironlog.app.ui.exercises.filterExercises
import com.ironlog.app.ui.exercises.formatAgo
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class ExerciseFilterTest {
    private fun e(id: Long, name: String, muscle: MuscleGroup, equipment: Equipment = Equipment.BARBELL) =
        ExerciseEntity(id = id, name = name, muscle = muscle, equipment = equipment)

    private val pulldown = e(1, "Lat Pulldown", MuscleGroup.LATS, Equipment.CABLE)
    private val shrug = e(2, "Shrug", MuscleGroup.TRAPS)
    private val row = e(3, "Row", MuscleGroup.UPPER_BACK)
    private val deadlift = e(4, "Deadlift", MuscleGroup.LOWER_BACK)
    private val bench = e(5, "Bench", MuscleGroup.CHEST)
    private val curl = e(6, "Curl", MuscleGroup.BICEPS, Equipment.DUMBBELL)
    private val all = listOf(bench, curl, deadlift, pulldown, row, shrug)

    @Test fun areaMatchesAllItsMuscles() {
        val back = filterExercises(all, "", MuscleArea.BACK, null, ExerciseSort.NAME, emptyMap())
        assertEquals(listOf(deadlift, pulldown, row, shrug), back)
    }

    @Test fun searchMatchesMuscleAreaToo() {
        assertEquals(listOf(deadlift, pulldown, row, shrug), filterExercises(all, "back", null, null, ExerciseSort.NAME, emptyMap()))
        assertEquals(listOf(pulldown), filterExercises(all, "lats cable", null, null, ExerciseSort.NAME, emptyMap()))
    }

    @Test fun equipmentFilter() {
        assertEquals(listOf(curl), filterExercises(all, "", null, Equipment.DUMBBELL, ExerciseSort.NAME, emptyMap()))
        assertEquals(listOf(pulldown), filterExercises(all, "", MuscleArea.BACK, Equipment.CABLE, ExerciseSort.NAME, emptyMap()))
    }

    @Test fun sortRecentPutsUnusedLast() {
        val usage = mapOf(
            row.id to ExerciseUse(row.id, lastUsed = 300, sessions = 1),
            bench.id to ExerciseUse(bench.id, lastUsed = 500, sessions = 9),
        )
        assertEquals(listOf(bench, row, curl, deadlift, pulldown, shrug), filterExercises(all, "", null, null, ExerciseSort.RECENT, usage))
    }

    @Test fun sortMostUsedByCount() {
        val usage = mapOf(
            row.id to ExerciseUse(row.id, lastUsed = 900, sessions = 2),
            bench.id to ExerciseUse(bench.id, lastUsed = 500, sessions = 9),
            curl.id to ExerciseUse(curl.id, lastUsed = 100, sessions = 2),
        )
        // Ties go to the more recent one; unused exercises follow by name.
        assertEquals(listOf(bench, row, curl, deadlift, pulldown, shrug), filterExercises(all, "", null, null, ExerciseSort.MOST, usage))
    }

    @Test fun formatAgo() {
        val zone = ZoneOffset.UTC
        val now = LocalDateTime.of(2026, 12, 14, 9, 0).toInstant(zone).toEpochMilli()
        fun daysAgo(days: Long, hour: Int = 20) = LocalDateTime.of(2026, 12, 14, hour, 0).minusDays(days).toInstant(zone).toEpochMilli()
        assertEquals("Today", formatAgo(daysAgo(0, hour = 7), now, zone))
        assertEquals("Yesterday", formatAgo(daysAgo(1), now, zone))
        assertEquals("3 days ago", formatAgo(daysAgo(3), now, zone))
        assertEquals("2 weeks ago", formatAgo(daysAgo(15), now, zone))
        assertEquals("4 months ago", formatAgo(daysAgo(120), now, zone))
        assertEquals("1 year ago", formatAgo(daysAgo(400), now, zone))
    }
}
