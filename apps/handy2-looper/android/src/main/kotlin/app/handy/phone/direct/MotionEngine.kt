package app.handy.phone.direct

import java.util.ArrayDeque
import java.util.ArrayList
import java.util.function.Supplier

class MotionEngine {
    val ease = LoopEase()
    @Volatile var easeMs = 0

    @Synchronized fun pauseLoop() {
        if (loop != null) ease.pause(lastOutput, easeMs)
    }

    data class Point(val t: Int, val position: Double)

    data class LoopChoice(val original: List<Point>, val smoothed: List<Point>)

    data class LoopSnapshot(
        val original: List<Point>,
        val smoothed: List<Point>?,
        val source: List<Point>,
        val phase: Long,
    )

    private data class PhasePoint(val t: Int, val original: List<Point>, val phase: Long)

    private val recording: MutableList<Point> = ArrayList()
    private val phaseHistory: ArrayDeque<PhasePoint> = ArrayDeque()
    private var loop: List<Point>? = null
    private var originalLoop: List<Point>? = null
    private var playbackSource: List<Point>? = null
    private var preparing: Boolean = false
    private var transition: List<Point>? = null
    private var transitionStart: Int = 0
    private var randomNext: Supplier<LoopChoice?>? = null
    private var recordStart: Long = 0L
    private var lastInput: Long = 0L
    private var loopStart: Int = 0
    private var loopPhase: Long = 0L
    private var loopStartPhase: Long = 0L
    private var loopSpeedPercent: Int = 100
    private var compensateStroke = false
    private var curve: List<Point>? = null
    private var reducedCurve: List<Point>? = null
    private var minimumSpeed: Int = 0
    private var strokePercent: Int = 100
    private var reduction: Int = 0
    private var smoothingPercent: Int = 100
    private var position: Double = 0.5
    private var velocity: Double = 0.0
    private var frameVelocity: Double = 0.0
    private var touching: Boolean = false
    private var transitioning: Boolean = true
    private var lastOutput: Int = -20

    @Synchronized
    fun reset(initial: Double) {
        if (!(initial).isFinite() || initial < 0 || initial > 1) {
            throw IllegalArgumentException("Invalid initial position")
        }
        position = initial
        velocity = 0.0
        frameVelocity = 0.0
        ease.begin(0, 0)
        loop = null
        originalLoop = null
        playbackSource = null
        preparing = false
        transition = null
        randomNext = null
        touching = false
        recording.clear()
        phaseHistory.clear()
        lastOutput = -20
        transitioning = true
    }

    @Synchronized
    fun input(value: Double, now: Long) {
        if (!(value).isFinite() || value < 0 || value > 1) {
            throw IllegalArgumentException("Invalid touch position")
        }
        if (!touching) {
            recording.clear()
            recordStart = now
            ease.begin(0, 0)
            loop = null
            originalLoop = null
            playbackSource = null
            preparing = false
            transition = null
            touching = true
            transitioning = true
        }
        // Android can deliver historical samples older than the latest held-finger keepalive.
        if (now <= lastInput && recording.isNotEmpty()) {
            return
        }
        val t = (now - recordStart).coerceIn(0L, LIMIT_MS).toInt()
        if (recording.isEmpty() || t > recording[recording.size - 1].t) {
            recording.add(Point(t, value))
        }
        lastInput = now
    }

    @Synchronized
    fun release(now: Long): List<Point> {
        if (!touching) {
            throw IllegalStateException("No touch recording is active")
        }
        if (now - lastInput > 1000 && !atLimit(now)) {
            throw IllegalStateException("Touch timed out")
        }
        val duration: Int = Math.max(20, ((now - recordStart).coerceIn(0L, LIMIT_MS) + 19).toInt() / 20 * 20)
        val recorded: MutableList<Point> = ArrayList()
        for (t in 0..duration step 20) {
            recorded.add(Point(t, interpolate(recording, (t).toDouble())))
        }
        val endVelocity: Double =
            (recorded[recorded.size - 1].position - recorded[recorded.size - 2].position) / 0.02
        val startVelocity: Double = (recorded[1].position - recorded[0].position) / 0.02
        val bridge: List<Point> =
            bridge(
                recorded[recorded.size - 1].position,
                endVelocity,
                recorded[0].position,
                startVelocity,
            )
        for (point in bridge) {
            recorded.add(Point(duration + point.t, point.position))
        }
        touching = false
        val saved: List<Point> = LoopLibrary.validate(recorded)
        recording.clear()
        playbackSource = saved
        preparing = true
        return saved
    }

