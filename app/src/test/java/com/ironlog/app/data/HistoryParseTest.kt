package com.ironlog.app.data

import com.ironlog.app.data.backup.ImportException
import com.ironlog.app.data.backup.ImportPreview
import com.ironlog.app.data.backup.ImportSource
import com.ironlog.app.data.backup.previewText
import com.ironlog.app.data.backup.parseCsv
import com.ironlog.app.data.backup.parseHistory
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

/** Reading a Hevy or Strong export: columns by name, sets in order, kg or lb. */
class HistoryParseTest {
    private val utc = ZoneOffset.UTC
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = LocalDateTime.of(y, mo, d, h, mi).toInstant(utc).toEpochMilli()

    @Test fun csvHandlesQuotesNewlinesAndTheByteOrderMark() {
        val rows = parseCsv("\uFEFFa,b,c\r\n\"x, y\",\"say \"\"hi\"\"\",\"two\nlines\"\r\n1,,3\n")
        assertEquals(listOf(listOf("a", "b", "c"), listOf("x, y", "say \"hi\"", "two\nlines"), listOf("1", "", "3")), rows)
    }

    @Test fun csvReadsSemicolons() = assertEquals(listOf(listOf("a", "b"), listOf("1,5", "2")), parseCsv("a;b\n1,5;2\n"))

    private val hevy = """
        "title","start_time","end_time","description","exercise_title","superset_id","exercise_notes","set_index","set_type","weight_kg","reps","distance_km","duration_seconds","rpe"
        "Push Day","26 Mar 2024, 07:45","26 Mar 2024, 08:50","Felt strong","Bench Press (Barbell)",,"Pause, then press","0","warmup","40","10",,,
        "Push Day","26 Mar 2024, 07:45","26 Mar 2024, 08:50","Felt strong","Bench Press (Barbell)",,"Pause, then press","1","normal","80","8",,,"8"
        "Push Day","26 Mar 2024, 07:45","26 Mar 2024, 08:50","Felt strong","Bench Press (Barbell)",,"Pause, then press","2","dropset","60","12",,,
        "Push Day","26 Mar 2024, 07:45","26 Mar 2024, 08:50","Felt strong","Triceps Rope Pushdown","0","","0","normal","25","12",,,
        "Push Day","26 Mar 2024, 07:45","26 Mar 2024, 08:50","Felt strong","Lateral Raise (Dumbbell)","0","","0","failure","10","15",,,
        "Push Day","26 Mar 2024, 07:45","26 Mar 2024, 08:50","Felt strong","Plank",,"","0","normal",,,,"60",
        "Legs","28 Mar 2024, 18:00","28 Mar 2024, 19:05","","Squat (Barbell)",,"","0","normal","100","5",,,
    """.trimIndent()

    @Test fun readsAHevyExport() {
        val h = parseHistory(hevy, WeightUnit.KG, utc)
        assertEquals(ImportSource.HEVY, h.source)
        assertEquals("Hevy names its unit", null, h.assumedUnit)
        assertEquals(listOf("Push Day", "Legs"), h.workouts.map { it.name })
        val push = h.workouts[0]
        assertEquals(at(2024, 3, 26, 7, 45), push.startedAt)
        assertEquals(at(2024, 3, 26, 8, 50), push.endedAt)
        assertEquals("Felt strong", push.notes)
        assertEquals(listOf("Bench Press (Barbell)", "Triceps Rope Pushdown", "Lateral Raise (Dumbbell)", "Plank"), push.exercises.map { it.name })
        val bench = push.exercises[0]
        assertEquals("Pause, then press", bench.notes)
        assertEquals(listOf(SetType.WARMUP, SetType.NORMAL, SetType.DROP), bench.sets.map { it.type })
        assertEquals(listOf(40.0, 80.0, 60.0), bench.sets.map { it.weightKg })
        assertEquals(listOf(10, 8, 12), bench.sets.map { it.reps })
        assertEquals(SetType.FAILURE, push.exercises[2].sets.single().type)
        assertEquals(listOf(null, 0, 0, null), push.exercises.map { it.superset })
        assertEquals(60, push.exercises[3].sets.single().durationSec)
        assertEquals(null, push.exercises[3].sets.single().weightKg)
    }

