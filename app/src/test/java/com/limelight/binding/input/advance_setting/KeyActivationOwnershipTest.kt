package com.limelight.binding.input.advance_setting

import org.junit.Assert.*
import org.junit.Test

class KeyActivationOwnershipTest {
    @Test fun confirmationRequiresMatchingPressAndTarget() {
        val owner = KeyActivationOwnership<Any>()
        val first = Any(); val second = Any()
        assertFalse(owner.up(1, 96, 10, first, false))
        owner.down(1, 96, 10, first, 0)
        assertFalse(owner.up(2, 96, 10, first, false))
        assertFalse(owner.up(1, 96, 10, second, false))
        owner.down(1, 96, 20, first, 0)
        assertTrue(owner.up(1, 96, 20, first, false))
        assertFalse(owner.up(1, 96, 20, first, false))
    }

    @Test fun canceledAndFocusRetiredPressesNeverActivate() {
        val owner = KeyActivationOwnership<Any>(); val target = Any()
        owner.down(1, 96, 10, target, 0)
        assertFalse(owner.up(1, 96, 10, target, true))
        owner.down(1, 96, 20, target, 0)
        owner.clear()
        assertFalse(owner.up(1, 96, 20, target, false))
    }

    @Test fun lateReleaseAndRepeatsDoNotReplaceNewOwner() {
        val owner = KeyActivationOwnership<Any>(); val target = Any()
        owner.down(1, 96, 20, target, 0)
        owner.down(1, 96, 20, Any(), 1)
        assertFalse(owner.up(1, 96, 10, target, false))
        assertTrue(owner.up(1, 96, 20, target, false))
    }

    @Test fun devicesAndConfirmationKeysRetainIndependentPresses() {
        val owner = KeyActivationOwnership<Any>()
        val first = Any(); val second = Any(); val third = Any()
        owner.down(1, 96, 10, first, 0)
        owner.down(2, 96, 11, second, 0)
        owner.down(1, 66, 12, third, 0)

        assertTrue(owner.up(2, 96, 11, second, false))
        assertTrue(owner.up(1, 66, 12, third, false))
        assertTrue(owner.up(1, 96, 10, first, false))
    }

    @Test fun releaseOnAnotherTargetRetiresTheOriginalPress() {
        val owner = KeyActivationOwnership<Any>()
        val original = Any()
        owner.down(1, 96, 10, original, 0)

        assertFalse(owner.up(1, 96, 10, Any(), false))
        assertFalse(owner.up(1, 96, 10, original, false))
    }

    @Test fun unmatchedNewerReleaseRetiresAStalePress() {
        val owner = KeyActivationOwnership<Any>(); val target = Any()
        owner.down(1, 96, 10, target, 0)

        assertFalse(owner.up(1, 96, 20, target, false))
        assertFalse(owner.up(1, 96, 10, target, false))
    }
}