    @Synchronized
    fun playLoop(points: List<Point>) {
        playLoop(points, points)
    }

    @Synchronized
    fun playLoop(original: List<Point>, smoothed: List<Point>) {
        startLoop(original, smoothed, original, 0L)
    }

    @Synchronized
    fun resumeLoop(snapshot: LoopSnapshot) {
        startLoop(
            snapshot.original,
            (if (snapshot.smoothed == null) snapshot.original else snapshot.smoothed),
            snapshot.source,
            snapshot.phase,
        )
    }

    @Synchronized
    fun snapshotAt(elapsed: Int): LoopSnapshot? {
        if (touching) {
            return null
        }
        if (preparing) {
            return LoopSnapshot(checkNotNull(playbackSource), null, checkNotNull(playbackSource), 0)
        }
        if (loop == null) {
            return null
        }
        var phase: Long = loopStartPhase
        for (point in phaseHistory) {
            if (point.t > elapsed) {
                break
            }
            if (point.original === originalLoop) {
                phase = point.phase
            }
        }
        return LoopSnapshot(
            checkNotNull(originalLoop),
            checkNotNull(loop),
            checkNotNull(playbackSource),
            phase,
        )
    }

    private fun startLoop(
        original: List<Point>,
        smoothed: List<Point>,
        source: List<Point>,
        phase: Long,
    ) {
        if (touching) {
            throw IllegalStateException("Release the touch before selecting a loop")
        }
        val checkedOriginal: List<Point> = LoopLibrary.validate(original)
        val checked: List<Point> = LoopLibrary.validate(smoothed)
        if (checked.size != checkedOriginal.size) {
            throw IllegalArgumentException("Loop variants have different durations")
        }
        val period: Long = (checked.get(checked.size - 1).t).toLong() * 100
        if (phase < 0 || phase >= period) {
            throw IllegalArgumentException("Invalid paused loop phase")
        }
        val reduced: List<Point> = buildCurve(checkedOriginal, checked)
        val playback: List<Point> = timedCurve(reduced)
        val start: Double = interpolate(playback, phase / 100.0)
        val nextPhase: Long = (phase + 20L * effectiveSpeedPercent()) % period
        var next: Double = interpolate(playback, nextPhase / 100.0)
        val starting = loop == null && easeMs > 0
        val outgoing: Double = if (starting) 0.0 else (next - start) / 0.02
        val duration: Int = adaptiveDuration(position, frameVelocity, start, outgoing)
        val join: List<Point> = bridge(position, frameVelocity, start, outgoing, duration)
        loop = checked
        originalLoop = checkedOriginal
        reducedCurve = reduced
        curve = playback
        playbackSource = source
        preparing = false
        transition = join
        transitionStart = lastOutput
        loopStart = lastOutput + join.get(join.size - 1).t
        if (starting) ease.begin(loopStart, easeMs)
        loopPhase = phase
        loopStartPhase = phase
        recording.clear()
        transitioning = true
    }

    @Synchronized
    fun replaceLoopIfCurrent(expected: List<Point>, replacement: List<Point>): Boolean {
        if (touching || playbackSource !== expected || (!preparing && loop == null)) {
            return false
        }
        if (preparing) {
            playLoop(expected, replacement)
        } else {
            val checked: List<Point> = LoopLibrary.validate(replacement)
            if (checked.size != checkNotNull(originalLoop).size) {
                throw IllegalArgumentException("Loop variants have different durations")
            }
            loop = checked
            rebuildCurve()
        }
        playbackSource = replacement
        return true
    }

    @Synchronized
    fun startUnsmoothedIfPreparing(expected: List<Point>): Boolean {
        if (!preparing || playbackSource !== expected) {
            return false
        }
        playLoop(expected)
        return true
    }

