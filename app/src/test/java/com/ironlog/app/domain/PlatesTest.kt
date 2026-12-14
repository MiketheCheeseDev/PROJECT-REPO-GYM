package com.ironlog.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatesTest {
    private val kgPlates = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

    @Test fun exactWeightUsesBiggestPlatesFirst() {
        val load = loadPlates(102.5, 20.0, kgPlates)
        assertEquals(listOf(25.0, 15.0, 1.25), load.perSide)
        assertEquals(102.5, load.total, 1e-9)
        assertTrue(load.exact)
    }

    @Test fun sameSizeCanBeUsedMoreThanOnce() {
        assertEquals(listOf(25.0, 25.0, 25.0), loadPlates(170.0, 20.0, kgPlates).perSide)
    }

    @Test fun impossibleWeightGivesClosestLower() {
        val load = loadPlates(101.0, 20.0, kgPlates)
        assertEquals(100.0, load.total, 1e-9)
        assertEquals(1.0, load.short, 1e-9)
        assertFalse(load.exact)
    }

    @Test fun belowTheBarNeedsNoPlates() {
        val load = loadPlates(15.0, 20.0, kgPlates)
        assertEquals(emptyList<Double>(), load.perSide)
        assertEquals(-5.0, load.short, 1e-9)
        assertTrue(loadPlates(20.0, 20.0, kgPlates).exact)
    }

    @Test fun smallPlatesAddUpWithoutRoundingErrors() {
        val load = loadPlates(25.0, 20.0, listOf(1.25))
        assertEquals(listOf(1.25, 1.25), load.perSide)
        assertTrue(load.exact)
    }
}
