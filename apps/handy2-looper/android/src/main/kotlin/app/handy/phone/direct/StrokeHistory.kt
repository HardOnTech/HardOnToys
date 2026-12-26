package app.handy.phone.direct

import java.util.ArrayDeque
import java.util.ArrayList

/** Shared by the Bluetooth worker and the graph. Only acknowledged targets enter the trace. */
class StrokeHistory {
    data class Sample(val timeMs: Long, val position: Double, val paused: Boolean)

    private val samples: ArrayDeque<Sample> = ArrayDeque()

    data class Measurement(val timeMs: Long, val position: Double)

    private val measured: ArrayDeque<Measurement> = ArrayDeque()

    @Synchronized
    fun measurements(): List<Measurement> {
        return ArrayList(measured)
    }

    @Synchronized
    fun clearMeasurements() {
        measured.clear()
    }

    // Map the device playback clock into the same window as the queued targets.
    @Synchronized
    fun measure(elapsed: Int, value: Double): Boolean {
        if (
            paused ||
                elapsed < 0 ||
                elapsed > previousTarget ||
                !(value).isFinite() ||
                value < 0 ||
                value > 1
        ) {
            return false
        }
        val time: Long = timeMs - previousTarget + elapsed
        if (
            time < timeMs - WINDOW_MS ||
                (measured.isNotEmpty() && time <= measured.getLast().timeMs)
        ) {
            return false
        }
        measured.addLast(Measurement(time, value))
        return true
    }

    private var position: Double = 0.5
    private var paused: Boolean = true
    private var previousTarget: Int = -1
    private var timeMs: Long = 0L

    @Synchronized
    fun hasTarget(): Boolean = previousTarget >= 0

    @Synchronized
    fun position(): Double {
        return position
    }

    @Synchronized
    fun paused(): Boolean {
        return paused
    }

    @Synchronized
    fun samples(): List<Sample> {
        return ArrayList(samples)
    }

    @Synchronized
    fun update(initialPosition: Double, playing: Boolean) {
        if (previousTarget < 0) {
            position = initialPosition
        }
        if (!playing && !paused) {
            add(PAUSE_STEP_MS, true)
        }
        paused = !playing
    }

    @Synchronized
    fun acknowledged(batch: List<MotionEngine.Point>) {
        for (point in batch) {
            // HSP timestamps restart at zero when the device is prepared again.
            val delta: Int =
                (if (point.t > previousTarget && previousTarget >= 0) point.t - previousTarget
                else 20)
            paused = false
            previousTarget = point.t
            position = Rpc.positionPercent(point) / 100.0
            add(delta, false)
        }
    }

    @Synchronized
    fun samplePaused() {
        if (paused) {
            add(PAUSE_STEP_MS, true)
        }
    }

    private fun add(delta: Int, hold: Boolean) {
        timeMs += delta
        samples.addLast(Sample(timeMs, position, hold))
        while (measured.isNotEmpty() && measured.getFirst().timeMs < timeMs - WINDOW_MS) {
            measured.removeFirst()
        }
        while (samples.getFirst().timeMs < timeMs - WINDOW_MS) {
            samples.removeFirst()
        }
    }

    companion object {
        const val WINDOW_MS: Int = 2400

        fun graphX(ageMs: Long, left: Float, right: Float, leftHand: Boolean): Float {
            val distance = ageMs * ((right - left) / WINDOW_MS)
            return if (leftHand) left + distance else right - distance
        }
        const val PAUSE_STEP_MS: Int = 100
    }
}