    @Synchronized
    fun preparing(expected: List<Point>): Boolean {
        return preparing && playbackSource === expected
    }

    @Synchronized
    fun setSmoothingPercent(percent: Int) {
        if (percent < 0 || percent > 100) {
            throw IllegalArgumentException("Smoothing must be 0% to 100%")
        }
        smoothingPercent = percent
        if (loop != null) {
            rebuildCurve()
        }
    }

    @Synchronized
    fun reduction(): Int {
        return reduction
    }

    @Synchronized
    fun setReduction(hundredths: Int) {
        if (hundredths < 0 || hundredths > 200) {
            throw IllegalArgumentException("Reduction must be 0% to 2%")
        }
        reduction = hundredths
        if (loop != null) {
            rebuildCurve()
        }
    }

    // The slider, Auto and slowdown envelopes own the base rate. Only advance
    // recorded time faster; never change the 20 ms output grid or touch clock.
    @Synchronized
    internal fun effectiveSpeedPercent(): Int =
        if (compensateStroke) minOf(200, (loopSpeedPercent * 100 + strokePercent / 2) / strokePercent)
        else loopSpeedPercent

    @Synchronized
    internal fun setStrokeCompensation(enabled: Boolean) {
        if (enabled == compensateStroke) return
        compensateStroke = enabled
        if (loop != null && minimumSpeed > 0) curve = timedCurve(checkNotNull(reducedCurve))
    }

    private fun timedCurve(reduced: List<Point>): List<Point> {
        return LoopTiming.retime(reduced, minimumSpeed, effectiveSpeedPercent(), strokePercent)
    }

    private fun rebuildCurve() {
        reducedCurve = buildCurve(checkNotNull(originalLoop), checkNotNull(loop))
        curve = timedCurve(checkNotNull(reducedCurve))
    }

    @Synchronized
    fun minimumSpeed(): Int {
        return minimumSpeed
    }

    @Synchronized
    fun setMinimumSpeed(percentPerSecond: Int, range: Int) {
        if (percentPerSecond < 0 || percentPerSecond > 20 || range < 50 || range > 100) {
            throw IllegalArgumentException("Invalid minimum speed or stroke range")
        }
        minimumSpeed = percentPerSecond
        strokePercent = range
        if (loop != null) {
            curve = timedCurve(checkNotNull(reducedCurve))
        }
    }

    private fun buildCurve(original: List<Point>, smoothed: List<Point>): List<Point> {
        if (smoothingPercent == 0) {
            return simplify(original, reduction)
        }
        if (smoothingPercent == 100) {
            return simplify(smoothed, reduction)
        }
        val blended: MutableList<Point> = ArrayList(original.size)
        for (i in 0 until original.size) {
            val p: Point = original[i]
            blended.add(
                Point(
                    p.t,
                    p.position + (smoothed[i].position - p.position) * smoothingPercent / 100.0,
                )
            )
        }
        return simplify(blended, reduction)
    }

    @Synchronized
    fun setRandomNext(selector: Supplier<LoopChoice?>?) {
        randomNext = selector
    }

    @Synchronized
    fun setLoopSpeedPercent(percent: Int) {
        if (percent < 25 || percent > 200) {
            throw IllegalArgumentException("Loop speed must be 25% to 200%")
        }
        if (loopSpeedPercent == percent) {
            return
        }
        loopSpeedPercent = percent
        if (loop != null && minimumSpeed > 0) {
            curve = timedCurve(checkNotNull(reducedCurve))
        }
    }

    @Synchronized
    fun loopSpeedPercent(): Int {
        return loopSpeedPercent
    }

