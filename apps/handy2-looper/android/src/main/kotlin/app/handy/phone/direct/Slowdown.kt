package app.handy.phone.direct

import java.util.Random
import kotlin.math.roundToInt

/** Single-use playback envelope. Driven by the service clock, with no delayed callbacks. */
internal class Slowdown(private val random: Random = Random()) {
    enum class Mode { Idle, Waiting, Slowing, Slow, Finishing }

    @Volatile var mode = Mode.Idle
        private set
    var original = 100
        private set
    private var target = 25
    private var start = 0L
    private var anchor = 0.0

    fun arm(now: Long, speed: Int, low: Int, high: Int, goal: Int) {
        require(low in 1..300 && high in low..300 && goal in 25..100)
        original = speed
        target = minOf(speed, goal)
        start = now + low * 1000L + random.nextInt((high - low) * 1000 + 1)
        mode = Mode.Waiting
    }

    fun finish(now: Long, speed: Int, position: Double) {
        original = speed
        target = 25
        start = now
        anchor = position
        mode = Mode.Finishing
    }

    private fun fraction(now: Long): Double {
        val duration = if (mode == Mode.Finishing) 4000.0 else 2000.0
        val t = ((now - start) / duration).coerceIn(0.0, 1.0)
        return t * t * (3 - 2 * t)
    }

    fun speed(now: Long): Int {
        check(mode != Mode.Idle)
        val f = fraction(now)
        if (mode != Mode.Finishing && now >= start) {
            mode = if (f >= 1) Mode.Slow else Mode.Slowing
        }
        return (original + (target - original) * f).roundToInt()
    }

    fun position(now: Long, requested: Double): Double =
        if (mode == Mode.Finishing) anchor + (requested - anchor) * (1 - fraction(now))
        else requested

    fun complete(now: Long) = mode == Mode.Finishing && now - start >= 4000

    fun cancel() {
        mode = Mode.Idle
    }
}
