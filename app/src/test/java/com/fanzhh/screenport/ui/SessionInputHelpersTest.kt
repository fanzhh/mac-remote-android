package com.fanzhh.screenport.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionInputHelpersTest {
    @Test
    fun cursorSpotlightFlashesLargeAndShrinksToNormal() {
        val peak = cursorSpotlightVisual(0.20f)
        assertTrue("Cursor should start enlarged (>2x)", peak.cursorScale > 2.0f)
        assertTrue("Spotlight halo should be visible during flash", peak.haloAlpha > 0.2f)
        assertTrue("First pulse ring should be visible", peak.ring1Alpha > 0.2f)

        val secondFlash = cursorSpotlightVisual(0.45f)
        assertTrue("Second pulse ring should be active", secondFlash.ring2Alpha > 0.2f)

        val settling = cursorSpotlightVisual(0.80f)
        assertTrue("Cursor should shrink monotonically toward 1x", settling.cursorScale in 1.0f..1.8f)

        val done = cursorSpotlightVisual(1.0f)
        assertEquals(1.0f, done.cursorScale, 0.0001f)
        assertEquals(0.0f, done.haloAlpha, 0.0001f)
        assertEquals(0.0f, done.ring1Alpha, 0.0001f)
        assertEquals(0.0f, done.ring2Alpha, 0.0001f)
    }

    @Test
    fun scrollControllerCapsBacklogAndPreventsHighLatencyOvershoot() {
        val ctrl = LatencySafeScrollController(
            maxPendingSteps = 3,
            minIntervalMs = 55L,
            ackTimeoutMs = 360L,
            highLatencyThresholdMs = 110L,
        )

        // Rapid drag enqueues 20 down-steps, but backlog is hard-capped at 3.
        repeat(20) { ctrl.enqueue(-1) }
        assertEquals(-3, ctrl.pendingCount)

        // Initial dispatch sends at most 2 steps (default low-latency estimate).
        assertEquals(-2, ctrl.pollDispatch(1000L))
        assertEquals(-1, ctrl.pendingCount)
        assertTrue(ctrl.isWaitingForAck)

        // High-latency link: 200ms later, no frame arrived yet -> MUST NOT send more!
        assertEquals(0, ctrl.pollDispatch(1200L))
        assertEquals(-1, ctrl.pendingCount)

        // Frame finally arrives after 280ms -> smoothed latency rises above 110ms.
        ctrl.onFrameArrived(1280L)
        assertFalse(ctrl.isWaitingForAck)

        // Now enqueue 3 more steps and verify high-latency mode steps conservatively 1 at a time.
        ctrl.enqueue(-1)
        ctrl.enqueue(-1)
        assertEquals(-1, ctrl.pollDispatch(1300L))
        // Still waiting for next frame ack before sending another step:
        assertEquals(0, ctrl.pollDispatch(1400L))
    }

    @Test
    fun scrollControllerClearsOppositeDirectionAndCancelsImmediatelyOnLift() {
        val ctrl = LatencySafeScrollController()
        ctrl.enqueue(-1)
        ctrl.enqueue(-1)
        assertEquals(-2, ctrl.pendingCount)

        // Reversing direction immediately discards stale downward backlog.
        ctrl.enqueue(+1)
        assertEquals(1, ctrl.pendingCount)

        // Lifting finger immediately cancels remaining unsent steps.
        ctrl.cancel()
        assertEquals(0, ctrl.pendingCount)
        assertEquals(0, ctrl.pollDispatch(5000L))
    }

    @Test
    fun scrollControllerFallsBackAfterAckTimeoutWhenAtPageBoundary() {
        val ctrl = LatencySafeScrollController(ackTimeoutMs = 360L)
        ctrl.enqueue(-1)
        ctrl.enqueue(-1)
        ctrl.enqueue(-1)
        assertEquals(-2, ctrl.pollDispatch(1000L))
        // Before ack timeout -> blocked
        assertEquals(0, ctrl.pollDispatch(1300L))
        // After ack timeout (e.g. already at page bottom, no frame change) -> unlocks conservatively 1 step
        assertEquals(-1, ctrl.pollDispatch(1370L))
    }
}