    @Synchronized
    fun output(t: Int, sourceTime: Long, envelope: (Double) -> Double = { it }): Point {
        if (t != lastOutput + 20) {
            throw IllegalArgumentException("Output grid must advance by 20 ms")
        }
        if (touching && sourceTime - lastInput > 1000) {
            throw IllegalStateException("Touch input timed out")
        }
        var target: Double
        if (loop != null && transition != null && t <= loopStart) {
            target = checkNotNull(transition).get((t - transitionStart) / 20 - 1).position
        } else if (loop != null) {
            transition = null
            val period: Long = (checkNotNull(loop).last().t).toLong() * 100
            loopPhase += kotlin.math.round(20 * effectiveSpeedPercent() * ease.rate(t)).toLong()
            if (!ease.pausing && randomNext != null && loopPhase >= period) {
                val next = randomNext?.get()
                if (next != null) {
                    playLoop(next.original, next.smoothed)
                    target = checkNotNull(transition).first().position
                } else {
                    loopPhase %= period
                    target = loopTarget()
                }
            } else {
                loopPhase %= period
                target = loopTarget()
            }
        } else if (recording.isNotEmpty()) {
            target = interpolate(recording, (((sourceTime - recordStart)).toInt()).toDouble())
        } else {
            target = position
        }
        target = envelope(target)
        val nextVelocity: Double = (target - position) / 0.02
        val oldPosition: Double = position
        if (
            !transitioning &&
                Math.abs(nextVelocity) <= 10 &&
                Math.abs(nextVelocity - frameVelocity) <= 5
        ) {
            position = target
            velocity = nextVelocity
        } else {
            var previous: Double = position
            for (i in 0 until 8) {
                val acceleration: Double =
                    clamp(6400 * (target - position) - 160 * velocity, -250.0, 250.0)
                velocity = clamp(velocity + acceleration * 0.0025, -10.0, 10.0)
                position = clamp(position + velocity * 0.0025, 0.0, 1.0)
                if ((position == 0.0 && velocity < 0) || (position == 1.0 && velocity > 0)) {
                    velocity = 0.0
                }
            }
            val actualVelocity: Double = (position - previous) / 0.02
            transitioning =
                Math.abs(position - target) > 0.003 || Math.abs(nextVelocity - actualVelocity) > 2
        }
        val outputVelocity: Double =
            clamp(
                (position - oldPosition) / 0.02,
                Math.max(-10.0, frameVelocity - 5),
                Math.min(10.0, frameVelocity + 5),
            )
        val bounded: Double = clamp(oldPosition + outputVelocity * 0.02, 0.0, 1.0)
        if (Math.abs(bounded - position) > 1e-9) {
            transitioning = true
            velocity = outputVelocity
        }
        position = bounded
        frameVelocity = (position - oldPosition) / 0.02
        lastOutput = t
        if (loop != null) {
            phaseHistory.addLast(PhasePoint(t, checkNotNull(originalLoop), loopPhase))
        }
        while (
            phaseHistory.isNotEmpty() &&
                phaseHistory.first().t < t - BlePointReducer.MAX_GAP_MS - 2000
        ) {
            phaseHistory.removeFirst()
        }
        return Point(t, position)
    }

    private fun loopTarget(): Double {
        return interpolate(checkNotNull(curve), loopPhase / 100.0)
    }

    // Avoid precomputing a transition, touch input, or the next random recording.
    @Synchronized
    fun canExtendRamp(): Boolean {
        if (loop == null || transition != null || transitioning) {
            return false
        }
        val period: Long = (checkNotNull(loop).last().t).toLong() * 100
        return loopPhase + 20L * effectiveSpeedPercent() < period
    }

    @Synchronized
    fun active(): Boolean {
        return touching || preparing || loop != null
    }

    @Synchronized
    fun preparingPlayback(): Boolean {
        return preparing
    }

    @Synchronized
    fun touching(): Boolean {
        return touching
    }

    @Synchronized
    fun position(): Double {
        return position
    }

    @Synchronized
    fun checkFresh(now: Long) {
        if (touching && now - lastInput > 1000) {
            throw IllegalStateException("Touch input timed out")
        }
    }

    @Synchronized
    fun remaining(now: Long): Int =
        ((LIMIT_MS - (now - recordStart)).coerceIn(0L, LIMIT_MS) + 999).toInt() / 1000

    @Synchronized
    fun atLimit(now: Long) = touching && remaining(now) == 0

