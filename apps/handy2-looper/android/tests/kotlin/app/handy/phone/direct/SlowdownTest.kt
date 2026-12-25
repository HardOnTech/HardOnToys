package app.handy.phone.direct

import java.util.Random
import org.junit.Test

class SlowdownTest {
    @Test
    fun actualMotionEngineTapersToAnchor() {
        val loop = (0..100).map {
            MotionEngine.Point(it * 20, 0.3 + minOf(it, 100 - it) * 0.008)
        }
        val engine = MotionEngine()
        engine.reset(0.3)
        engine.playLoop(loop)
        for (t in 0..980 step 20) engine.output(t, t.toLong())
        val action = Slowdown()
        val anchor = engine.position()
        action.finish(1000, engine.loopSpeedPercent(), anchor)
        for (t in 1000..5000 step 20) {
            val now = t.toLong()
            engine.setLoopSpeedPercent(action.speed(now))
            val point = engine.output(t, now) { action.position(now, it) }
            check(point.position in 0.0..1.0)
            if (t >= 4800) check(kotlin.math.abs(point.position - anchor) < 0.01)
        }
        check(action.complete(5000))
    }

    @Test
    fun randomWindowAndManualOverride() {
        val action = Slowdown(Random(17))
        val starts = mutableSetOf<Long>()
        repeat(30) {
            action.arm(0, 130, 5, 15, 50)
            check(action.speed(4999) == 130)
            val first = (5000L..15000L step 10).first {
                action.speed(it)
                action.mode != Slowdown.Mode.Waiting
            }
            starts.add(first)
            check(action.speed(17000) == 50)
            check(action.original == 130)
            action.cancel()
            check(action.mode == Slowdown.Mode.Idle && !action.complete(90000))
        }
        check(starts.size > 1)
        action.arm(0, 25, 5, 15, 75)
        check(action.speed(20000) == 25)
    }

    @Test
    fun finishReplacesTimerAndNarrowsSyntheticLoopComparedWithSpeedOnly() {
        val action = Slowdown()
        action.arm(0, 100, 5, 15, 25)
        val anchor = 0.3
        action.finish(1000, 100, anchor)
        var previous = 100
        for (now in 1000L..5000L step 20) {
            val speed = action.speed(now)
            check(speed in 25..previous)
            previous = speed
            val speedOnly = if (now % 800 < 400) 0.0 else 1.0
            val tapered = action.position(now, speedOnly)
            check(tapered in 0.0..1.0)
            if (now >= 3000) {
                check(kotlin.math.abs(tapered - anchor) <= kotlin.math.abs(speedOnly - anchor) / 2 + 1e-8)
            }
            check(action.complete(now) == (now == 5000L))
        }
        check(previous == 25 && action.position(5000, 1.0) == anchor)
        action.cancel()
        check(!action.complete(10000) && action.position(10000, 1.0) == 1.0)
    }
}
