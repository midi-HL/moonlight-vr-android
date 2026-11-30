package com.limelight

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamSurfaceOwnershipTest {
    @Test
    fun staleCallbacksCannotChangeOrRetireSelectedSurface() {
        val state = StreamSurfaceOwnership<Any>()
        val local = Any()
        val external = Any()

        assertFalse(state.onCreated(local))
        state.select(local)
        assertTrue(state.acceptsChange(local))
        assertFalse(state.onCreated(external))

        state.select(external)
        assertTrue(state.acceptsChange(external))
        assertFalse(state.acceptsChange(local))
        assertFalse(state.onDestroyed(local))
        assertTrue(state.acceptsChange(external))

        assertTrue(state.onDestroyed(external))
        assertFalse(state.acceptsChange(external))
    }

    @Test
    fun selectedOutputCanFallbackAfterExternalSurfaceRetires() {
        val state = StreamSurfaceOwnership<Any>()
        val local = Any()
        val external = Any()
        state.select(local)
        state.onCreated(local)
        state.select(external)
        state.onCreated(external)

        assertTrue(state.onDestroyed(external))
        assertFalse(state.acceptsChange(external))

        state.select(local)
        assertTrue(state.acceptsChange(local))
        assertFalse(state.onDestroyed(external))
    }

    @Test
    fun rejectedPresentationRestoresLocalOwnerBeforeItsLateCallbacks() {
        val state = StreamSurfaceOwnership<Any>()
        val local = Any()
        val rejected = Any()
        state.select(local)
        state.onCreated(local)
        state.select(rejected)
        state.onCreated(rejected)
        state.select(local)
        assertFalse(state.onDestroyed(rejected))
        assertTrue(state.acceptsChange(local))
    }

    @Test
    fun readinessIsPerHolderAndRepeatedDestructionDoesNotRepeatTeardown() {
        val state = StreamSurfaceOwnership<Any>()
        val holder = Any()
        assertTrue(state.select(holder))
        assertFalse(state.acceptsChange(holder))
        assertFalse(state.select(holder))
        assertTrue(state.onCreated(holder))
        assertTrue(state.onDestroyed(holder))
        assertFalse(state.onDestroyed(holder))
        assertTrue(state.onCreated(holder))
        assertTrue(state.acceptsChange(holder))
    }
}
