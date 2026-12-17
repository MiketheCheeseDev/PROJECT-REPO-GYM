package com.ironlog.app.widget

import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.data.model.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeasurementStateTest {
    private val day = 86_400_000L
    private val now = 1_000 * day
    private val weight = MeasurementTypeEntity(id = 1, name = "Body weight", unit = "kg")
    private val arm = MeasurementTypeEntity(id = 2, name = "Left arm", unit = "cm")
    private val values = listOf(
        MeasurementEntity(id = 1, typeId = 1, value = 80.0, takenAt = now - 35 * day),
        MeasurementEntity(id = 2, typeId = 1, value = 81.0, takenAt = now - 20 * day),
        MeasurementEntity(id = 3, typeId = 1, value = 79.5, takenAt = now),
        MeasurementEntity(id = 4, typeId = 2, value = 38.0, takenAt = now - day),
    )

    @Test fun changeOverThePeriod() {
        val state = measurementState(MeasurementOptions(days = 30), listOf(weight, arm), values, now, WeightUnit.KG)
        assertEquals("Body weight", state.name)
        assertEquals("kg", state.unit)
        assertEquals(79.5, state.latest!!, 1e-9)
        assertEquals(-1.5, state.change!!, 1e-9)
        assertEquals(listOf(81.0, 79.5), state.values)
        assertEquals(1L, state.typeId)
        assertFalse(state.missingChoice)
    }

    @Test fun chosenMeasurement() {
        val state = measurementState(MeasurementOptions(typeId = 2), listOf(weight, arm), values, now, WeightUnit.KG)
        assertEquals("Left arm", state.name)
        assertEquals(38.0, state.latest!!, 1e-9)
        assertNull("one value has no change", state.change)
    }

    @Test fun deletedTypeFallsBackToBodyWeight() {
        val state = measurementState(MeasurementOptions(typeId = 99), listOf(weight, arm), values, now, WeightUnit.KG)
        assertEquals("Body weight", state.name)
        assertEquals(79.5, state.latest!!, 1e-9)
        assertTrue(state.missingChoice)
    }

    @Test fun noValues() {
        val state = measurementState(MeasurementOptions(), emptyList(), emptyList(), now, WeightUnit.LB)
        assertEquals("Body weight", state.name)
        assertEquals("lb", state.unit)
        assertNull(state.latest)
        assertNull(state.change)
        assertNull(state.typeId)
    }

    @Test fun oldValueStillShowsWithoutAChange() {
        val state = measurementState(MeasurementOptions(days = 30), listOf(weight), listOf(values[0]), now, WeightUnit.KG)
        assertEquals(80.0, state.latest!!, 1e-9)
        assertNull(state.change)
        assertEquals(emptyList<Double>(), state.values)
    }
}
