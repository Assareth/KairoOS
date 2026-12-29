package com.swordfish.lemuroid.app.mobile.feature.retrodeck.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KairoSelectionTest {
    @Test
    fun emptySelectionCannotPlayStaleId() {
        val selection = KairoSelection()
        assertEquals(KairoSelection(null, null), selection)
        assertFalse(selection.canPlay(7))
    }

    @Test
    fun focusingDoesNotOpenDetailsOrAllowPlay() {
        val selection = KairoSelection().focus(7)
        assertEquals(KairoSelection(7, null), selection)
        assertFalse(selection.canPlay(7))
    }

    @Test
    fun selectingOpensDetailsAndOnlyMatchingIdCanPlay() {
        val selection = KairoSelection().select(7)
        assertEquals(KairoSelection(7, 7), selection)
        assertTrue(selection.canPlay(7))
        assertFalse(selection.canPlay(8))
    }

    @Test
    fun focusingSameGameKeepsDetailsOpen() {
        assertEquals(KairoSelection(7, 7), KairoSelection().select(7).focus(7))
    }

    @Test
    fun focusingDifferentGameDismissesDetailsAndCannotPlayEither() {
        val selection = KairoSelection().select(7).focus(8)
        assertEquals(KairoSelection(8, null), selection)
        assertFalse(selection.canPlay(7))
        assertFalse(selection.canPlay(8))
    }

    @Test
    fun nullFocusClearsFocusAndDetails() {
        val selection = KairoSelection().select(7).focus(null)
        assertEquals(KairoSelection(null, null), selection)
        assertFalse(selection.canPlay(7))
    }

    @Test
    fun closePreservesFocusAndIsIdempotent() {
        val closed = KairoSelection().select(7).close()
        assertEquals(KairoSelection(7, null), closed)
        assertFalse(closed.canPlay(7))
        assertEquals(closed, closed.close())
        assertEquals(KairoSelection(), KairoSelection().close())
    }

    @Test
    fun mismatchedFocusAndDetailsCannotPlayEitherId() {
        val selection = KairoSelection(7, 8)
        assertFalse(selection.canPlay(7))
        assertFalse(selection.canPlay(8))
    }

    @Test
    fun reselectOpensTheNewGameAndLeavesOriginalUnchanged() {
        val original = KairoSelection().select(7)
        val reselected = original.select(8)
        assertEquals(KairoSelection(7, 7), original)
        assertEquals(KairoSelection(8, 8), reselected)
        assertFalse(reselected.canPlay(7))
        assertTrue(reselected.canPlay(8))
        assertEquals(reselected, reselected.select(8))
    }

    @Test
    fun focusAndCloseDoNotMutateOriginalSelection() {
        val original = KairoSelection().select(7)
        original.focus(8)
        original.close()
        assertEquals(KairoSelection(7, 7), original)
        assertTrue(original.canPlay(7))
    }
}
