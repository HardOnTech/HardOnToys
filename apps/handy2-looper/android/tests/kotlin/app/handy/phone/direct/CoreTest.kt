package app.handy.phone.direct

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.ArrayList
import java.util.Random
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Test

class CoreTest {
    @Test
    fun graphScaleKeepsAnchoredEndpointsInsideFrame() {
        for (height in listOf(112, 320, 700)) {
            for (percent in listOf(50, 75, 99, 100)) {
                for (top in listOf(true, false)) {
                    val scale = GraphScale(height, 1f, percent, top)
                    val high = if (top) 1.0 else percent / 100.0
                    val low = if (top) 1 - percent / 100.0 else 0.0
                    check(scale.start == scale.y(high) && scale.end == scale.y(low), "anchor")
                    check(scale.start < scale.center && scale.center < scale.end, "track direction")
                    check(scale.margin >= 16f && scale.start >= scale.margin &&
                        scale.end + scale.margin <= height, "handle clearance")
                }
            }
        }
    }

    private fun check(condition: Boolean, message: String) {
        if (!condition) {
            throw AssertionError(message)
        }
    }

    @Test
    fun coreTests() {
        val temp: Double = Rpc.motorTemperature(Rpc.message(842, Rpc.decimal(3, 59.5f)))
        check(temp == 59.5, "Motor temperature in slider response")
        Rpc.requireCoolMotor(temp)
        expectFailure({ Rpc.requireCoolMotor(60.0) })
        expectFailure({ Rpc.requireCoolMotor(75.0) })
        expectFailure({
            Rpc.requireCoolMotor(Rpc.motorTemperature(Rpc.message(842, Rpc.decimal(1, 0.1f))))
        })
        expectFailure({ Rpc.requireCoolMotor(Double.NaN) })
        var plateau =
            listOf(
                MotionEngine.Point(0, 0.0),
                MotionEngine.Point(20, 0.5),
                MotionEngine.Point(40, 1.0),
                MotionEngine.Point(60, 1.0),
                MotionEngine.Point(80, 1.0),
                MotionEngine.Point(100, 0.0),
            )
        check(MotionEngine.simplify(plateau, 0).equals(plateau), "Reduction off")
        check(
            MotionEngine.simplify(plateau, 10)
                .equals(listOf(plateau[0], plateau[2], plateau[4], plateau[5])),
            "Keep corners and both ends of a hold",
        )
        var bump =
            listOf(
                MotionEngine.Point(0, 0.0),
                MotionEngine.Point(20, 0.005),
                MotionEngine.Point(40, 0.0),
            )
        check(MotionEngine.simplify(bump, 10).size == 3, "Preserve peak above tolerance")
        check(MotionEngine.simplify(bump, 100).size == 2, "Remove peak below tolerance")
        val request: ByteArray = Rpc.request(7, 860, Rpc.integer(1, 42L))
        val payload: ByteArray = Rpc.body(request, 2)
        check(
            Rpc.value(request, 1) == 1L && Rpc.value(payload, 2) == 7L,
            "RPC envelope and request ID",
        )
        check(Rpc.value(Rpc.body(payload, 860), 1) == 42L, "HSP method payload")
        val encoded: ByteArray = Rpc.add(listOf(MotionEngine.Point(20, 0.8)), 0)
        check(Rpc.value(Rpc.body(encoded, 1), 2) == 80L, "HSP position uses 0-100")
        expectFailure({ Rpc.fields(byteArrayOf(10, 8, 1)) })
        expectFailure({ Rpc.checkResponse(Rpc.message(2, Rpc.integer(1, 100021L))) })
        Rpc.validateResponse(Rpc.integer(1, 7L), 715)
        expectFailure({ Rpc.validateResponse(Rpc.integer(1, 7L), 713) })
        var engine = MotionEngine()
        engine.reset(0.2)
        engine.input(0.9, 1000L)
        var previous = 0.2
        for (t in 0..400 step 20) {
            val value: Double = engine.output(t, (1000 + t).toLong()).position
            check(
                value >= 0 && value <= 1 && Math.abs(value - previous) <= 0.2 + 1e-9,
                "Bounded loop-to-touch approach",
            )
            previous = value
        }
        check(Math.abs(previous - 0.9) < 0.01, "Approach catches held thumb")
        val firstRecording: List<MotionEngine.Point> = engine.release(1400L)
        engine.replaceLoopIfCurrent(firstRecording, firstRecording)
        for (t in 420..6000 step 20) {
            val value: Double = engine.output(t, (1000 + t).toLong()).position
            check(
                Math.abs(value - previous) < 0.21,
                "Loop continues without a seam jump in the background",
            )
            previous = value
        }
        engine.input(0.1, 7000L)
        val value: Double = engine.output(6020, 7000L).position
        check(Math.abs(value - previous) < 0.21, "New touch does not teleport from the loop")
        engine.reset(value)
        check(!engine.active(), "Stop clears loop and touch")
        engine.input(0.5, 8000L)
        expectFailure({ engine.output(0, 9200L) })
        engine.reset(0.5)
        var prior = 0.5
        var priorVelocity = 0.0
        for (t in 0 until 600 step 20) {
            engine.input(((if (t < 300) 1 else 0)).toDouble(), (10000 + t).toLong())
            val next: Double = engine.output(t, (10000 + t).toLong()).position
            val speed: Double = (next - prior) / 0.02
            check(Math.abs(speed) <= 10 + 1e-9, "Live speed bound")
            check(Math.abs(speed - priorVelocity) <= 5 + 1e-9, "Live acceleration bound")
            prior = next
            priorVelocity = speed
        }
        val secondRecording: List<MotionEngine.Point> = engine.release(10600L)
        engine.replaceLoopIfCurrent(secondRecording, secondRecording)
        for (t in 600 until 4000 step 20) {
            val next: Double = engine.output(t, (10000 + t).toLong()).position
            val speed: Double = (next - prior) / 0.02
            check(
                Math.abs(speed - priorVelocity) <= 5 + 1e-9,
                "Release and repeated loop acceleration bound",
            )
            prior = next
            priorVelocity = speed
        }
        engine.input(0.6, 15000L)
        engine.input(0.2, 14990L)
        check(engine.touching(), "Older coalesced samples do not cancel a new touch")
        check(
            Rpc.battery(Rpc.message(1, Rpc.join(Rpc.integer(1, 84L), Rpc.integer(18, 1L))))
                ?.equals(Rpc.Battery(84, true)) == true,
            "Battery level and charging notification",
        )
        check(
            Rpc.battery(Rpc.message(1, ByteArray(0)))?.level == 0,
            "Empty state means depleted battery",
        )
        check(
            Rpc.battery(ByteArray(0)) == null &&
                Rpc.battery(Rpc.message(1, Rpc.integer(1, 101L))) == null,
            "Unsupported or invalid battery data stays hidden",
        )
        check(
            Rpc.playbackTime(Rpc.message(861, Rpc.message(1, Rpc.integer(5, 1234L)))) == 1234,
            "Read device clock from add acknowledgement",
        )
        check(Rpc.playbackTime(ByteArray(0)) == -1, "Missing telemetry is not a zero clock")
        check(
            Rpc.slideProfile(Rpc.message(2019, ByteArray(0))).equals("Balanced"),
            "Implicit default profile",
        )
        check(
            Rpc.slideProfile(Rpc.message(2019, Rpc.integer(1, 5L))).equals("Fluid"),
            "Fluid profile",
        )
        check(
            Rpc.slideProfile(
                    Rpc.message(
                        2019,
                        Rpc.join(Rpc.integer(1, 2L), Rpc.integer(2, 1L), Rpc.integer(5, 5L)),
                    )
                )
                .equals("Sport (modified)"),
            "Report live profile and unsaved tuning independently of boot profile",
        )
        expectFailure({ Rpc.slideProfile(ByteArray(0)) })
        val fw: String =
            Rpc.firmware(
                Rpc.message(
                    718,
                    Rpc.message(3, "4.4.1".toByteArray(java.nio.charset.StandardCharsets.UTF_8)),
                )
            )
        check(
            fw.equals("4.4.1") &&
                Rpc.supportsHspOptions(fw) &&
                Rpc.supportsHspOptions("v4.10.0-beta"),
            "Read public firmware version and compare multi-digit minors",
        )
        check(
            !Rpc.supportsHspOptions("4.3.9") &&
                !Rpc.supportsHspOptions("") &&
                !Rpc.supportsHspOptions("4.0"),
            "Do not send optional commands to earlier or unknown firmware",
        )
        check(
            Rpc.optionEnabled(Rpc.message(874, Rpc.message(1, Rpc.integer(16, 1L))), 874) &&
                Rpc.optionEnabled(Rpc.message(873, Rpc.message(1, Rpc.integer(14, 1L))), 873) &&
                !Rpc.optionEnabled(Rpc.message(874, Rpc.message(1, ByteArray(0))), 874),
            "Confirm reported HSP options",
        )
        expectFailure({ Rpc.optionEnabled(ByteArray(0), 874) })
        check(
            Math.abs(Rpc.sliderPosition(Rpc.message(842, Rpc.decimal(1, 0.86f))) - 0.86) < 1e-6,
            "Measured slider position is already a fraction",
        )
        check(
            Rpc.sliderPosition(Rpc.message(842, Rpc.decimal(2, 0f))) == 0.0,
            "Default slider position is zero",
        )
        expectFailure({ Rpc.sliderPosition(Rpc.message(842, Rpc.decimal(1, 1.5f))) })
        expectFailure({ Rpc.sliderPosition(Rpc.message(842, Rpc.decimal(1, Float.NaN))) })
        val reads = BleQueueTiming()
        check(
            reads.canSample(20, 240) && !reads.canSample(100, 240),
            "Only sample with queue headroom",
        )
        reads.acknowledge(35L)
        check(
            !reads.canSample(35, 240) && reads.canSample(35, reads.recordedEnd(0, 240, 160)),
            "A short recorded interval still reserves enough time for a measured sample",
        )
        reads.acknowledge(100L)
        check(!reads.canSample(0, 600), "Skip telemetry on slow connections")
        val timing = BleQueueTiming()
        var tail: Int = timing.lookAhead()
        var elapsed = 0
        // A 120 ms acknowledged write plus the 20 ms refill interval would drain the old 100 ms
        // queue.
        for (i in 0 until 1000) {
            val writeDuration: Int = (if (i % 11 == 0) 180 else 120)
            elapsed += writeDuration + 20
            val end: Int = timing.end(elapsed, tail)
            check(end > elapsed, "The queue stays ahead with repeated slow acknowledgements")
            tail = end
            timing.acknowledge((writeDuration).toLong())
        }
        timing.acknowledge(300L)
        check(timing.lookAhead() >= 400, "The queue grows after a slow acknowledgement")
        val source: Long = timing.sourceTime(10000L, 500, 240)
        check(
            timing.sourceTime(10000L, 520, 400) >= source,
            "Growing the queue cannot replay older touch samples",
        )
        expectFailure({ timing.end(1001, 1000) })
        timing.acknowledge(1000L)
        check(timing.lookAhead() == 600, "The adaptive queue has a bounded maximum")
        timing.reset()
        check(timing.lookAhead() == 240, "A new stream discards old latency measurements")
        engine.reset(0.5)
        engine.input(0.5, 8000L)
        expectFailure({ engine.checkFresh(9001L) })
    }

