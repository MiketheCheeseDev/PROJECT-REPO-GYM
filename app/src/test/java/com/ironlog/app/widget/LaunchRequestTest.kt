package com.ironlog.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LaunchRequestTest {
    @Test fun workoutRoundTrips() {
        assertEquals(LaunchRequest.OpenWorkout(12), LaunchRequest.parse("workout:12"))
        assertEquals("workout:12", LaunchRequest.OpenWorkout(12).encode())
        assertNull(LaunchRequest.parse("workout:x"))
    }

    @Test fun statisticsAndMeasurementRoundTrip() {
        assertEquals(LaunchRequest.OpenStatistics, LaunchRequest.parse(LaunchRequest.OpenStatistics.encode()))
        assertEquals(LaunchRequest.OpenMeasurement(3), LaunchRequest.parse("measure:3"))
        assertEquals("measure:3", LaunchRequest.OpenMeasurement(3).encode())
        assertNull(LaunchRequest.parse("measure:"))
    }
}
