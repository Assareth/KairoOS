package com.swordfish.lemuroid.app.mobile.feature.retrodeck.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndexHomeTest {
    @Test
    fun selectionSurvivesFilteringWhenStillPresent() {
        assertEquals(2, indexSelection(listOf(2, 3), 2))
    }

    @Test
    fun emptyListHasNoSelection() {
        assertNull(indexSelection(emptyList(), 2))
        assertNull(indexSelection(emptyList(), null))
    }

    @Test
    fun removedOrMissingSelectionFallsBackToFirstId() {
        assertEquals(1, indexSelection(listOf(1, 3), 2))
        assertEquals(1, indexSelection(listOf(1, 3), null))
    }

    @Test
    fun reorderedListRetainsSelectedId() {
        assertEquals(2, indexSelection(listOf(3, 1, 2), 2))
    }

    @Test
    fun splitRequiresWideLandscape() {
        assertFalse(splitIndex(360, 780))
        assertTrue(splitIndex(780, 360))
        assertFalse(splitIndex(559, 360))
        assertTrue(splitIndex(560, 360))
        assertFalse(splitIndex(560, 560))
    }
}
