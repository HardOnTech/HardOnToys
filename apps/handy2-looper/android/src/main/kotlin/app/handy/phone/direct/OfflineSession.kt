package app.handy.phone.direct

import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/** Disposable virtual device. All inputs, settings, feedback and time are session-local. */
internal class OfflineSession {
    private val random = Random()
    val motion = MotionEngine().apply { setReduction(70) }
    val range = StrokeRange()
    val history = StrokeHistory()
    val slots = LoopLibrary()
    val slowdown = Slowdown()
    val auto = LoopSpeedRamp(random)
    private val reducer = BlePointReducer()
    private val feedback = ArrayDeque<Double>()
    private val prepared = mutableMapOf<Int, List<MotionEngine.Point>>()
    private var paused: MotionEngine.LoopSnapshot? = null
    private var temporary: List<MotionEngine.Point>? = null
    private var held = 0.5
    var clock = 0
        private set
    var selected = -1
        private set
    var fault = ""
        private set
    var delay = 120
    var gap = 80
    var frozen = false
    var measured = true
    var shuffle = false
        private set
    val finishing get() = slowdown.mode == Slowdown.Mode.Finishing
    val canPlay get() = fault.isEmpty() && !motion.active() &&
        (paused != null || slots.preferredSlot(selected) >= 0)
    val canSelect get() = fault.isEmpty() && !recording && !finishing
    val canSlow get() = playing && !finishing && !frozen && fault.isEmpty()
    val canStep get() = playing && frozen && fault.isEmpty()
    val recording get() = motion.touching()
    val playing get() = motion.active() && !recording
    val free get() = slots.occupied().indexOfFirst { !it }
    val unsaved get() = temporary != null
    val state get() = when {
        fault.isNotEmpty() -> fault
        recording -> "Recording"
        frozen && playing -> "Frozen"
        playing -> "Playing"
        paused != null -> "Paused"
        else -> "Ready"
    }

    fun example(index: Int) {
        if (recording || finishing || fault.isNotEmpty()) return
        val last = listOf(300, 200, 150)[index]
        val points = (0..last).map { i ->
            MotionEngine.Point(i * 20, when (index) {
                0 -> 0.2 + 0.6 * (1 - abs(i - 150) / 150.0)
                1 -> 0.25 + 0.5 * minOf(1.0, i / 50.0, (200 - i) / 50.0)
                else -> 0.5 - 0.3 * cos(i * PI / 75)
            })
        }
        selected = -1
        paused = null
        shuffle(false)
        motion.playLoop(points, LoopSmoother.smooth(points))
    }

    fun touch(value: Double) {
        if (unsaved || finishing || fault.isNotEmpty()) return
        if (!recording) {
            paused = null
            selected = -1
            shuffle(false)
            cancelEffect()
        }
        held = value
        motion.input(value, clock.toLong())
    }

    fun lift() {
        if (!recording) return
        val limit = motion.atLimit(clock.toLong())
        val take = motion.release(clock.toLong())
        selected = slots.save(take)
        if (selected < 0) temporary = take
        val smooth = LoopSmoother.smooth(take)
        if (selected >= 0) prepared[selected] = smooth
        motion.playLoop(take, smooth)
        if (limit) stop()
    }

    fun slot(index: Int) {
        if (recording || finishing || fault.isNotEmpty()) return
        if (!slots.occupied()[index]) {
            if (index != free) return
            val take = temporary ?: return
            val saved = slots.save(take)
            prepared[saved] = LoopSmoother.smooth(take)
            temporary = null
            return
        }
        selected = index
        paused = null
        shuffle(false)
        motion.playLoop(slots.get(index), prepared.getValue(index))
    }

    fun clear(index: Int) {
        if (recording || finishing || !slots.occupied()[index]) return
        slots.clear(index)
        prepared.remove(index)
        if (selected == index) selected = -1
        if (prepared.isEmpty()) shuffle(false)
    }

    fun play() {
        if (motion.active() || fault.isNotEmpty()) return
        val resume = paused
        if (resume != null) {
            motion.resumeLoop(resume)
            paused = null
        } else {
            val first = slots.preferredSlot(selected)
            if (first >= 0) slot(first)
        }
    }

    fun shuffle(enable: Boolean) {
        if (enable && (prepared.isEmpty() || finishing || recording || fault.isNotEmpty())) return
        if (enable && !playing) slot(slots.randomNext(selected, random))
        shuffle = enable
        if (enable) {
            motion.setRandomNext {
                val next = slots.randomNext(selected, random)
                if (next < 0 || next == selected) null else {
                    selected = next
                    MotionEngine.LoopChoice(slots.get(next), prepared.getValue(next))
                }
            }
        } else motion.setRandomNext(null)
    }

    fun effect(finish: Boolean, window: IntRange, goal: Int) {
        if (!playing || finishing) return
        val time = clock.toLong()
        val speed = motion.loopSpeedPercent()
        auto.setEnabled(false, time)
        auto.setManual(speed, time)
        if (finish) {
            shuffle(false)
            slowdown.finish(time, speed, motion.position())
        } else if (slowdown.mode == Slowdown.Mode.Idle) {
            slowdown.arm(time, speed, window.first, window.last, goal)
        } else {
            motion.setLoopSpeedPercent(auto.setManual(slowdown.original, time))
            slowdown.cancel()
        }
    }

    fun cancelEffect() {
        auto.setManual(motion.loopSpeedPercent(), clock.toLong())
        slowdown.cancel()
    }

    fun stop(message: String = "") {
        if (motion.active()) paused = if (finishing) null else motion.snapshotAt(clock)
        cancelEffect()
        auto.advance(clock.toLong(), false)
        shuffle(false)
        reducer.reset()
        feedback.clear()
        history.update(motion.position(), false)
        motion.reset(motion.position())
        clock = 0
        frozen = false
        if (message.isNotEmpty()) fault = message
    }

    fun step() {
        if (motion.ease.complete(clock)) {
            stop()
            return
        }
        if (!motion.active() || fault.isNotEmpty()) return
        val time = clock.toLong()
        if (recording) {
            if (motion.atLimit(time)) {
                lift()
                return
            }
            motion.input(held, time)
        }
        val speed = if (slowdown.mode == Slowdown.Mode.Idle) auto.advance(time, playing)
            else slowdown.speed(time)
        motion.setLoopSpeedPercent(speed)
        if (slowdown.complete(time)) {
            stop()
            return
        }
        val command = motion.output(clock, time) { slowdown.position(time, it) }
        val position = range.output(command.position)
        feedback.addLast(position)
        if (feedback.size > 41) feedback.removeFirst()
        val batch = mutableListOf<MotionEngine.Point>()
        reducer.add(MotionEngine.Point(clock, position), gap, batch)
        history.acknowledged(batch)
        if (measured && batch.isNotEmpty()) {
            val lag = (clock - batch.last().t + delay) / 20
            history.measure(batch.last().t, feedback[(feedback.lastIndex - lag).coerceAtLeast(0)])
        }
        clock += 20
    }
}
