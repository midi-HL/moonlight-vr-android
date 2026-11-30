package com.limelight.binding.input.advance_setting.element;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/** Identity-based traversal also tolerates malformed existing configuration graphs. */
final class ElementHierarchy {
    private ElementHierarchy() { }

    static <T> boolean wouldCreateCycle(T parent, T child, Function<T, List<T>> children) {
        Set<T> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<T> pending = new ArrayDeque<>();
        pending.add(child);
        while (!pending.isEmpty()) {
            T current = pending.removeLast();
            if (current == parent) return true;
            if (visited.add(current)) pending.addAll(children.apply(current));
        }
        return false;
    }

    static <T> void visitOnce(T root, Function<T, List<T>> children, Consumer<T> visitor) {
        Set<T> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<T> pending = new ArrayDeque<>();
        pending.add(root);
        while (!pending.isEmpty()) {
            T current = pending.removeLast();
            if (!visited.add(current)) continue;
            visitor.accept(current);
            List<T> descendants = children.apply(current);
            for (int index = descendants.size() - 1; index >= 0; index--) {
                pending.add(descendants.get(index));
            }
        }
    }
}
