package com.limelight

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceBindingStateTest {
    @Test
    fun successfulBindCanBeUnboundBeforeBinderArrives() {
        val state = ServiceBindingState()

        assertTrue(state.bind { true })

        assertTrue(state.consumeForUnbind())
        assertFalse(state.consumeForUnbind())
    }

    @Test
    fun binderLossDoesNotEraseSuccessfulBindingUntilUnbound() {
        val state = ServiceBindingState()
        state.bind { true }

        // Binder availability is deliberately not represented in this binding tracker.
        assertTrue(state.consumeForUnbind())
        assertFalse(state.consumeForUnbind())
    }

    @Test
    fun falseBindResultStillReleasesContextRegistrationExactlyOnce() {
        val state = ServiceBindingState()

        assertFalse(state.bind { false })

        assertTrue(state.consumeForUnbind())
        assertFalse(state.consumeForUnbind())
    }

    @Test
    fun aLaterSuccessfulBindingCanBeConsumedSeparately() {
        val state = ServiceBindingState()
        state.bind { true }
        assertTrue(state.consumeForUnbind())

        state.bind { true }

        assertTrue(state.consumeForUnbind())
    }

    @Test
    fun anExceptionBeforeRegistrationIsNotRecordedAsACompletedBind() {
        val state = ServiceBindingState()
        assertThrows(IllegalStateException::class.java) {
            state.bind { throw IllegalStateException("bind failed before registration") }
        }
        assertFalse(state.consumeForUnbind())
    }
}
