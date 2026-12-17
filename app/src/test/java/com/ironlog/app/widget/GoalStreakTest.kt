package com.ironlog.app.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class GoalStreakTest {
    @Test fun countsWeeksThatMetTheGoal() = assertEquals(2, goalStreak(listOf(4, 4, 3, 4, 5), 4))

    @Test fun thisWeekCountsOnlyOnceMet() = assertEquals(2, goalStreak(listOf(4, 4, 2), 4))

    @Test fun noGoalNoStreak() = assertEquals(0, goalStreak(listOf(4, 4, 4), null))

    @Test fun lastWeekMissedBreaksIt() = assertEquals(0, goalStreak(listOf(4, 4, 1, 0), 4))
}
