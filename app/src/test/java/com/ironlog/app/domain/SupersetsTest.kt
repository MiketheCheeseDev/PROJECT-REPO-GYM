package com.ironlog.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupersetsTest {
    @Test fun normalizeKeepsRunsOfTwoAndRenumbers() =
        assertEquals(listOf(1, 1, null, 2, 2, 2), normalizeSupersets(listOf(7, 7, null, 3, 3, 3)))

    @Test fun normalizeDropsLoneMembers() =
        assertEquals(listOf(null, null, null), normalizeSupersets(listOf(1, null, 1)))

    @Test fun normalizeSplitsSeparatedRuns() =
        assertEquals(listOf(1, 1, null, 2, 2), normalizeSupersets(listOf(1, 1, null, 1, 1)))

    @Test fun linkJoinsTwoUngrouped() =
        assertEquals(listOf(null, 1, 1), linkWithNext(listOf(null, null, null), 1))

    @Test fun linkAddsToExistingGroup() =
        assertEquals(listOf(1, 1, 1), linkWithNext(listOf(1, 1, null), 1))

    @Test fun linkAddsNextGroupMemberToThisOne() =
        assertEquals(listOf(1, 1, 1), linkWithNext(listOf(null, 1, 1), 0))

    @Test fun linkMergesTwoGroups() =
        assertEquals(listOf(1, 1, 1, 1), linkWithNext(listOf(1, 1, 2, 2), 1))

    @Test fun linkAtEndDoesNothing() =
        assertEquals(listOf(null, null), linkWithNext(listOf(null, null), 1))

    @Test fun unlinkDissolvesPair() =
        assertEquals(listOf(null, null), unlinkSuperset(listOf(1, 1), 0))

    @Test fun unlinkMiddleOfFiveSplits() =
        assertEquals(listOf(1, 1, null, 2, 2), unlinkSuperset(listOf(1, 1, 1, 1, 1), 2))

    @Test fun canLink() {
        assertFalse(canLinkWithNext(listOf(null, null), 1))
        assertFalse(canLinkWithNext(listOf(1, 1, null), 0))
        assertTrue(canLinkWithNext(listOf(1, 1, null), 1))
        assertTrue(canLinkWithNext(listOf(null, null), 0))
    }

    @Test fun labelsByLetter() = assertEquals(
        listOf(null, "Superset A", "Superset A", "Superset B", "Superset B"),
        supersetLabels(listOf(null, 1, 1, 2, 2)),
    )

    @Test fun labelsFollowOrderNotStoredIds() =
        assertEquals(listOf("Superset A", "Superset A", "Superset B", "Superset B"), supersetLabels(listOf(4, 4, 2, 2)))

    @Test fun restOnlyAfterLastOfGroup() {
        val ids = listOf(1, 1, null)
        assertFalse(restsAfter(ids, 0))
        assertTrue(restsAfter(ids, 1))
        assertTrue(restsAfter(ids, 2))
    }

    @Test fun movedAwayPairDissolves() =
        assertEquals(listOf<Int?>(null, null, null), normalizeSupersets(listOf(1, null, 1)))
}
