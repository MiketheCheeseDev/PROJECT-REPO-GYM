package com.ironlog.app.domain

import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculationsTest {
    private fun set(w: Double?, r: Int?, type: SetType = SetType.NORMAL, done: Boolean = true) =
        WorkoutSetEntity(workoutExerciseId = 1, position = 0, type = type, weightKg = w, reps = r, done = done)

    @Test fun oneRepMaxUsesEpleyAndSingleIsWeight() {
        assertEquals(100.0, estimatedOneRepMax(100.0, 1)!!, 1e-9)
        assertEquals(100.0 * (1 + 10 / 30.0), estimatedOneRepMax(100.0, 10)!!, 1e-9)
        assertNull(estimatedOneRepMax(null, 5))
        assertNull(estimatedOneRepMax(80.0, 0))
    }

    @Test fun volumeIgnoresWarmupsAndUndoneSets() {
        assertEquals(800.0, setVolumeKg(set(80.0, 10)), 1e-9)
        assertEquals(0.0, setVolumeKg(set(80.0, 10, SetType.WARMUP)), 1e-9)
        assertEquals(0.0, setVolumeKg(set(80.0, 10, done = false)), 1e-9)
        assertEquals(0.0, setVolumeKg(set(null, 10)), 1e-9)
    }

    @Test fun unitConversionRoundTrips() {
        val kg = unitToKg(135.0, WeightUnit.LB)
        assertEquals(61.235, kg, 0.001)
        assertEquals("135", formatWeightValue(kg, WeightUnit.LB))
        assertEquals("82.5", formatWeightValue(82.5, WeightUnit.KG))
        assertEquals("", formatWeightValue(null, WeightUnit.KG))
    }

    @Test fun formatDecimalTrimsZeros() {
        assertEquals("80", formatDecimal(80.0))
        assertEquals("82.5", formatDecimal(82.5))
        assertEquals("61.23", formatDecimal(61.234))
    }

    @Test fun parseAcceptsCommaAndRejectsJunk() {
        assertEquals(82.5, parseDecimal("82,5")!!, 1e-9)
        assertEquals(82.5, parseDecimal(" 82.5 ")!!, 1e-9)
        assertNull(parseDecimal(""))
        assertNull(parseDecimal("abc"))
        assertNull(parseDecimal("-5"))
        assertEquals(80.0, parseDecimal("80.")!!, 1e-9)
    }

    @Test fun clockAndSecondsFormatting() {
        assertEquals("0:05", formatClock(5))
        assertEquals("1:05:09", formatClock(3909))
        assertEquals("1:30", formatSeconds(90))
        assertEquals(90, parseSeconds("1:30"))
        assertEquals(90, parseSeconds("90"))
        assertNull(parseSeconds("x"))
        assertEquals("1h 5min", formatDuration(65 * 60_000L))
        assertEquals("45min", formatDuration(45 * 60_000L))
    }

    @Test fun nearlyEqualHandlesNulls() {
        assertTrue(nearlyEqual(null, null))
        assertTrue(nearlyEqual(1.0, 1.0000001))
        assertTrue(!nearlyEqual(1.0, null))
    }
}
