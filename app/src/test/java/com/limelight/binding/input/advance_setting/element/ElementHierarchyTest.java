package com.limelight.binding.input.advance_setting.element;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class ElementHierarchyTest {
    private static final class Node { final List<Node> children = new ArrayList<>(); }

    @Test public void rejectsSelfAndIndirectCyclesButAllowsSharedChildren() {
        Node first = new Node();
        Node second = new Node();
        Node third = new Node();
        first.children.add(second);
        second.children.add(third);
        assertTrue(ElementHierarchy.wouldCreateCycle(first, first, node -> node.children));
        assertTrue(ElementHierarchy.wouldCreateCycle(third, first, node -> node.children));
        assertFalse(ElementHierarchy.wouldCreateCycle(first, third, node -> node.children));
    }

    @Test public void savesEachElementOnceEvenWhenAnExistingGraphContainsACycle() {
        Node first = new Node();
        Node second = new Node();
        Node shared = new Node();
        first.children.addAll(Arrays.asList(second, shared));
        second.children.addAll(Arrays.asList(first, shared));
        List<Node> saved = new ArrayList<>();
        ElementHierarchy.visitOnce(first, node -> node.children, saved::add);
        assertEquals(Arrays.asList(first, second, shared), saved);
    }

    @Test public void aPreexistingUnrelatedCycleDoesNotPreventAnAcyclicAddition() {
        Node parent = new Node();
        Node first = new Node();
        Node second = new Node();
        first.children.add(second);
        second.children.add(first);
        assertFalse(ElementHierarchy.wouldCreateCycle(parent, first, node -> node.children));
    }
}
