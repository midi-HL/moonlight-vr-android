package com.limelight.grid

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoxArtBindingTokenTest {
    @Test
    fun oldHostLoadCannotUpdateARecycledRow() {
        val requestForHostA = BoxArtBindingToken("host-a")
        val rowReboundToHostB = BoxArtBindingToken("host-b")

        assertFalse(requestForHostA.matches(rowReboundToHostB))
        assertTrue(rowReboundToHostB.matches(rowReboundToHostB))
    }

    @Test
    fun aRebindForTheSameHostCanStillUseTheOutstandingSharedLoad() {
        val olderRequest = BoxArtBindingToken("host-a")
        val latestRequest = BoxArtBindingToken("host-a")

        // The adapter deduplicates in-flight loads by host UUID. Rebinding that same host
        // must not strand its only outstanding completion.
        assertTrue(olderRequest.matches(latestRequest))
        assertTrue(latestRequest.matches(latestRequest))
    }

    @Test
    fun unidentifiedRowsNeverAcceptACompletion() {
        assertFalse(BoxArtBindingToken(null).matches(BoxArtBindingToken(null)))
        assertFalse(BoxArtBindingToken("host-a").matches(null))
    }
}