    @Test fun hevyPoundsBecomeKilograms() {
        val lb = hevy.replace("\"weight_kg\"", "\"weight_lbs\"")
        val bench = parseHistory(lb, WeightUnit.KG, utc).workouts[0].exercises[0]
        assertEquals(80 * 0.45359237, bench.sets[1].weightKg!!, 1e-9)
    }

    @Test fun readsAnOlderStrongExportInTheChosenUnit() {
        val strong = """
            Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE
            2024-03-26 07:45:00,"Evening, heavy",1h 5m,Bench Press (Barbell),W,95,10,0,0,,Good day,
            2024-03-26 07:45:00,"Evening, heavy",1h 5m,Bench Press (Barbell),1,185,8,0,0,Slow,Good day,
            2024-03-26 07:45:00,"Evening, heavy",1h 5m,Bench Press (Barbell),Rest Timer,0,0,0,90,,Good day,
        """.trimIndent()
        val h = parseHistory(strong, WeightUnit.LB, utc)
        assertEquals(ImportSource.STRONG, h.source)
        assertEquals("no unit in the file, so the chosen one is used", WeightUnit.LB, h.assumedUnit)
        val w = h.workouts.single()
        assertEquals("Evening, heavy", w.name)
        assertEquals("Good day", w.notes)
        assertEquals(at(2024, 3, 26, 7, 45) + 65 * 60_000L, w.endedAt)
        val bench = w.exercises.single()
        assertEquals("the rest timer row is not a set", listOf(SetType.WARMUP, SetType.NORMAL), bench.sets.map { it.type })
        assertEquals(185 * 0.45359237, bench.sets[1].weightKg!!, 1e-9)
        assertEquals("Slow", bench.notes)
    }

    @Test fun readsANewerStrongExportWithUnitsInTheHeader() {
        val strong = """
            Workout #;Date;Workout Name;Duration (sec);Exercise Name;Set Order;Weight (kg);Reps;RPE;Distance (meters);Seconds;Notes;Workout Notes
            1;2024-03-28 18:00:00;Legs;3900;Squat (Barbell);1;102,5;5;;;;;
            1;2024-03-28 18:00:00;Legs;3900;Squat (Barbell);2;102,5;5;;;;;
        """.trimIndent()
        val h = parseHistory(strong, WeightUnit.LB, utc)
        assertEquals(null, h.assumedUnit)
        val w = h.workouts.single()
        assertEquals(at(2024, 3, 28, 18, 0) + 3_900_000L, w.endedAt)
        assertEquals(listOf(102.5, 102.5), w.exercises.single().sets.map { it.weightKg })
    }

    @Test fun anythingElseIsRefused() {
        assertThrows(ImportException::class.java) { parseHistory("date,workout,exercise\n2024-01-01,x,y\n", WeightUnit.KG, utc) }
        assertThrows(ImportException::class.java) { parseHistory("", WeightUnit.KG, utc) }
    }

    @Test fun previewSaysWhatHappens() {
        val p = ImportPreview(
            ImportSource.STRONG, workouts = 124, sets = 2481, newExercises = listOf("Zercher Carry", "Wall Sit", "Dead Hang", "Sled Push"),
            alreadyHere = 2, from = at(2024, 1, 3, 9, 0), to = at(2026, 12, 12, 9, 0),
        )
        assertEquals(
            "124 workouts with 2,481 sets, 3 Jan 2024 to 12 Dec 2026. " +
                "4 exercises are new and are added with the muscle Other: Zercher Carry, Wall Sit, Dead Hang and 1 more. " +
                "2 workouts are already here and are skipped. Weights are read in lb.",
            previewText(p, WeightUnit.LB, utc, Locale.US),
        )
        assertEquals(
            "1 workout with 1 set, 3 Jan 2024.",
            previewText(p.copy(workouts = 1, sets = 1, newExercises = emptyList(), alreadyHere = 0, to = p.from), null, utc, Locale.US),
        )
    }
}
