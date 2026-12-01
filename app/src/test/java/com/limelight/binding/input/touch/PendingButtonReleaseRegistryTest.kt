package com.limelight.binding.input.touch

import com.limelight.nvstream.input.MouseButtonPacket
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingButtonReleaseRegistryTest {
    @Test
    fun bothTouchModesRetireDelayedReleasesBeforeStartingANewGesture() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first(File::isDirectory)
        val absolute = File(root, "com/limelight/binding/input/touch/AbsoluteTouchContext.kt").readText()
        val relative = File(root, "com/limelight/binding/input/touch/RelativeTouchContext.kt").readText()
        for (source in listOf(absolute, relative)) {
            assertTrue(source.contains("PendingButtonReleaseRegistry("))
            assertTrue(source.contains("post = { handler.postDelayed(it, 100) }"))
            assertTrue(source.contains("remove = { handler.removeCallbacks(it) }"))
            assertTrue(source.contains("pendingButtonReleases.schedule("))
        }
        val absoluteDown = absolute.substringAfter("override fun touchDownEvent(").substringBefore("private fun distanceExceeds")
        assertTrue(absoluteDown.indexOf("pendingButtonReleases.drain()") < absoluteDown.indexOf("startTapDownTimer()"))
        val relativeDown = relative.substringAfter("override fun touchDownEvent(").substringBefore("override fun touchUpEvent(")
        assertTrue(relativeDown.indexOf("cancelDelayedButtonUps()") < relativeDown.indexOf("startDragTimer()"))
        assertTrue(absolute.contains("conn.sendMouseButtonUp(button)\n            confirmedTap = false"))
    }

    private class Fixture {
        val queued = mutableListOf<Runnable>()
        val events = mutableListOf<String>()
        val registry = PendingButtonReleaseRegistry(
            post = { queued.add(it) },
            remove = { queued.remove(it) },
            release = { events += "UP:$it" }
        )
        fun down(button: Byte) { events += "DOWN:$button" }
    }

    @Test
    fun oldTapReleaseCannotReleaseTheNextDrag() {
        val f = Fixture()
        val left = MouseButtonPacket.BUTTON_LEFT
        f.down(left)
        f.registry.schedule(left)
        val oldCallback = f.queued.single()

        f.registry.drain() // touchDownEvent retires the previous tap first
        f.down(left) // new gesture begins its drag
        oldCallback.run() // even a retained stale callback must be harmless

        assertEquals(listOf("DOWN:$left", "UP:$left", "DOWN:$left"), f.events)
        assertEquals(0, f.queued.size)
    }

    @Test
    fun oldCallbackCannotConsumeANewerClickRelease() {
        val f = Fixture()
        val left = MouseButtonPacket.BUTTON_LEFT
        f.registry.schedule(left)
        val old = f.queued.single()
        f.registry.drain()
        f.registry.schedule(left)
        val current = f.queued.single()

        old.run()
        assertEquals(listOf("UP:$left"), f.events)
        current.run()
        current.run()
        f.registry.drain()
        assertEquals(listOf("UP:$left", "UP:$left"), f.events)
    }

    @Test
    fun cancellationRetiresOnlyItsButtonWithoutSendingAnExtraRelease() {
        val f = Fixture()
        val left = MouseButtonPacket.BUTTON_LEFT
        val right = MouseButtonPacket.BUTTON_RIGHT
        f.registry.schedule(left)
        val oldLeft = f.queued.single()
        f.registry.schedule(right)

        f.registry.cancel(left)
        oldLeft.run()
        f.queued.single().run()
        f.registry.drain()

        assertEquals(listOf("UP:$right"), f.events)
    }
}
