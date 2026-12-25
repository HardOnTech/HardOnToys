package app.handy.phone.direct

import java.util.ArrayList

/** Coalesce straight runs before RPC rounds positions to whole percentages. */
class BlePointReducer {
    private val pending: MutableList<MotionEngine.Point> = ArrayList()
    private var anchor: MotionEngine.Point? = null

    fun reset() {
        anchor = null
        pending.clear()
    }

    fun emittedTime(): Int {
        return anchor?.t ?: -20
    }

    fun add(next: MotionEngine.Point, gap: Int, output: MutableList<MotionEngine.Point>) {
        if (anchor == null) {
            output.add(next)
            anchor = next
            return
        }
        if (pending.isNotEmpty() && (next.t - checkNotNull(anchor).t > gap || !straightTo(next))) {
            flush(output)
        }
        pending.add(next)
        val elapsed: Int = next.t - checkNotNull(anchor).t
        // A rounded position change alone is not a bend in the recorded ramp.
        if (elapsed >= gap || (elapsed >= SHORT_GAP_MS && !extendingRamp(gap))) {
            flush(output)
        }
    }

    fun extendingRamp(gap: Int): Boolean {
        if (gap <= SHORT_GAP_MS || pending.isEmpty()) {
            return false
        }
        val start = checkNotNull(anchor)
        val last = pending.last()
        val distance: Double = Math.abs(last.position - start.position)
        val duration: Int = last.t - start.t
        return duration < gap &&
            distance > HOLD_EPSILON &&
            distance <= MAX_RAMP_SPEED * duration / 1000.0
    }

    private fun straightTo(next: MotionEngine.Point): Boolean {
        val start = checkNotNull(anchor)
        val last = pending.last()
        // Keep both ends of a hold, even when a reversal is smaller than the tolerance.
        if (direction(last.position - start.position) != direction(next.position - last.position)) {
            return false
        }
        for (p in pending) {
            val fraction: Double = ((p.t - start.t)).toDouble() / (next.t - start.t)
            val expected: Double = start.position + fraction * (next.position - start.position)
            if (Math.abs(expected - p.position) > MAX_ERROR) {
                return false
            }
        }
        return true
    }

    fun flush(output: MutableList<MotionEngine.Point>) {
        if (pending.isEmpty()) {
            return
        }
        anchor = pending[pending.size - 1]
        pending.clear()
        output.add(requireNotNull(anchor))
    }

    companion object {
        const val SHORT_GAP_MS: Int = 160
        const val MAX_GAP_MS: Int = 2000
        private const val MAX_RAMP_SPEED: Double = 0.5
        private val HOLD_EPSILON: Double = 1e-10
        private const val MAX_ERROR: Double = 0.0005

        // Fine 20 ms steps through 200 ms, then 100 ms steps up to two seconds.
        fun gapAt(progress: Int): Int {
            return (if (progress < 10) (progress + 1) * 20 else 200 + (progress - 9) * 100)
        }

        fun progressFor(gap: Int): Int {
            return (if (gap <= 200) gap / 20 - 1 else 9 + (gap - 200) / 100)
        }

        private fun direction(difference: Double): Int {
            return (if (Math.abs(difference) <= HOLD_EPSILON) 0
            else (if (difference > 0) 1 else -1))
        }
    }
}
