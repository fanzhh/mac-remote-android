package com.fanzhh.screenport.ui

import kotlin.math.abs
import kotlin.math.sign

/** Visual parameters for the connect-time cursor spotlight/flash intro animation. */
data class CursorSpotlightVisual(
    val cursorScale: Float,
    val haloAlpha: Float,
    val haloRadiusDp: Float,
    val ring1Alpha: Float,
    val ring1RadiusDp: Float,
    val ring2Alpha: Float,
    val ring2RadiusDp: Float,
)

/**
 * Computes the big-cursor flash-and-shrink animation over normalized [progress] in `[0f, 1f]`.
 *
 * - `0.00..0.55`: Large cursor (~2.4x) with two bright expanding pulse rings so users spot
 *   the centered cursor immediately after connecting.
 * - `0.55..1.00`: Smoothly eases back to `1.0x` normal pointer size.
 */
fun cursorSpotlightVisual(progress: Float): CursorSpotlightVisual {
    val p = progress.coerceIn(0f, 1f)
    if (p >= 1f) {
        return CursorSpotlightVisual(
            cursorScale = 1f,
            haloAlpha = 0f,
            haloRadiusDp = 0f,
            ring1Alpha = 0f,
            ring1RadiusDp = 0f,
            ring2Alpha = 0f,
            ring2RadiusDp = 0f,
        )
    }

    val scale = when {
        p < 0.14f -> 1.5f + (p / 0.14f) * 0.95f
        p < 0.30f -> 2.45f - ((p - 0.14f) / 0.16f) * 0.25f
        p < 0.46f -> 2.20f + ((p - 0.30f) / 0.16f) * 0.22f
        p < 0.56f -> 2.42f
        else -> {
            val t = ((p - 0.56f) / 0.44f).coerceIn(0f, 1f)
            val eased = 1f - (1f - t) * (1f - t) * (1f - t)
            2.42f - eased * 1.42f
        }
    }

    val haloAlpha = when {
        p < 0.56f -> 0.34f
        else -> 0.34f * (1f - ((p - 0.56f) / 0.44f))
    }.coerceIn(0f, 1f)
    val haloRadius = 16f + (scale - 1f) * 14f

    fun pulseRing(start: Float, end: Float): Pair<Float, Float> {
        if (p < start || p > end) return 0f to 0f
        val t = ((p - start) / (end - start)).coerceIn(0f, 1f)
        val alpha = (1f - t) * 0.92f
        val radius = 14f + t * 38f
        return alpha to radius
    }

    val (r1a, r1r) = pulseRing(0.02f, 0.46f)
    val (r2a, r2r) = pulseRing(0.28f, 0.76f)

    return CursorSpotlightVisual(
        cursorScale = scale,
        haloAlpha = haloAlpha,
        haloRadiusDp = haloRadius,
        ring1Alpha = r1a,
        ring1RadiusDp = r1r,
        ring2Alpha = r2a,
        ring2RadiusDp = r2r,
    )
}

/**
 * Closed-loop, latency-aware scroll step pacer that prevents runaway scroll overshoot
 * when remote desktop round-trip latency is high.
 *
 * Sign convention: positive steps = scroll UP (RFB wheel button 4 / mask 8);
 * negative steps = scroll DOWN (RFB wheel button 5 / mask 16).
 */
class LatencySafeScrollController(
    private val maxPendingSteps: Int = 3,
    private val minIntervalMs: Long = 55L,
    private val ackTimeoutMs: Long = 360L,
    private val highLatencyThresholdMs: Long = 110L,
) {
    private val lock = Any()
    private var pendingSteps: Int = 0
    private var inFlightUnacked: Boolean = false
    private var lastDispatchAtMs: Long = 0L
    private var smoothedLatencyMs: Long = 80L

    /** Enqueues discrete signed scroll steps (+1 up, -1 down), bounded to prevent backlog buildup. */
    fun enqueue(deltaSteps: Int) {
        if (deltaSteps == 0) return
        synchronized(lock) {
            // Reversing direction immediately discards stale opposite-direction backlog.
            if (pendingSteps != 0 && pendingSteps.sign != deltaSteps.sign) {
                pendingSteps = 0
            }
            pendingSteps = (pendingSteps + deltaSteps).coerceIn(-maxPendingSteps, maxPendingSteps)
        }
    }

    /** Called when a fresh framebuffer update arrives from the Mac, acknowledging prior scroll. */
    fun onFrameArrived(nowMs: Long) {
        synchronized(lock) {
            if (inFlightUnacked) {
                val sample = (nowMs - lastDispatchAtMs).coerceIn(30L, 800L)
                smoothedLatencyMs = ((smoothedLatencyMs * 3L) + sample) / 4L
                inFlightUnacked = false
            }
        }
    }

    /**
     * Polls how many signed scroll steps should be sent on the wire right now.
     * Returns `0` if waiting for frame ack or pacing interval.
     */
    fun pollDispatch(nowMs: Long): Int = synchronized(lock) {
        if (pendingSteps == 0) return 0
        val elapsed = nowMs - lastDispatchAtMs
        if (lastDispatchAtMs != 0L && elapsed < minIntervalMs) return 0
        if (inFlightUnacked) {
            if (elapsed < ackTimeoutMs) return 0
            // Ack timed out (e.g., already at top/bottom of page or very slow link):
            // treat latency as high so we step conservatively 1 click at a time.
            smoothedLatencyMs = maxOf(smoothedLatencyMs, ackTimeoutMs)
            inFlightUnacked = false
        }
        val maxBatch = if (smoothedLatencyMs <= highLatencyThresholdMs) 2 else 1
        val count = minOf(abs(pendingSteps), maxBatch)
        val signed = if (pendingSteps > 0) count else -count
        pendingSteps -= signed
        lastDispatchAtMs = nowMs
        inFlightUnacked = true
        signed
    }

    /** Returns delay in ms until the next poll should run, or `null` if nothing is pending. */
    fun nextPollDelayMs(nowMs: Long): Long? = synchronized(lock) {
        if (pendingSteps == 0) return null
        val elapsed = if (lastDispatchAtMs == 0L) Long.MAX_VALUE else (nowMs - lastDispatchAtMs)
        val waitForInterval = (minIntervalMs - elapsed).coerceAtLeast(0L)
        val waitForAck = if (inFlightUnacked) (ackTimeoutMs - elapsed).coerceAtLeast(0L) else 0L
        maxOf(waitForInterval, waitForAck).coerceAtLeast(16L)
    }

    /** Immediately cancels any unsent scroll steps (called on finger lift or disconnect). */
    fun cancel() {
        synchronized(lock) {
            pendingSteps = 0
        }
    }

    /** Resets all state on connection teardown. */
    fun reset() {
        synchronized(lock) {
            pendingSteps = 0
            inFlightUnacked = false
            lastDispatchAtMs = 0L
            smoothedLatencyMs = 80L
        }
    }

    val isWaitingForAck: Boolean
        get() = synchronized(lock) { inFlightUnacked && pendingSteps != 0 }

    val pendingCount: Int
        get() = synchronized(lock) { pendingSteps }
}