    @Test
    fun testLoopSpeed() {
        var loop: MutableList<MotionEngine.Point> = ArrayList()
        for (i in 0..200) {
            loop.add(MotionEngine.Point(i * 20, 0.5 + Math.min(i, 200 - i) * 0.0005))
        }
        for (percent in intArrayOf(25, 100, 200)) {
            var engine = MotionEngine()
            engine.reset(0.5)
            engine.setLoopSpeedPercent(percent)
            engine.playLoop(loop)
            val cycles = AtomicInteger()
            engine.setRandomNext(
                cycle@{
                    cycles.incrementAndGet()
                    return@cycle null
                }
            )
            val boundary: Int = 380 + 400000 / percent
            for (t in 0..boundary step 20) {
                var position: Double = engine.output(t, (10000 + t).toLong()).position
                if (t == 1040) {
                    val phase: Double = 660.0 * percent / 100
                    val expected: Double = 0.5 + Math.min(phase / 20, 200 - phase / 20) * 0.0005
                    check(
                        Math.abs(position - expected) < 0.0002,
                        "Playback samples the recorded shape at the selected speed",
                    )
                }
                check(
                    cycles.get() == ((if (t < boundary) 0 else 1)),
                    "Random selection occurs at the speed-adjusted loop boundary",
                )
            }
        }
        val changing = MotionEngine()
        changing.reset(0.5)
        changing.setLoopSpeedPercent(25)
        changing.playLoop(loop)
        val cycles = AtomicInteger()
        changing.setRandomNext(
            cycle@{
                cycles.incrementAndGet()
                return@cycle null
            }
        )
        var previous = 0.5
        var priorSpeed = 0.0
        for (t in 0..3840 step 20) {
            if (t == 2060) {
                changing.setLoopSpeedPercent(200)
            }
            val next: Double = changing.output(t, (20000 + t).toLong()).position
            val speed: Double = (next - previous) / 0.02
            check(
                Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - priorSpeed) <= 5 + 1e-8,
                "Changing speed preserves bounded motion",
            )
            check(cycles.get() == ((if (t < 3840) 0 else 1)), "Changing speed preserves loop phase")
            previous = next
            priorSpeed = speed
        }
        expectFailure({ changing.setLoopSpeedPercent(24) })
        expectFailure({ changing.setLoopSpeedPercent(201) })
        changing.reset(0.5)
        check(changing.loopSpeedPercent() == 200, "Stopping preserves the selected loop speed")
        val slowTouch = MotionEngine()
        val fastTouch = MotionEngine()
        slowTouch.setLoopSpeedPercent(25)
        fastTouch.setLoopSpeedPercent(200)
        for (t in 0..400 step 20) {
            val input: Double = 0.5 + t / 2000.0
            slowTouch.input(input, (1000 + t).toLong())
            fastTouch.input(input, (1000 + t).toLong())
            check(
                slowTouch
                    .output(t, (1000 + t).toLong())
                    .equals(fastTouch.output(t, (1000 + t).toLong())),
                "Loop speed does not affect live touch",
            )
        }
        check(
            slowTouch.release(1400L).equals(fastTouch.release(1400L)),
            "Loop speed does not alter saved recordings",
        )
    }

    @Test
    fun testLoopSpeedRamp() {
        val expectedRandom = Random(42)
        val firstDuration: Long = 300000L + expectedRandom.nextInt(420001)
        val secondDuration: Long = 300000L + expectedRandom.nextInt(420001)
        val ramp = LoopSpeedRamp(Random(42))
        ramp.setManual(25, 0L)
        ramp.setEnabled(true, 1000L)
        ramp.advance(1000L, true)
        check(
            ramp.advance(1000 + firstDuration / 2) ==
                25 + ((175 * (firstDuration / 2) / firstDuration)).toInt(),
            "Automatic speed increases linearly over its selected duration",
        )
        check(
            ramp.advance(1000 + firstDuration - 1) < 200 &&
                ramp.advance(1000 + firstDuration) == 200 &&
                ramp.enabled(),
            "Automatic speed reaches its target at the chosen time and stays enabled",
        )
        val dragStart: Long = 2000 + firstDuration
        ramp.beginDrag(dragStart)
        ramp.setManual(80, dragStart)
        check(
            ramp.advance(dragStart + 900000) == 80,
            "Automatic speed does not move while the thumb is held",
        )
        val release: Long = dragStart + 900000
        ramp.endDrag(release)
        check(
            ramp.advance(release + secondDuration - 1) < 200 &&
                ramp.advance(release + secondDuration) == 200,
            "Releasing the thumb chooses a fresh 5-to-12-minute ramp",
        )
        ramp.beginDrag(release + secondDuration)
        ramp.setManual(40, release + secondDuration)
        ramp.endDrag(release + secondDuration)
        val frozen: Int = ramp.setEnabled(false, release + secondDuration + 30000)
        check(
            ramp.advance(release + secondDuration + 900000) == frozen && !ramp.enabled(),
            "Turning the ramp off holds the current speed",
        )
        expectFailure({ ramp.setManual(201, 0L) })
    }

    @Test
    fun autoCountsOnlyPlaybackAndCapsNewConnections() {
        for (manual in listOf(25, 100, 175)) {
            val ramp = LoopSpeedRamp(Random(42))
            check(ramp.connect(manual) == manual, "Keep manual speeds")
            ramp.setEnabled(true, 0)
            val initial = minOf(100, manual)
            check(ramp.connect(manual) == initial, "Cap Auto at connection")
            check(ramp.advance(900000, false) == initial, "No increase while idle")
            check(ramp.advance(900001, true) == initial, "No jump on play")
            val raised = ramp.advance(1000000, true)
            check(raised > initial, "Playing advances")
            check(ramp.advance(1000010, false) == raised, "Pause freezes")
            check(ramp.advance(2000000, true) == raised, "No catch-up on resume")
            check(ramp.connect(manual) == initial, "Reconnect discards ramp")
            check(ramp.advance(3000000, false) == initial, "Stay idle")
        }
    }

    @Test
    fun graphTimeFollowsTheThumb() {
        for (width in listOf(300f, 740f)) {
            for (age in listOf(0L, 160L, 920L, 2400L)) {
                val a = StrokeHistory.graphX(age, 39f, width, true)
                val b = StrokeHistory.graphX(age, 0f, width - 39f, false)
                check(kotlin.math.abs(a + b - width) < 0.001f, "Mirror each sample")
                check(kotlin.math.abs((a - 39) / (width - 39) - age / 2400f) < 0.001f, "Age")
            }
        }
    }

    @Test
    fun retainLongRecordingAtLimit() {
        for (elapsed in listOf(59999L, 60000L, 60001L, 78000L)) {
            val engine = MotionEngine()
            engine.input(0.1, 1000)
            engine.input(0.8, 51000)
            check(engine.remaining(51000) == 10, "Warn for the last ten seconds")
            engine.input(0.7, 1000 + elapsed)
            check(engine.atLimit(1000 + elapsed) == (elapsed >= 60000), "Stop at the cap")
            val take = engine.release(1000 + elapsed)
            check(take.size in 3001..3101, "Keep a bounded loop with its bridge")
            val library = LoopLibrary()
            check(library.save(take) == 0, "Take can be saved")
            check(LoopLibrary.decode(library.encode()).get(0).size == take.size, "Round trip")
            check(!engine.touching(), "No further recording")
        }
    }

    @Test
    fun anchorChangesUseGeneratedTime() {
        for (percent in listOf(50, 70, 100)) for (top in listOf(true, false)) {
            val r = StrokeRange()
            r.setPercent(percent)
            r.setTop(top)
            val high = 1.0 - percent / 200.0
            val low = percent / 200.0
            r.reset(if (top) high else low)
            var last = r.output(0.5)
            r.setTop(!top)
            repeat(100) {
                val next = r.output(0.5)
                check(kotlin.math.abs(next - last) <= 0.007501)
                last = next
            }
            check(kotlin.math.abs(last - (if (top) low else high)) < 1e-8)
            r.setTop(top)
            repeat(40) { last = r.output(0.5) }
            r.setTop(!top)
            check(kotlin.math.abs(r.output(0.5) - last) <= 0.007501)
            val stopped = if (top) low else high
            r.reset(stopped)
            check(kotlin.math.abs(r.output(0.5) - stopped) < 1e-8)
            // If the measured position is outside the new band, enter from its nearest edge.
            r.reset(if (top) 1.0 else 0.0)
            val first = r.output(if (top) 1.0 else 0.0)
            check(if (top) first > 0.999 else first < 0.001)
        }
    }

    @Test
    fun testStrokeRange() {
        check(
            StrokeRange.trackInput(0.0, 50, true) == 1.0 &&
                StrokeRange.trackInput(0.25, 50, true) == 0.5 &&
                StrokeRange.trackInput(0.5, 50, true) == 0.0 &&
                StrokeRange.trackInput(0.8, 50, true) == 0.0,
            "Top track maps its upper half to the full input range and clamps below it",
        )
        check(
            StrokeRange.trackInput(0.2, 50, false) == 1.0 &&
                StrokeRange.trackInput(0.5, 50, false) == 1.0 &&
                StrokeRange.trackInput(0.75, 50, false) == 0.5 &&
                StrokeRange.trackInput(1.0, 50, false) == 0.0,
            "Bottom track maps its lower half to the full input range and clamps above it",
        )
        check(
            StrokeRange.trackInput(0.25, 100, true) == 0.75 &&
                StrokeRange.trackInput(0.25, 100, false) == 0.75,
            "Full track preserves the original touch mapping",
        )
        expectFailure({ StrokeRange.trackInput(Double.NaN, 50, true) })
        val range = StrokeRange()
        range.reset(0.5)
        for (i in 0 until 80) {
            val logical: Double = 0.5 + 0.3 * Math.sin(i * 0.1)
            check(
                Math.abs(range.output(logical) - logical) < 1e-9,
                "Full range preserves feasible output",
            )
        }
        range.reset(0.2)
        range.setPercent(50)
        check(
            range.logicalPosition(0.75) == 0.5 && range.logicalPosition(0.2) == 0.0,
            "Physical start maps into the selected range",
        )
        var previous = 0.2
        var priorVelocity = 0.0
        for (i in 0 until 100) {
            val next: Double = range.output(0.0)
            val speed: Double = (next - previous) / 0.02
            check(
                Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - priorVelocity) <= 5 + 1e-8,
                "A narrowed range transitions with bounded velocity and acceleration",
            )
            previous = next
            priorVelocity = speed
        }
        check(Math.abs(previous - 0.5) < 1e-6, "50% range maps minimum to the midpoint")
        for (i in 0 until 100) {
            previous = range.output(1.0)
        }
        check(Math.abs(previous - 1) < 1e-6, "50% range maps maximum to the top")
        var engine = MotionEngine()
        engine.reset(1.0)
        range.reset(1.0)
        priorVelocity = 0.0
        previous = 1.0
        for (i in 0 until 2000) {
            val now: Long = 10000 + i * 20L
            engine.input(((if ((i / 10) % 2 == 0) 0 else 1)).toDouble(), now)
            val next: Double = range.output(engine.output(i * 20, now).position)
            val speed: Double = (next - previous) / 0.02
            check(
                next >= 0.5 - 1e-8 && next <= 1 + 1e-8,
                "50% range contains ongoing bounded live motion",
            )
            check(
                Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - priorVelocity) <= 5 + 1e-8,
                "Range mapping preserves motion bounds during live direction changes",
            )
            previous = next
            priorVelocity = speed
        }
        range.setTop(false)
        check(
            range.logicalPosition(0.25) == 0.5 && range.logicalPosition(0.9) == 1.0,
            "Bottom range maps physical positions into logical playback positions",
        )
        for (i in 0 until 100) {
            val next: Double = range.output(0.3)
            val speed: Double = (next - previous) / 0.02
            check(
                Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - priorVelocity) <= 5 + 1e-8,
                "Switching from top to bottom preserves motion bounds",
            )
            previous = next
            priorVelocity = speed
        }
        check(Math.abs(previous - 0.15) < 1e-6, "50% bottom range maps positions to the lower half")
        for (i in 0 until 100) {
            previous = range.output(1.0)
        }
        check(Math.abs(previous - 0.5) < 1e-6, "50% bottom range maps maximum to the midpoint")
        for (i in 0 until 100) {
            previous = range.output(0.0)
        }
        check(Math.abs(previous) < 1e-6, "50% bottom range maps minimum to the bottom")
        range.setPercent(75)
        for (i in 0 until 100) {
            previous = range.output(1.0)
        }
        check(Math.abs(previous - 0.75) < 1e-6, "75% bottom range maps maximum to 75%")
        range.setTop(true)
        for (i in 0 until 100) {
            previous = range.output(0.0)
        }
        check(Math.abs(previous - 0.25) < 1e-6, "75% range maps minimum to 25%")
        range.setPercent(100)
        for (i in 0 until 100) {
            previous = range.output(0.0)
        }
        check(Math.abs(previous) < 1e-6, "Restoring full range restores the original minimum")
        expectFailure({ range.setPercent(49) })
        expectFailure({ range.setPercent(101) })
    }

    @Test
    fun testPausedGraph() {
        val graph = StrokeHistory()
        graph.update(0.5, true)
        graph.acknowledged(
            listOf(
                MotionEngine.Point(0, 0.301),
                MotionEngine.Point(20, 0.304),
                MotionEngine.Point(120, 0.716),
            )
        )
        graph.acknowledged(listOf(MotionEngine.Point(180, 0.724)))
        graph.update(0.0, true)
        var samples: List<StrokeHistory.Sample> = graph.samples()
        check(
            samples.size == 4 &&
                samples[0].position == 0.30 &&
                samples[1].position == 0.30 &&
                samples[2].position == 0.72 &&
                samples[3].position == 0.72,
            "Keep every rounded target across multiple acknowledged batches",
        )
        check(
            samples[1].timeMs - samples[0].timeMs == 20L &&
                samples[2].timeMs - samples[1].timeMs == 100L &&
                samples[3].timeMs - samples[2].timeMs == 60L,
            "Graph spacing follows timestamps",
        )
        graph.measure(80, 0.42)
        graph.measure(79, 0.50)
        graph.measure(190, 0.50)
        check(
            graph.measurements().size == 1 &&
                graph.measurements().get(0).timeMs == samples[0].timeMs + 80 &&
                graph.measurements().get(0).position == 0.42,
            "Measurements align with playback, not queue tail",
        )
        graph.update(0.0, false)
        graph.measure(180, 0.5)
        check(graph.measurements().size == 1, "Paused graph never fabricates measurements")
        graph.samplePaused()
        graph.samplePaused()
        check(
            graph.paused() && graph.position() == 0.72 && graph.samples().get(6).paused,
            "Pause holds the last acknowledged position",
        )
        graph.update(0.0, true)
        check(
            graph.position() == 0.72 && graph.samples().size == 7,
            "Resume adds no artificial target",
        )
        graph.acknowledged(listOf(MotionEngine.Point(0, 0.6)))
        check(
            !graph.paused() &&
                graph.position() == 0.6 &&
                graph.samples().get(7).timeMs > graph.samples().get(6).timeMs,
            "A new timestamp origin continues the graph",
        )
        graph.acknowledged(listOf(MotionEngine.Point(StrokeHistory.WINDOW_MS, 0.8)))
        check(graph.measurements().isEmpty(), "Trim expired measured positions")
        check(
            graph.samples().size == 2 && samples.size == 4,
            "Time window trims old targets without changing snapshots",
        )
    }

    @Test
    fun testMinimumSpeed() {
        var loop =
            listOf(
                MotionEngine.Point(0, 0.0),
                MotionEngine.Point(500, 0.12),
                MotionEngine.Point(1000, 0.96),
                MotionEngine.Point(1400, 0.96),
                MotionEngine.Point(1900, 0.84),
                MotionEngine.Point(2400, 0.0),
            )
        check(LoopTiming.retime(loop, 0, 25, 100) === loop, "Off preserves the input")
        check(LoopTiming.retime(loop, 12, 100, 100).equals(loop), "Fast enough at normal speed")
        var retimed = LoopTiming.retime(loop, 12, 25, 100)
        check(
            retimed.get(1).t == 250 && retimed.get(4).t == 1650,
            "Both directions reach target speed",
        )
        for (i in 0 until loop.size) {
            check(retimed.get(i).position == loop[i].position, "Retiming keeps all positions")
            if (i != 1 && i != 4) {
                check(loop[i].equals(retimed.get(i)), "Turns, holds and duration stay fixed")
            }
        }
        check(LoopTiming.retime(loop, 12, 25, 50).get(1).t == 125, "Stroke range scales speed")
        var slow =
            listOf(
                MotionEngine.Point(0, 0.0),
                MotionEngine.Point(500, 0.01),
                MotionEngine.Point(1000, 0.02),
            )
        check(
            LoopTiming.retime(slow, 12, 25, 100).equals(slow),
            "Uniform slow motion never gains a hold",
        )
        var engine = MotionEngine()
        expectFailure({ engine.setMinimumSpeed(21, 100) })
        expectFailure({ engine.setMinimumSpeed(-1, 100) })
        engine.reset(0.0)
        engine.setLoopSpeedPercent(25)
        engine.setMinimumSpeed(12, 100)
        var samples = ArrayList<MotionEngine.Point>()
        for (t in 0..1000 step 20) {
            samples.add(
                MotionEngine.Point(
                    t,
                    (if (t <= 500) 0.12 * t / 500 else 0.12 + 0.84 * (t - 500) / 500),
                )
            )
        }
        engine.playLoop(samples)
        engine.setReduction(10)
        for (t in 0..2000 step 20) {
            engine.output(t, (t).toLong())
            if (engine.snapshotAt(t)?.phase == 25000L) {
                check(
                    Math.abs(engine.position() - 0.12) < 1e-6,
                    "Playback follows retimed curve after reduction",
                )
                return
            }
        }
        throw AssertionError("Retimed loop did not advance")
    }

    @Test
    fun testBluetoothReduction() {
        val reducer = BlePointReducer()
        val sent: MutableList<MotionEngine.Point> = ArrayList()
        for (i in 0..10) {
            reducer.add(MotionEngine.Point(i * 20, 0.2 + i * 0.002), 100, sent)
        }
        check(
            sent.size == 3 && sent.get(1).t == 100 && sent.get(2).t == 200,
            "Slow ramp sends only timed endpoints across ticks",
        )
        reducer.add(MotionEngine.Point(220, 0.22), 100, sent)
        reducer.add(MotionEngine.Point(240, 0.22), 100, sent)
        reducer.add(MotionEngine.Point(260, 0.2201), 100, sent)
        reducer.add(MotionEngine.Point(280, 0.22), 100, sent)
        reducer.flush(sent)
        check(
            sent.get(3).t == 240 && sent.get(4).t == 260 && sent.get(5).t == 280,
            "Keep hold boundaries and small reversals",
        )
        reducer.reset()
        sent.clear()
        val timing = BleQueueTiming()
        for (t in 0..2000 step 20) {
            var elapsed: Int = Math.max(0, t - 240)
            if (t > 240) {
                timing.end(elapsed, reducer.emittedTime())
            }
            reducer.add(MotionEngine.Point(t, 0.4), 160, sent)
            if (t == 240 || timing.needsRefill(elapsed, reducer.emittedTime())) {
                reducer.flush(sent)
            }
            if (t >= 240) {
                check(reducer.emittedTime() >= elapsed + 120, "Retain queue reserve")
            }
        }
        check(sent.size < 30, "Long hold coalesced")
        timing.acknowledge(130L)
        check(timing.needsRefill(0, 240), "Slow writes trigger earlier refill")
        reducer.reset()
        sent.clear()
        for (t in 0..100 step 20) {
            reducer.add(MotionEngine.Point(t, 0.5), 20, sent)
        }
        check(sent.size == 6, "20 ms sends every sample")
        for (i in 0..27) {
            check(
                BlePointReducer.progressFor(BlePointReducer.gapAt(i)) == i,
                "Interval slider round trip",
            )
        }
        reducer.reset()
        sent.clear()
        // One percent per second, with the same refill policy as the service.
        var tail = -20
        timing.reset()
        for (elapsed in 0..2000 step 20) {
            val end: Int =
                (if (elapsed == 0) 240
                else timing.recordedEnd(elapsed, reducer.emittedTime(), 2000))
            while (
                tail + 20 <= end ||
                    (timing.needsRefill(elapsed, reducer.emittedTime(), 2000) &&
                        reducer.extendingRamp(2000))
            ) {
                tail += 20
                val x: Double = 0.2 + Math.max(0, Math.min(2000, tail - 300)) / 100000.0
                reducer.add(MotionEngine.Point(tail, x), 2000, sent)
            }
            if (elapsed == 0 || timing.needsRefill(elapsed, reducer.emittedTime(), 2000)) {
                reducer.flush(sent)
            }
        }
        check(
            timing.recordedEnd(0, 100, 500) == 760 &&
                timing.needsRefill(0, 600, 500) &&
                !timing.needsRefill(0, 280, 0),
            "Recorded ramps refill sooner than touch",
        )
        check(
            sent.stream().anyMatch({ p -> p.t == 300 && Rpc.positionPercent(p) == 20L }) &&
                sent.stream().noneMatch({ p -> p.t > 300 && p.t < 2300 }) &&
                sent.stream().anyMatch({ p -> p.t == 2300 && Rpc.positionPercent(p) == 22L }),
            "Queue refills preserve the two endpoints of a straight two-second ramp",
        )
        reducer.reset()
        sent.clear()
        for (t in 0..3000 step 20) {
            reducer.add(MotionEngine.Point(t, 0.2 + Math.min(t, 1000) / 50000.0), 2000, sent)
        }
        check(
            sent.get(1).t == 1000 && sent.get(2).t == 1160,
            "One-second 20 to 22 percent ramp ends at hold, then uses short intervals",
        )
        reducer.reset()
        sent.clear()
        for (t in 0..2500 step 20) {
            reducer.add(MotionEngine.Point(t, 0.32 + t * 0.00016), 1000, sent)
        }
        reducer.flush(sent)
        check(
            sent.size == 4 &&
                sent.get(0).t == 0 &&
                sent.get(1).t == 1000 &&
                sent.get(2).t == 2000 &&
                sent.get(3).t == 2500,
            "Whole-percent crossings do not add targets between interval boundaries",
        )
    }

    @Test
    fun testLoopSmoothing() {
        val original: MutableList<MotionEngine.Point> = ArrayList()
        for (i in 0..100) {
            var position: Double
            if (i < 20) {
                position = 0.1 + i * 0.025
            } else if (i < 60) {
                position = 0.6 + ((if (i % 2 == 0) 0.008 else -0.008))
            } else if (i < 80) {
                position = 0.6 - (i - 60) * 0.025
            } else {
                position = 0.1
            }
            original.add(MotionEngine.Point(i * 20, position))
        }
        val smoothed: List<MotionEngine.Point> = LoopSmoother.smooth(original)
        check(
            original[30].position != original[31].position,
            "The original saved samples are unchanged",
        )
        var low = 1.0
        var high = 0.0
        for (i in 25 until 55) {
            low = Math.min(low, smoothed[i].position)
            high = Math.max(high, smoothed[i].position)
        }
        check(high - low < 1e-8, "A noisy sustained hold becomes flat")
        check(
            smoothed.size == original.size &&
                smoothed[0].position == smoothed[smoothed.size - 1].position,
            "Smoothing retains duration and loop closure",
        )
        for (i in 0 until original.size) {
            check(
                Math.abs(smoothed[i].position - original[i].position) <= 0.07,
                "Smoothing preserves the intended shape and travel",
            )
        }
        val bridge: List<MotionEngine.Point> = MotionEngine.bridge(0.1, 0.0, 0.9, 0.0, 400)
        check(bridge.get(bridge.size - 1).t >= 400, "Loop-to-loop transitions take at least 400 ms")
        var engine = MotionEngine()
        engine.reset(0.5)
        engine.playLoop(original)
        engine.input(0.6, 1000L)
        check(
            !engine.replaceLoopIfCurrent(original, smoothed),
            "A delayed result cannot replace a newer live touch",
        )
        engine.reset(0.5)
        engine.playLoop(original)
        check(
            engine.replaceLoopIfCurrent(original, smoothed),
            "A prepared loop replaces its own still-active recording",
        )
        check(
            !engine.replaceLoopIfCurrent(original, smoothed),
            "An old prepared result cannot replace a newer loop",
        )
    }

    @Test
    fun testPreparationAndAdaptiveBlends() {
        val original: MutableList<MotionEngine.Point> = ArrayList()
        val smoothed: MutableList<MotionEngine.Point> = ArrayList()
        for (i in 0..100) {
            val wave: Double = Math.sin(i * Math.PI / 50) * 0.04
            original.add(MotionEngine.Point(i * 20, 0.5 + wave))
            smoothed.add(MotionEngine.Point(i * 20, 0.5 + wave * 0.25))
        }
        val pending = MotionEngine()
        pending.reset(0.5)
        pending.input(0.5, 1000L)
        pending.output(0, 1000L)
        var recording: List<MotionEngine.Point> = pending.release(1020L)
        for (t in 20..400 step 20) {
            check(
                Math.abs(pending.output(t, (1020 + t).toLong()).position - 0.5) < 1e-9,
                "A recording holds position until preparation finishes",
            )
        }
        check(
            pending.active() && pending.replaceLoopIfCurrent(recording, recording),
            "The prepared recording starts after the hold",
        )
        pending.input(0.6, 2000L)
        check(
            !pending.replaceLoopIfCurrent(recording, recording),
            "A new touch rejects stale preparation",
        )
        pending.reset(0.5)
        pending.input(0.5, 3000L)
        recording = pending.release(3020L)
        val stoppedRecording: List<MotionEngine.Point> = recording
        pending.reset(0.5)
        check(
            !pending.replaceLoopIfCurrent(stoppedRecording, stoppedRecording),
            "Stop prevents a prepared loop from restarting playback",
        )
        pending.input(0.5, 4000L)
        recording = pending.release(4020L)
        pending.playLoop(original)
        check(
            !pending.replaceLoopIfCurrent(recording, recording),
            "Selecting another loop rejects stale preparation",
        )
        pending.reset(0.5)
        pending.input(0.5, 5000L)
        recording = pending.release(5020L)
        check(
            pending.startUnsmoothedIfPreparing(recording) &&
                pending.replaceLoopIfCurrent(recording, recording),
            "Disabling smoothing starts the original and accepts its prepared variant later",
        )
        val raw = MotionEngine()
        val filtered = MotionEngine()
        val half = MotionEngine()
        raw.reset(0.5)
        filtered.reset(0.5)
        half.reset(0.5)
        raw.setSmoothingPercent(0)
        half.setSmoothingPercent(50)
        raw.playLoop(original, smoothed)
        filtered.playLoop(original, smoothed)
        half.playLoop(original, smoothed)
        var largestDifference = 0.0
        for (t in 0..1000 step 20) {
            if (t == 800) {
                filtered.setSmoothingPercent(0)
            }
            val a: Double = raw.output(t, (t).toLong()).position
            val b: Double = filtered.output(t, (t).toLong()).position
            val middle: Double = half.output(t, (t).toLong()).position
            if (t >= 400 && t < 800) {
                check(
                    Math.abs(middle - (a + b) / 2) < 1e-8,
                    "Intermediate smoothing blends original and prepared samples",
                )
            }
            if (t < 800) {
                largestDifference = Math.max(largestDifference, Math.abs(a - b))
            }
            if (t >= 820) {
                check(
                    Math.abs(a - b) < 1e-8,
                    "A live smoothing change keeps the current loop phase",
                )
            }
        }
        check(largestDifference > 0.02, "The strength setting changes loop playback")
        expectFailure({ filtered.setSmoothingPercent(101) })
        expectFailure({ filtered.setReduction(-1) })
        expectFailure({ filtered.setReduction(201) })
        val reduced = MotionEngine()
        reduced.reset(0.5)
        reduced.setSmoothingPercent(50)
        reduced.setReduction(10)
        reduced.playLoop(original, smoothed)
        for (t in 0..1000 step 20) {
            if (t == 800) {
                reduced.setReduction(0)
            }
            reduced.output(t, (t).toLong())
            if (t < 400) {
                continue
            }
            val snapshot = requireNotNull(reduced.snapshotAt(t))
            val index: Int = ((snapshot.phase / 2000)).toInt()
            val expected: Double = (original[index].position + smoothed[index].position) / 2
            check(
                Math.abs(reduced.position() - expected) <= ((if (t < 800) 0.00100001 else 1e-8)),
                "Reduction follows blended positions and can be disabled live",
            )
        }
        val small: Int = MotionEngine.adaptiveDuration(0.5, 0.0, 0.5, 0.0)
        val large: Int = MotionEngine.adaptiveDuration(0.1, 0.0, 0.9, 0.0)
        check(
            small == 400 && large > small && large <= 1000,
            "Larger transitions receive a longer bounded bridge",
        )
        check(
            MotionEngine.adaptiveDuration(0.5, 0.0, 0.5, 5.0) > small,
            "Velocity mismatch also lengthens the bridge",
        )
        val adaptive: List<MotionEngine.Point> = MotionEngine.bridge(0.1, 0.0, 0.9, 0.0, large)
        val fixed: List<MotionEngine.Point> = MotionEngine.bridge(0.1, 0.0, 0.9, 0.0, 400)
        var previous = 0.1
        var previousSpeed = 0.0
        var peak = 0.0
        for (point in adaptive) {
            val speed: Double = (point.position - previous) / 0.02
            check(
                Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - previousSpeed) <= 5 + 1e-8,
                "Adaptive bridge respects motion bounds",
            )
            peak = Math.max(peak, Math.abs(speed))
            previous = point.position
            previousSpeed = speed
        }
        check(Math.abs(previous - 0.9) < 1e-8, "The adaptive bridge reaches its endpoint")
        var fixedPeak = 0.0
        previous = 0.1
        for (point in fixed) {
            fixedPeak = Math.max(fixedPeak, Math.abs(point.position - previous) / 0.02)
            previous = point.position
        }
        check(peak < fixedPeak, "The adaptive long-distance bridge lowers peak speed")
    }

    @Test
    fun testPauseAndResumePhase() {
        val original: MutableList<MotionEngine.Point> = ArrayList()
        val smoothed: MutableList<MotionEngine.Point> = ArrayList()
        for (i in 0..200) {
            val wave: Double = Math.sin(i * Math.PI / 100) * 0.1
            original.add(MotionEngine.Point(i * 20, 0.5 + wave))
            smoothed.add(MotionEngine.Point(i * 20, 0.5 + wave * 0.5))
        }
        var engine = MotionEngine()
        engine.reset(0.5)
        engine.playLoop(original, smoothed)
        for (t in 0..1200 step 20) {
            engine.output(t, (10000 + t).toLong())
        }
        val paused = requireNotNull(engine.snapshotAt(800))
        val queued = requireNotNull(engine.snapshotAt(1200))
        check(
            paused.phase > 0 && queued.phase - paused.phase == 40000L,
            "Pause captures the estimated played phase rather than the queued tail",
        )
        engine.reset(0.5)
        check(!engine.active(), "Stopping does not restart the paused loop")
        engine.resumeLoop(paused)
        check(
            engine.snapshotAt(0)?.phase == paused.phase,
            "Pausing again before the first output preserves the resumed phase",
        )
        var previous = 0.5
        var priorSpeed = 0.0
        for (t in 0..1000 step 20) {
            val next: Double = engine.output(t, (20000 + t).toLong()).position
            val speed: Double = (next - previous) / 0.02
            check(
                Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - priorSpeed) <= 5 + 1e-8,
                "Resuming from a paused phase keeps motion bounded",
            )
            if (t == 0) {
                check(
                    engine.snapshotAt(0)?.phase == paused.phase,
                    "Resuming starts its transition at the paused phase",
                )
            }
            previous = next
            priorSpeed = speed
        }
        engine.input(0.6, 30000L)
        check(engine.snapshotAt(1000) == null, "An unfinished touch is not resumable as a loop")
        var recording: List<MotionEngine.Point> = engine.release(30020L)
        val preparing = requireNotNull(engine.snapshotAt(1000))
        check(
            preparing.source === recording && preparing.smoothed == null,
            "A paused unprepared recording retains its original for later preparation",
        )
        engine.reset(0.5)
        engine.resumeLoop(preparing)
        check(
            engine.replaceLoopIfCurrent(recording, recording),
            "Preparation can complete after resuming an unsmoothed recording",
        )
    }

    @Test
    fun testLoopSlots() {
        var low: List<MotionEngine.Point> =
            listOf(
                MotionEngine.Point(0, 0.1),
                MotionEngine.Point(20, 0.1),
                MotionEngine.Point(40, 0.1),
            )
        val library = LoopLibrary()
        check(library.preferredSlot(3) == -1, "No loops available")
        for (i in 0 until LoopLibrary.CAPACITY) {
            check(library.save(low) == i, "Recording fills the lowest empty slot")
        }
        check(library.save(low) == -1, "A full library does not overwrite recordings")
        check(library.preferredSlot(3) == 3, "Remember the last slot")
        check(library.preferredSlot(99) == 0, "Unknown slot falls back to first")
        library.clear(3)
        check(library.preferredSlot(3) == 0, "Deleted slot falls back to first")
        check(library.save(low) == 3, "A cleared slot is reused")
        val random = Random(7)
        for (i in 0 until 100) {
            check(
                library.randomNext(3, random) != 3,
                "Random playback avoids the previous slot when alternatives exist",
            )
        }
        val directory: Path = Files.createTempDirectory("handy-loops-test")
        val file: Path = directory.resolve("loops.dat")
        val temporary: Path = directory.resolve("loops.dat.new")
        try {
            val store = LoopStore(file)
            store.save(library.encode())
            val restored: LoopLibrary = store.load()
            check(
                restored.get(3).equals(low) && restored.save(low) == -1,
                "All slots persist across a reload",
            )
            Files.createDirectory(temporary)
            expectIOException({ store.save(byteArrayOf(1)) })
            check(store.load().get(3).equals(low), "A failed write preserves the previous library")
            Files.delete(temporary)
            Files.write(file, byteArrayOf(1, 2, 3))
            expectIOException(store::load)
            check(Files.size(file) == 3L, "Corrupt data is rejected without overwriting it")
        } finally {
            Files.deleteIfExists(temporary)
            Files.deleteIfExists(file)
            Files.delete(directory)
        }
        for (i in 0 until LoopLibrary.CAPACITY) {
            if (i != 3) {
                library.clear(i)
            }
        }
        check(library.randomNext(3, random) == 3, "One saved loop repeats")
        check(library.preferredSlot(3) == 3, "Remember the last slot")
        check(library.preferredSlot(99) == 3, "Unknown slot falls back to first")
        library.clear(3)
        check(library.preferredSlot(3) == -1, "Last loop removed")
        check(
            library.randomNext(-1, random) == -1,
            "No random loop is selected from an empty library",
        )
        expectFailure({
            library.save(listOf(MotionEngine.Point(0, Double.NaN), MotionEngine.Point(20, 0.5)))
        })
    }

    @Test
    fun testLoopTransitions() {
        var low: List<MotionEngine.Point> =
            listOf(
                MotionEngine.Point(0, 0.1),
                MotionEngine.Point(20, 0.1),
                MotionEngine.Point(40, 0.1),
            )
        var high: List<MotionEngine.Point> =
            listOf(
                MotionEngine.Point(0, 0.9),
                MotionEngine.Point(20, 0.9),
                MotionEngine.Point(40, 0.9),
            )
        var engine = MotionEngine()
        engine.reset(0.5)
        engine.playLoop(low)
        val cycles = AtomicInteger()
        engine.setRandomNext(
            cycle@{
                var next: List<MotionEngine.Point> =
                    (if (cycles.getAndIncrement() % 2 == 0) high else low)
                return@cycle MotionEngine.LoopChoice(next, next)
            }
        )
        var previous = 0.5
        var priorSpeed = 0.0
        for (t in 0 until 5000 step 20) {
            if (t == 1000) {
                engine.playLoop(high)
            }
            val next: Double = engine.output(t, (10000 + t).toLong()).position
            val speed: Double = (next - previous) / 0.02
            check(
                Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - priorSpeed) <= 5 + 1e-8,
                "Manual and random transitions respect speed and acceleration bounds",
            )
            previous = next
            priorSpeed = speed
        }
        check(cycles.get() > 2, "Random playback advances repeatedly at loop boundaries")
        engine.reset(previous)
        check(!engine.active(), "Stop does not restart a saved loop")
    }

    private fun interface IOAction {
        fun run()
    }

    private fun expectIOException(action: IOAction) {
        try {
            action.run()
        } catch (expected: IOException) {
            return
        }
        throw AssertionError("Expected an I/O failure")
    }

    private fun expectFailure(action: Runnable) {
        try {
            action.run()
        } catch (expected: RuntimeException) {
            return
        }
        throw AssertionError("Expected an explicit failure")
    }
}
