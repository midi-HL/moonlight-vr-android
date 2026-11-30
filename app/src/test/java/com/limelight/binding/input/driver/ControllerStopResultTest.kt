package com.limelight.binding.input.driver

import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.CopyOnWriteArrayList
import com.limelight.utils.CompletionSignal
import org.junit.Assert.*
import org.junit.Test

class ControllerStopResultTest {
    private val listener = Proxy.newProxyInstance(
        ControllerDriverListener::class.java.classLoader,
        arrayOf(ControllerDriverListener::class.java)
    ) { _, _, _ -> null } as ControllerDriverListener

    private inner class Controller(val failRelease: Boolean) : AbstractController(1, listener, 1, 2) {
        var closed = false
        override fun start() = true
        override fun stop() {
            releaseUsbResource { check(!failRelease) { "interface release failed" } }
            releaseUsbResource { closed = true }
        }
        override fun rumble(lowFreqMotor: Short, highFreqMotor: Short) = Unit
        override fun rumbleTriggers(leftTrigger: Short, rightTrigger: Short) = Unit
    }

    @Test fun releaseFailureReachesLeaseDespiteCompletedStopCallback() {
        val controller = Controller(true)
        val stop = CompletionSignal()
        val registry = UsbForwardingReservations()
        val lease = registry.reserve("usb/a")
        lease.awaitStops(listOf(stop))
        controller.stopWithResult { result ->
            result.fold({ stop.complete() }, { stop.completeExceptionally(it) })
        }
        assertTrue(controller.closed)
        assertTrue(lease.ready.isFailed)
        assertFalse(lease.canRestore())
        assertTrue(registry.contains("usb/a"))
    }

    @Test fun successfulTransportReleaseReportsSuccess() {
        val controller = Controller(false)
        var succeeded = false
        controller.stopWithResult { succeeded = it.isSuccess }
        assertTrue(controller.closed)
        assertTrue(succeeded)
    }

    @Test fun concurrentHandoffWaitersSeeTheFirstStopsFinalReleaseFailure() {
        val entered = CountDownLatch(1)
        val allowClose = CountDownLatch(1)
        val results = CopyOnWriteArrayList<Result<Unit>>()
        val controller = object : AbstractController(1, listener, 1, 2) {
            val lifecycle = ControllerStopLifecycle()
            override fun start() = true
            override fun stop() = stopAndThen {}
            override fun stopAndThen(onStopped: () -> Unit) = lifecycle.stop({ failure ->
                failure?.let(::recordStopFailure)
                onStopped()
            }) {
                entered.countDown()
                check(allowClose.await(2, TimeUnit.SECONDS))
                releaseUsbResource { error("connection close failed") }
            }
            override fun rumble(lowFreqMotor: Short, highFreqMotor: Short) = Unit
            override fun rumbleTriggers(leftTrigger: Short, rightTrigger: Short) = Unit
        }
        val worker = Thread { controller.stopWithResult(results::add) }
        try {
            worker.start()
            assertTrue(entered.await(2, TimeUnit.SECONDS))
            controller.stopWithResult(results::add)
            assertTrue(results.isEmpty())
            allowClose.countDown()
            worker.join(2000)
            assertFalse(worker.isAlive)
            controller.stopWithResult(results::add)
            assertEquals(3, results.size)
            assertTrue(results.all { it.exceptionOrNull()?.message == "connection close failed" })
        } finally {
            allowClose.countDown()
            worker.join(2000)
        }
    }
}
