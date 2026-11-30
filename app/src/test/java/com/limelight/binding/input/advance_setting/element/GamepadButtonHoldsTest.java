package com.limelight.binding.input.advance_setting.element;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class GamepadButtonHoldsTest {
    @Test public void releasingOneElementPreservesTheOtherElementHoldingTheSameButton() {
        GamepadButtonHolds holds = new GamepadButtonHolds();
        Object first = new Object();
        Object second = new Object();
        assertEquals(1, holds.set(first, 1, true));
        assertEquals(1, holds.set(second, 1, true));
        assertEquals(1, holds.set(first, 1, false));
        assertEquals(0, holds.set(second, 1, false));
    }

    @Test public void repeatsAndUnmatchedReleasesDoNotChangeOtherOwners() {
        GamepadButtonHolds holds = new GamepadButtonHolds();
        Object first = new Object();
        Object second = new Object();
        holds.set(first, 3, true);
        holds.set(first, 3, true);
        assertEquals(7, holds.set(second, 4, true));
        assertEquals(7, holds.set(new Object(), 1, false));
        assertEquals(4, holds.set(first, 3, false));
        holds.clear();
        assertEquals(0, holds.set(second, 4, false));
    }
}
