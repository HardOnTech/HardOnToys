package app.handy.phone.direct

import java.util.ArrayDeque
import java.util.Deque

/** Queue budget for serialized Bluetooth writes and their acknowledgements. */
class BleQueueTiming {
    private val durations: Deque<Long> = ArrayDeque()
    private var lastSource: Long = Long.MIN_VALUE

    fun reset() {
        durations.clear()
        lastSource = Long.MIN_VALUE
    }

    fun acknowledge(durationMs: Long) {
        if (durationMs < 0) {
            throw IllegalArgumentException("Invalid Bluetooth request duration")
        }
        durations.addLast(durationMs)
        if (durations.size > 10) {
            durations.removeFirst()
        }
    }

    private fun slowestWrite(): Long {
        var slowest = 0L
        for (duration in durations) {
            slowest = Math.max(slowest, duration)
        }
        return slowest
    }

    fun needsRefill(elapsed: Int, sentThrough: Int): Boolean {
        return sentThrough - elapsed < slowestWrite() + JITTER_MARGIN_MS + GRID_MS
    }

    fun needsRefill(elapsed: Int, sentThrough: Int, recordedGap: Int): Boolean {
        return (recordedGap > 0 && sentThrough - elapsed < recordedReserve(recordedGap)) ||
            needsRefill(elapsed, sentThrough)
    }

    fun canSample(elapsed: Int, sentThrough: Int): Boolean {
        var slowest: Long = slowestWrite()
        return slowest <= 80 && sentThrough - elapsed >= 220 + slowest
    }

    fun lookAhead(): Int {
        var slowest: Long = slowestWrite()
        val budget: Long =
            Math.min(
                (MAX_QUEUE_MS).toLong(),
                Math.max((MIN_QUEUE_MS).toLong(), slowest + JITTER_MARGIN_MS),
            )
        return (((budget + GRID_MS - 1) / GRID_MS * GRID_MS)).toInt()
    }

    fun end(elapsed: Int, tail: Int): Int {
        if (elapsed < 0) {
            throw IllegalArgumentException("Invalid elapsed playback time")
        }
        if (elapsed > tail) {
            throw IllegalStateException("Bluetooth stream underrun; stopped")
        }
        return (elapsed + lookAhead()) / GRID_MS * GRID_MS
    }

    // Temperature reads continue when Android hides the graph. Keep the same
    // refill budget for them without enabling background position sampling.
    fun recordedGap(gap: Int, visible: Boolean, measuring: Boolean): Int =
        if (!visible || measuring || gap > BlePointReducer.SHORT_GAP_MS) gap else 0

    fun recordedEnd(elapsed: Int, sentThrough: Int, gap: Int): Int {
        return Math.max(
            end(elapsed, sentThrough),
            (elapsed / GRID_MS) * GRID_MS + recordedReserve(gap) + 140,
        )
    }

    fun sourceTime(playBase: Long, pointTime: Int, lookAhead: Int): Long {
        val next: Long = playBase + pointTime - lookAhead
        lastSource = Math.max(lastSource, next)
        return lastSource
    }

    companion object {
        private const val GRID_MS: Int = 20
        private const val MIN_QUEUE_MS: Int = 240
        private const val MAX_QUEUE_MS: Int = 600
        private const val JITTER_MARGIN_MS: Int = 100

        // Allow one following target to arrive before a 500 ms ramp starts.
        // Cap the extra reserve so a two-second interval cannot double the lag.
        private fun recordedReserve(gap: Int): Int {
            return Math.max(300, Math.min(gap, 500) + JITTER_MARGIN_MS + GRID_MS)
        }
    }
}
