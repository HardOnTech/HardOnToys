package app.handy.phone.direct

import app.handy.phone.direct.MotionEngine.Point
import java.util.ArrayList

/** Redistribute time within a sweep. Holds, turns and the loop seam stay fixed. */
object LoopTiming {
    fun retime(points: List<Point>, floor: Int, speed: Int, range: Int): List<Point> {
        if (floor == 0 || points.size < 3) {
            return points
        }
        // Logical distance * stroke range gives percentage points of physical travel.
        // Timestamps run at speed/100 of wall time.
        val msPerUnit: Double = 10.0 * range * speed / floor
        val frame: Int = Math.max(1, (Math.ceil(speed * 0.2)).toInt())
        val result: MutableList<Point> = ArrayList(points)
        val adjustment = DoubleArray(points.size)
        var start = 0
        while (start + 1 < points.size) {
            var end: Int = start + 1
            val direction: Int = direction(points, end)
            while (end + 1 < points.size && direction(points, end + 1) == direction) {
                end++
            }
            if (direction != 0 && end > start + 1) {
                var shorten = 0.0
                var lengthen = 0.0
                for (i in start + 1..end) {
                    val a: Point = points[i - 1]
                    val b: Point = points[i]
                    val duration: Int = b.t - a.t
                    val limit: Double = Math.abs(b.position - a.position) * msPerUnit
                    // Do not compress a small movement below one output frame.
                    val change: Double =
                        Math.max((Math.min(frame, duration)).toDouble(), limit) - duration
                    adjustment[i] = change
                    if (change < 0) {
                        shorten -= change
                    } else {
                        lengthen += change
                    }
                }
                val transfer: Double = Math.min(shorten, lengthen)
                if (transfer > 0) {
                    var shift = 0.0
                    for (i in start + 1 until end) {
                        val change: Double = adjustment[i]
                        shift += change * (transfer / ((if (change < 0) shorten else lengthen)))
                        val p: Point = points[i]
                        val t: Int = p.t + (Math.round(shift)).toInt()
                        if (t != p.t) {
                            result.set(i, Point(t, p.position))
                        }
                    }
                }
            }
            start = end
        }
        return result
    }

    private fun direction(points: List<Point>, i: Int): Int {
        val delta: Double = points[i].position - points[i - 1].position
        return (if (Math.abs(delta) < 1e-10) 0 else (if (delta > 0) 1 else -1))
    }
}