    companion object {
        const val LIMIT_MS = 60_000L
        private fun clamp(value: Double, min: Double, max: Double): Double {
            return Math.min(Math.max(value, min), max)
        }

        // Split at the largest vertical error, measured at the original sample time.
        fun simplify(points: List<Point>, hundredths: Int): List<Point> {
            if (hundredths == 0 || points.size < 3) {
                return points
            }
            val last: Int = points.size - 1
            val keep = BooleanArray(points.size)
            keep[0] = true
            keep[last] = true
            val pending: ArrayDeque<IntArray> = ArrayDeque()
            pending.push(intArrayOf(0, last))
            while (pending.isNotEmpty()) {
                val span: IntArray = pending.pop()
                val start: Int = span[0]
                val end: Int = span[1]
                val a: Point = points[start]
                val b: Point = points[end]
                var worst: Double = hundredths / 10000.0
                var split = -1
                for (i in start + 1 until end) {
                    val p: Point = points[i]
                    val fraction: Double = ((p.t - a.t)).toDouble() / (b.t - a.t)
                    val error: Double =
                        Math.abs(p.position - (a.position + fraction * (b.position - a.position)))
                    if (error > worst) {
                        worst = error
                        split = i
                    }
                }
                if (split >= 0) {
                    keep[split] = true
                    if (split > start + 1) {
                        pending.push(intArrayOf(start, split))
                    }
                    if (end > split + 1) {
                        pending.push(intArrayOf(split, end))
                    }
                }
            }
            val result: MutableList<Point> = ArrayList()
            for (i in 0..last) {
                if (keep[i]) {
                    result.add(points[i])
                }
            }
            return result
        }

        fun adaptiveDuration(from: Double, incoming: Double, to: Double, outgoing: Double): Int {
            val mismatch: Double =
                Math.abs(to - from) * 400 + Math.max(0.0, Math.abs(incoming - outgoing) - 0.25) * 40
            return Math.min(1000, 400 + (Math.ceil(mismatch / 20)).toInt() * 20)
        }

        private fun interpolate(points: List<Point>, t: Double): Double {
            if (points.isEmpty()) {
                throw IllegalStateException("No touch samples")
            }
            if (t <= points[0].t) {
                return points[0].position
            }
            for (i in points.size - 1 downTo 0 + 1) {
                val before: Point = points[i - 1]
                val after: Point = points[i]
                if (t >= after.t) {
                    return after.position
                }
                if (t >= before.t) {
                    return before.position +
                        (after.position - before.position) * (t - before.t) / (after.t - before.t)
                }
            }
            return points[0].position
        }

        // A Hermite seam preserves feasible endpoint velocities, with bounded fallbacks for fast
        // input.
        fun bridge(from: Double, incoming: Double, to: Double, outgoing: Double): List<Point> {
            return bridge(from, incoming, to, outgoing, 60)
        }

        fun bridge(
            from: Double,
            incoming: Double,
            to: Double,
            outgoing: Double,
            minimumDuration: Int,
        ): List<Point> {
            for (scale in doubleArrayOf(1.0, 0.5, 0.0)) {
                for (duration in minimumDuration..1000 step 20) {
                    val result: MutableList<Point> = ArrayList()
                    var previous: Double = from
                    var priorVelocity: Double = clamp(incoming, -10.0, 10.0) * scale
                    var valid = true
                    for (t in 20..duration step 20) {
                        val u: Double = (t).toDouble() / duration
                        val seconds: Double = duration / 1000.0
                        val value: Double =
                            (2 * u * u * u - 3 * u * u + 1) * from +
                                (u * u * u - 2 * u * u + u) *
                                    seconds *
                                    clamp(incoming, -10.0, 10.0) *
                                    scale +
                                (-2 * u * u * u + 3 * u * u) * to +
                                (u * u * u - u * u) * seconds * clamp(outgoing, -10.0, 10.0) * scale
                        val nextVelocity: Double = (value - previous) / 0.02
                        if (
                            value < 0 ||
                                value > 1 ||
                                Math.abs(nextVelocity) > 10 ||
                                Math.abs(nextVelocity - priorVelocity) > 5
                        ) {
                            valid = false
                            break
                        }
                        result.add(Point(t, value))
                        previous = value
                        priorVelocity = nextVelocity
                    }
                    if (
                        valid && Math.abs(clamp(outgoing, -10.0, 10.0) * scale - priorVelocity) <= 5
                    ) {
                        return result
                    }
                }
            }
            throw IllegalStateException("Could not join the recorded loop")
        }
    }
}
