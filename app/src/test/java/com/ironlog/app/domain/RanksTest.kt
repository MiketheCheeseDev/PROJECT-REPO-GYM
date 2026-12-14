package com.ironlog.app.domain

import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.MeasurementTypeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RanksTest {
    @Test
    fun levelsAtBoundaries() {
        fun bench(kg: Double) = rankLift(RankLift.BENCH, kg, bodyWeightKg = 80.0, standard = RankStandard.MEN)
        assertEquals(RankLevel.BEGINNER, bench(59.9).level)
        assertEquals(RankLevel.NOVICE, bench(60.0).level)
        assertEquals(RankLevel.ADVANCED, bench(120.0).level)
        val elite = bench(160.0)
        assertEquals(RankLevel.ELITE, elite.level)
        assertNull(elite.nextLevel)
        assertNull(elite.kgToNext)
    }

    @Test
    fun kgToNext() {
        val squat = rankLift(RankLift.SQUAT, 100.0, bodyWeightKg = 80.0, standard = RankStandard.MEN)
        assertEquals(RankLevel.NOVICE, squat.level)
        assertEquals(RankLevel.INTERMEDIATE, squat.nextLevel)
        assertEquals(20.0, squat.kgToNext!!, 0.001)
    }

    @Test
    fun noLiftYetHasNoLevel() {
        val r = rankLift(RankLift.DEADLIFT, null, bodyWeightKg = 60.0, standard = RankStandard.WOMEN)
        assertNull(r.level)
        assertEquals(RankLevel.NOVICE, r.nextLevel)
        assertEquals(60.0, r.kgToNext!!, 0.001)
    }

    @Test
    fun womenUseTheirOwnTable() {
        assertEquals(listOf(0.5, 0.7, 0.95, 1.25), thresholds(RankLift.BENCH, RankStandard.WOMEN))
        assertEquals(listOf(0.5, 0.7, 0.9, 1.15), thresholds(RankLift.OVERHEAD_PRESS, RankStandard.MEN))
    }

    @Test
    fun bodyWeightInPounds() {
        val types = listOf(MeasurementTypeEntity(id = 1, name = "Waist", unit = "cm"), MeasurementTypeEntity(id = 2, name = "Body Weight", unit = "lb"))
        val values = listOf(
            MeasurementEntity(id = 1, typeId = 2, value = 180.0, takenAt = 100),
            MeasurementEntity(id = 2, typeId = 2, value = 176.37, takenAt = 200),
            MeasurementEntity(id = 3, typeId = 1, value = 85.0, takenAt = 300),
        )
        assertEquals(80.0, latestBodyWeightKg(types, values)!!, 0.01)
    }

    @Test
    fun noBodyWeight() {
        val types = listOf(MeasurementTypeEntity(id = 1, name = "Waist", unit = "cm"), MeasurementTypeEntity(id = 2, name = "body weight", unit = "kg"))
        assertNull("no type of that name", latestBodyWeightKg(types.take(1), emptyList()))
        assertNull("type but nothing logged", latestBodyWeightKg(types, listOf(MeasurementEntity(typeId = 1, value = 80.0, takenAt = 1))))
        assertEquals(72.5, latestBodyWeightKg(types, listOf(MeasurementEntity(typeId = 2, value = 72.5, takenAt = 1)))!!, 0.0)
    }
}
