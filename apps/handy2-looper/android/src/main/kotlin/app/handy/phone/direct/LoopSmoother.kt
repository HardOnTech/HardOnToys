package app.handy.phone.direct

import java.util.ArrayList
import java.util.Arrays
import java.util.Collections
import java.util.PriorityQueue

object LoopSmoother {
    private const val WINDOW: Int = 11
    private const val ITERATIONS: Int = 400

    fun smooth(points: List<MotionEngine.Point>): List<MotionEngine.Point> {
        val checked: List<MotionEngine.Point> = LoopLibrary.validate(points)
        val n: Int = checked.size - 1
        if (n == 1) {
            return checked
        }
        val source = DoubleArray(n)
        var min = 1.0
        var max = 0.0
        for (i in 0 until n) {
            source[i] = checked.get(i).position
            min = Math.min(min, source[i])
            max = Math.max(max, source[i])
        }
        var estimate: DoubleArray = source.clone()
        val extrapolated: DoubleArray = source.clone()
        val curvature = DoubleArray(n)
        var next = DoubleArray(n)
        var momentum = 1.0
        for (iteration in 0 until ITERATIONS) {
            for (i in 0 until n) {
                curvature[i] =
                    extrapolated[(i + 1) % n] - 2 * extrapolated[i] + extrapolated[(i + n - 1) % n]
            }
            val nextMomentum: Double = (1 + Math.sqrt(1 + 4 * momentum * momentum)) / 2
            val factor: Double = (momentum - 1) / nextMomentum
            for (i in 0 until n) {
                val gradient: Double =
                    curvature[(i + 1) % n] - 2 * curvature[i] +
                        curvature[(i + n - 1) % n] +
                        0.1 * (extrapolated[i] - source[i])
                var low: Double = Math.max(min, source[i] - 0.02)
                var high: Double = Math.min(max, source[i] + 0.02)
                next[i] = Math.max(low, Math.min(high, extrapolated[i] - gradient / 16.1))
                extrapolated[i] = next[i] + factor * (next[i] - estimate[i])
            }
            val swap: DoubleArray = estimate
            estimate = next
            next = swap
            momentum = nextMomentum
        }
        flattenHolds(estimate)
        val result: MutableList<MotionEngine.Point> = ArrayList(checked.size)
        for (i in 0..n) {
            result.add(MotionEngine.Point(i * 20, estimate[i % n]))
        }
        return LoopLibrary.validate(result)
    }

    private fun flattenHolds(values: DoubleArray) {
        val n: Int = values.size
        val clusters: MutableList<Hold> = ArrayList()
        for (start in 0..n - WINDOW) {
            var low = 1.0
            var high = 0.0
            var weighted = 0.0
            for (i in 0 until WINDOW) {
                val value: Double = values[start + i]
                low = Math.min(low, value)
                high = Math.max(high, value)
                weighted += (i - 5) * value
            }
            val slope: Double = weighted / 2.2
            if (high - low > 0.035 || Math.abs(slope) > 0.1) {
                continue
            }
            val level: Double = median(values, start, start + WINDOW)
            val last: Hold? = (if (clusters.isEmpty()) null else clusters.get(clusters.size - 1))
            if (
                last != null && start <= last.end && Math.abs(level - last.levels.median()) <= 0.02
            ) {
                last.end = Math.max(last.end, start + WINDOW)
                last.levels.add(level)
            } else {
                clusters.add(Hold(start, start + WINDOW, level))
            }
        }
        val baseline: DoubleArray = values.clone()
        var previousEnd = 0
        for (cluster in clusters) {
            val level: Double = median(baseline, cluster.start, cluster.end)
            var start: Int = cluster.start
            var end: Int = cluster.end
            while (start > 0 && Math.abs(baseline[start - 1] - level) <= 0.05) {
                start--
            }
            while (end < n && Math.abs(baseline[end] - level) <= 0.05) {
                end++
            }
            start = Math.max(start, previousEnd)
            if (end - start < WINDOW) {
                continue
            }
            previousEnd = end
            val fade: Int = Math.min(5, (end - start) / 3)
            for (i in start until end) {
                var weight: Double =
                    Math.min(
                        1.0,
                        Math.min(((i - start)).toDouble() / fade, ((end - 1 - i)).toDouble() / fade),
                    )
                weight = weight * weight * (3 - 2 * weight)
                values[i] = baseline[i] * (1 - weight) + level * weight
            }
        }
    }

    private fun median(values: DoubleArray, start: Int, end: Int): Double {
        val copy: DoubleArray = Arrays.copyOfRange(values, start, end)
        Arrays.sort(copy)
        val middle: Int = copy.size / 2
        return (if (copy.size % 2 == 0) (copy[middle - 1] + copy[middle]) / 2 else copy[middle])
    }

    private class Hold {
        val start: Int
        var end = 0
        val levels = RunningMedian()

        constructor(start: Int, end: Int, level: Double) {
            this.start = start
            this.end = end
            levels.add(level)
        }
    }

    private class RunningMedian {
        val lower: PriorityQueue<Double> = PriorityQueue(Collections.reverseOrder())
        val upper: PriorityQueue<Double> = PriorityQueue()

        fun add(value: Double) {
            if (lower.isEmpty() || value <= lower.element()) {
                lower.add(value)
            } else {
                upper.add(value)
            }
            if (lower.size > upper.size + 1) {
                upper.add(lower.remove())
            }
            if (upper.size > lower.size) {
                lower.add(upper.remove())
            }
        }

        fun median(): Double {
            return (if (lower.size == upper.size) (lower.element() + upper.element()) / 2
            else lower.element())
        }
    }
}
