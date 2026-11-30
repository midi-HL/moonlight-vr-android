package com.limelight.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekBarStepButtonControllerTest {
    @Test fun shortTapLeavesTheSingleClickToViewDispatch() {
        val fixture = Fixture()
        fixture.controller.onTouchDown()

        assertEquals(400L, checkNotNull(fixture.pendingDelay))
        assertFalse(fixture.controller.onTouchUp())
        assertEquals(0, fixture.steps)
        assertFalse(fixture.hasPending)
        fixture.controller.onClick()
        assertEquals(1, fixture.steps)
    }

    @Test fun repeatedGestureConsumesReleaseWithoutAnExtraClickStep() {
        val fixture = Fixture()
        fixture.controller.onTouchDown()
        fixture.runPending()
        assertEquals(1, fixture.steps)
        assertEquals(80L, checkNotNull(fixture.pendingDelay))
        fixture.runPending()

        // View only dispatches its click when the touch listener does not consume ACTION_UP.
        val releaseConsumed = fixture.controller.onTouchUp()
        assertTrue(releaseConsumed)
        if (!releaseConsumed) fixture.controller.onClick()
        assertEquals(2, fixture.steps)
        assertFalse(fixture.hasPending)
    }

    @Test fun cancellingBeforeTheDelayPreventsAnyAdjustment() {
        val fixture = Fixture()
        fixture.controller.onTouchDown()
        val cancelled = fixture.pending!!
        fixture.controller.cancel()

        assertFalse(fixture.hasPending)
        cancelled.run()
        assertEquals(0, fixture.steps)
        assertFalse(fixture.hasPending)
    }

    @Test fun cancellingAnActiveRepeatStopsItAndPreservesTheNextClick() {
        val fixture = Fixture()
        fixture.controller.onTouchDown()
        fixture.runPending()
        val cancelled = fixture.pending!!
        fixture.controller.cancel()
        cancelled.run()

        assertEquals(1, fixture.steps)
        assertFalse(fixture.hasPending)
        fixture.controller.onClick()
        assertEquals(2, fixture.steps)
    }

    @Test fun shortTapAfterALongPressIsNotSuppressed() {
        val fixture = Fixture()
        fixture.controller.onTouchDown()
        fixture.runPending()
        assertTrue(fixture.controller.onTouchUp())
        fixture.controller.onTouchDown()
        assertFalse(fixture.controller.onTouchUp())
        fixture.controller.onClick()

        assertEquals(2, fixture.steps)
        assertFalse(fixture.hasPending)
    }

    @Test fun keyboardAndAccessibilityClicksDoNotRequireATouchGesture() {
        val fixture = Fixture()
        fixture.controller.onClick()
        fixture.controller.onClick()

        assertEquals(2, fixture.steps)
        assertFalse(fixture.hasPending)
    }

    @Test fun repeatedDownReplacesTheOldDelay() {
        val fixture = Fixture()
        fixture.controller.onTouchDown()
        fixture.controller.onTouchDown()

        assertEquals(1, fixture.scheduledCount)
        fixture.runPending()
        assertEquals(1, fixture.steps)
        fixture.controller.cancel()
    }

    @Test fun cancellingFromAStepDoesNotRequeueAfterDisposal() {
        val fixture = Fixture()
        fixture.afterStep = { fixture.controller.cancel() }
        fixture.controller.onTouchDown()
        fixture.runPending()

        assertEquals(1, fixture.steps)
        assertFalse(fixture.hasPending)
    }

    private class Fixture {
        var steps = 0
        var afterStep: () -> Unit = {}
        private val scheduled = mutableListOf<Pair<Runnable, Long>>()
        val pending get() = scheduled.firstOrNull()?.first
        val pendingDelay get() = scheduled.firstOrNull()?.second
        val hasPending get() = scheduled.isNotEmpty()
        val scheduledCount get() = scheduled.size
        val controller = SeekBarStepButtonController(
            schedule = { runnable, delay -> scheduled.add(runnable to delay) },
            unschedule = { runnable -> scheduled.removeAll { it.first === runnable } },
            step = {
                steps++
                afterStep()
            },
        )

        fun runPending() {
            val runnable = scheduled.removeAt(0).first
            runnable.run()
        }
    }
}
