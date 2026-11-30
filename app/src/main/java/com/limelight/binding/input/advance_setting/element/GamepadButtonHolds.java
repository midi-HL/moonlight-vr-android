package com.limelight.binding.input.advance_setting.element;

import java.util.IdentityHashMap;
import java.util.Map;

/** Aggregates independent Crown action handlers before publishing the shared gamepad state. */
final class GamepadButtonHolds {
    private final Map<Object, Integer> owners = new IdentityHashMap<>();

    synchronized short set(Object owner, int buttons, boolean down) {
        if (down) owners.put(owner, buttons);
        else owners.remove(owner);
        int held = 0;
        for (int value : owners.values()) held |= value;
        return (short) held;
    }

    synchronized void clear() {
        owners.clear();
    }
}
