package app.handy.phone.direct;

import java.util.List;
import java.util.ArrayList;
import java.util.Random;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

public final class CoreTest {
    private static void check(
        boolean condition,
        String message
    ) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        double temp = Rpc.motorTemperature(Rpc.message(842, Rpc.decimal(3, 59.5f)));
        check(temp == 59.5, "Motor temperature in slider response");
        Rpc.requireCoolMotor(temp);
        expectFailure(() -> Rpc.requireCoolMotor(60));
        expectFailure(() -> Rpc.requireCoolMotor(75));
        expectFailure(() -> Rpc.requireCoolMotor(Rpc.motorTemperature(Rpc.message(842, Rpc.decimal(1, 0.1f)))));
        expectFailure(() -> Rpc.requireCoolMotor(Double.NaN));
        var plateau = List.of(
            new MotionEngine.Point(0, 0), new MotionEngine.Point(20, 0.5),
            new MotionEngine.Point(40, 1), new MotionEngine.Point(60, 1),
            new MotionEngine.Point(80, 1), new MotionEngine.Point(100, 0)
        );
        check(MotionEngine.simplify(plateau, 0).equals(plateau), "Reduction off");
        check(MotionEngine.simplify(plateau, 10).equals(List.of(
            plateau.get(0), plateau.get(2), plateau.get(4), plateau.get(5)
        )), "Keep corners and both ends of a hold");
        var bump = List.of(new MotionEngine.Point(0, 0), new MotionEngine.Point(20, 0.005), new MotionEngine.Point(40, 0));
        check(MotionEngine.simplify(bump, 10).size() == 3, "Preserve peak above tolerance");
        check(MotionEngine.simplify(bump, 100).size() == 2, "Remove peak below tolerance");

        byte[] request = Rpc.request(
            7,
            860,
            Rpc.integer(
                1,
                42
            )
        );
        byte[] payload = Rpc.body(
            request,
            2
        );
        check(
            Rpc.value(
                request,
                1
            ) == 1 && Rpc.value(
                payload,
                2
            ) == 7,
            "RPC envelope and request ID"
        );
        check(
            Rpc.value(
                Rpc.body(
                    payload,
                    860
                ),
                1
            ) == 42,
            "HSP method payload"
        );
        byte[] encoded = Rpc.add(
            List.of(new MotionEngine.Point(
                    20,
                    0.8
                )),
            0
        );
        check(
            Rpc.value(
                Rpc.body(
                    encoded,
                    1
                ),
                2
            ) == 80,
            "HSP position uses 0-100"
        );
        expectFailure(() -> Rpc.fields(new byte[] {10, 8, 1}));
        expectFailure(() -> Rpc.checkResponse(Rpc.message(
                    2,
                    Rpc.integer(
                        1,
                        100021
                    )
                )));
                Rpc.validateResponse(
                    Rpc.integer(
                        1,
                        7
                    ),
                    715
                );
                expectFailure(() -> Rpc.validateResponse(
                    Rpc.integer(
                        1,
                        7
                    ),
                    713
                ));

        MotionEngine engine = new MotionEngine();
        engine.reset(0.2);
        engine.input(
            0.9,
            1000
        );
        double previous = 0.2;
        for (int t = 0; t <= 400; t += 20) {
            double value = engine.output(
                    t,
                    1000 + t
                ).position();
            check(
                value >= 0 && value <= 1 && Math.abs(value - previous) <= 0.2 + 1e-9,
                "Bounded loop-to-touch approach"
            );
            previous = value;
        }
        check(
            Math.abs(previous - 0.9) < 0.01,
            "Approach catches held thumb"
        );
        List<MotionEngine.Point> firstRecording = engine.release(1400);
        engine.replaceLoopIfCurrent(
            firstRecording,
            firstRecording
        );
        for (int t = 420; t <= 6000; t += 20) {
            double value = engine.output(
                    t,
                    1000 + t
                ).position();
            check(
                Math.abs(value - previous) < 0.21,
                "Loop continues without a seam jump in the background"
            );
            previous = value;
        }
        engine.input(
            0.1,
            7000
        );
        double value = engine.output(
                6020,
                7000
            ).position();
        check(
            Math.abs(value - previous) < 0.21,
            "New touch does not teleport from the loop"
        );
        engine.reset(value);
        check(
            !engine.active(),
            "Stop clears loop and touch"
        );
        engine.input(
            0.5,
            8000
        );
        expectFailure(() -> engine.output(
                0,
                9200
            ));
        engine.reset(0.5);
        double prior = 0.5;
        double priorVelocity = 0;
        for (int t = 0; t < 600; t += 20) {
            engine.input(
                t < 300 ? 1 : 0,
                10000 + t
            );
            double next = engine.output(
                    t,
                    10000 + t
                ).position();
            double speed = (next - prior) / 0.02;
            check(
                Math.abs(speed) <= 10 + 1e-9,
                "Live speed bound"
            );
            check(
                Math.abs(speed - priorVelocity) <= 5 + 1e-9,
                "Live acceleration bound"
            );
            prior = next;
            priorVelocity = speed;
        }
        List<MotionEngine.Point> secondRecording = engine.release(10600);
        engine.replaceLoopIfCurrent(
            secondRecording,
            secondRecording
        );
        for (int t = 600; t < 4000; t += 20) {
            double next = engine.output(
                    t,
                    10000 + t
                ).position();
            double speed = (next - prior) / 0.02;
            check(
                Math.abs(speed - priorVelocity) <= 5 + 1e-9,
                "Release and repeated loop acceleration bound"
            );
            prior = next;
            priorVelocity = speed;
        }
        engine.input(
            0.6,
            15000
        );
        engine.input(
            0.2,
            14990
        );
        check(
            engine.touching(),
            "Older coalesced samples do not cancel a new touch"
        );
        check(Rpc.battery(Rpc.message(1, Rpc.join(Rpc.integer(1, 84), Rpc.integer(18, 1))))
            .equals(new Rpc.Battery(84, true)), "Battery level and charging notification");
        check(Rpc.battery(Rpc.message(1, new byte[0])).level() == 0, "Empty state means depleted battery");
        check(Rpc.battery(new byte[0]) == null && Rpc.battery(Rpc.message(1, Rpc.integer(1, 101))) == null,
            "Unsupported or invalid battery data stays hidden");
        check(Rpc.playbackTime(Rpc.message(861, Rpc.message(1, Rpc.integer(5, 1234)))) == 1234,
            "Read device clock from add acknowledgement");
        check(Rpc.playbackTime(new byte[0]) == -1, "Missing telemetry is not a zero clock");
        check(Rpc.slideProfile(Rpc.message(2019, new byte[0])).equals("Balanced"), "Implicit default profile");
        check(Rpc.slideProfile(Rpc.message(2019, Rpc.integer(1, 5))).equals("Fluid"), "Fluid profile");
        check(Rpc.slideProfile(Rpc.message(2019, Rpc.join(Rpc.integer(1, 2), Rpc.integer(2, 1), Rpc.integer(5, 5))))
            .equals("Sport (modified)"), "Report live profile and unsaved tuning independently of boot profile");
        expectFailure(() -> Rpc.slideProfile(new byte[0]));
        String fw = Rpc.firmware(Rpc.message(718, Rpc.message(3, "4.4.1".getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        check(fw.equals("4.4.1") && Rpc.supportsHspOptions(fw) && Rpc.supportsHspOptions("v4.10.0-beta"),
            "Read public firmware version and compare multi-digit minors");
        check(!Rpc.supportsHspOptions("4.3.9") && !Rpc.supportsHspOptions("") && !Rpc.supportsHspOptions("4.0"),
            "Do not send optional commands to earlier or unknown firmware");
        check(Rpc.optionEnabled(Rpc.message(874, Rpc.message(1, Rpc.integer(16, 1))), 874)
            && Rpc.optionEnabled(Rpc.message(873, Rpc.message(1, Rpc.integer(14, 1))), 873)
            && !Rpc.optionEnabled(Rpc.message(874, Rpc.message(1, new byte[0])), 874), "Confirm reported HSP options");
        expectFailure(() -> Rpc.optionEnabled(new byte[0], 874));
        check(Math.abs(Rpc.sliderPosition(Rpc.message(842, Rpc.decimal(1, 0.86f))) - 0.86) < 1e-6,
            "Measured slider position is already a fraction");
        check(Rpc.sliderPosition(Rpc.message(842, Rpc.decimal(2, 0f))) == 0, "Default slider position is zero");
        expectFailure(() -> Rpc.sliderPosition(Rpc.message(842, Rpc.decimal(1, 1.5f))));
        expectFailure(() -> Rpc.sliderPosition(Rpc.message(842, Rpc.decimal(1, Float.NaN))));
        BleQueueTiming reads = new BleQueueTiming();
        check(reads.canSample(20, 240) && !reads.canSample(100, 240), "Only sample with queue headroom");
        reads.acknowledge(35);
        check(!reads.canSample(35, 240) && reads.canSample(35, reads.recordedEnd(0, 240, 160)),
            "A short recorded interval still reserves enough time for a measured sample");
        reads.acknowledge(100);
        check(!reads.canSample(0, 600), "Skip telemetry on slow connections");
        testMinimumSpeed();
        testBluetoothReduction();
        BleQueueTiming timing = new BleQueueTiming();
        int tail = timing.lookAhead();
        int elapsed = 0;
        // A 120 ms acknowledged write plus the 20 ms refill interval would drain the old 100 ms queue.
        for (int i = 0; i < 1000; i++) {
            int writeDuration = i % 11 == 0 ? 180 : 120;
            elapsed += writeDuration + 20;
            int end = timing.end(
                elapsed,
                tail
            );
            check(
                end > elapsed,
                "The queue stays ahead with repeated slow acknowledgements"
            );
            tail = end;
            timing.acknowledge(writeDuration);
        }
        timing.acknowledge(300);
        check(
            timing.lookAhead() >= 400,
            "The queue grows after a slow acknowledgement"
        );
        long source = timing.sourceTime(
            10000,
            500,
            240
        );
        check(
            timing.sourceTime(
                10000,
                520,
                400
            ) >= source,
            "Growing the queue cannot replay older touch samples"
        );
        expectFailure(() -> timing.end(
            1001,
            1000
        ));
        timing.acknowledge(1000);
        check(
            timing.lookAhead() == 600,
            "The adaptive queue has a bounded maximum"
        );
        timing.reset();
        check(
            timing.lookAhead() == 240,
            "A new stream discards old latency measurements"
        );
        engine.reset(0.5);
        engine.input(
            0.5,
            8000
        );
        expectFailure(() -> engine.checkFresh(9001));
        testLoopSlots();
        testLoopTransitions();
        testLoopSpeed();
        testLoopSpeedRamp();
        testPausedGraph();
        testLoopSmoothing();
        testPreparationAndAdaptiveBlends();
        testPauseAndResumePhase();
        testStrokeRange();
        System.out.println("Core tests passed: RPC, motion, slots, persistence and Bluetooth queue timing.");
    }

    private static void testLoopSpeed() {
        List<MotionEngine.Point> loop = new ArrayList<>();
        for (int i = 0; i <= 200; i++) loop.add(new MotionEngine.Point(
            i * 20,
            0.5 + Math.min(
                i,
                200 - i
            ) * 0.0005
        ));
        for (int percent : new int[] {25, 100, 200}) {
            MotionEngine engine = new MotionEngine();
            engine.reset(0.5);
            engine.setLoopSpeedPercent(percent);
            engine.playLoop(loop);
            AtomicInteger cycles = new AtomicInteger();
            engine.setRandomNext(() -> {
                cycles.incrementAndGet();
                return null;
            });
            int boundary = 380 + 400000 / percent;
            for (int t = 0; t <= boundary; t += 20) {
                double position = engine.output(
                    t,
                    10000 + t
                ).position();
                if (t == 1040) {
                    double phase = 660.0 * percent / 100;
                    double expected = 0.5 + Math.min(
                        phase / 20,
                        200 - phase / 20
                    ) * 0.0005;
                    check(
                        Math.abs(position - expected) < 0.0002,
                        "Playback samples the recorded shape at the selected speed"
                    );
                }
                check(
                    cycles.get() == (t < boundary ? 0 : 1),
                    "Random selection occurs at the speed-adjusted loop boundary"
                );
            }
        }

        MotionEngine changing = new MotionEngine();
        changing.reset(0.5);
        changing.setLoopSpeedPercent(25);
        changing.playLoop(loop);
        AtomicInteger cycles = new AtomicInteger();
        changing.setRandomNext(() -> {
            cycles.incrementAndGet();
            return null;
        });
        double previous = 0.5;
        double priorSpeed = 0;
        for (int t = 0; t <= 3840; t += 20) {
            if (t == 2060) changing.setLoopSpeedPercent(200);
            double next = changing.output(
                t,
                20000 + t
            ).position();
            double speed = (next - previous) / 0.02;
            check(
                Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - priorSpeed) <= 5 + 1e-8,
                "Changing speed preserves bounded motion"
            );
            check(
                cycles.get() == (t < 3840 ? 0 : 1),
                "Changing speed preserves loop phase"
            );
            previous = next;
            priorSpeed = speed;
        }
        expectFailure(() -> changing.setLoopSpeedPercent(24));
        expectFailure(() -> changing.setLoopSpeedPercent(201));
        changing.reset(0.5);
        check(
            changing.loopSpeedPercent() == 200,
            "Stopping preserves the selected loop speed"
        );

        MotionEngine slowTouch = new MotionEngine();
        MotionEngine fastTouch = new MotionEngine();
        slowTouch.setLoopSpeedPercent(25);
        fastTouch.setLoopSpeedPercent(200);
        for (int t = 0; t <= 400; t += 20) {
            double input = 0.5 + t / 2000.0;
            slowTouch.input(
                input,
                1000 + t
            );
            fastTouch.input(
                input,
                1000 + t
            );
            check(
                slowTouch.output(
                    t,
                    1000 + t
                ).equals(fastTouch.output(
                    t,
                    1000 + t
                )),
                "Loop speed does not affect live touch"
            );
        }
        check(
            slowTouch.release(1400).equals(fastTouch.release(1400)),
            "Loop speed does not alter saved recordings"
        );
    }

    private static void testLoopSpeedRamp() {
        Random expectedRandom = new Random(42);
        long firstDuration = 300000L + expectedRandom.nextInt(420001);
        long secondDuration = 300000L + expectedRandom.nextInt(420001);
        LoopSpeedRamp ramp = new LoopSpeedRamp(new Random(42));
        ramp.setManual(
            25,
            0
        );
        ramp.setEnabled(
            true,
            1000
        );
        check(
            ramp.advance(1000 + firstDuration / 2) == 25 + (int) (175 * (firstDuration / 2) / firstDuration),
            "Automatic speed increases linearly over its selected duration"
        );
        check(
            ramp.advance(1000 + firstDuration - 1) < 200 && ramp.advance(1000 + firstDuration) == 200 && ramp.enabled(),
            "Automatic speed reaches its target at the chosen time and stays enabled"
        );
        long dragStart = 2000 + firstDuration;
        ramp.beginDrag(dragStart);
        ramp.setManual(
            80,
            dragStart
        );
        check(
            ramp.advance(dragStart + 900000) == 80,
            "Automatic speed does not move while the thumb is held"
        );
        long release = dragStart + 900000;
        ramp.endDrag(release);
        check(
            ramp.advance(release + secondDuration - 1) < 200 && ramp.advance(release + secondDuration) == 200,
            "Releasing the thumb chooses a fresh 5-to-12-minute ramp"
        );
        ramp.beginDrag(release + secondDuration);
        ramp.setManual(
            40,
            release + secondDuration
        );
        ramp.endDrag(release + secondDuration);
        int frozen = ramp.setEnabled(
            false,
            release + secondDuration + 30000
        );
        check(
            ramp.advance(release + secondDuration + 900000) == frozen && !ramp.enabled(),
            "Turning the ramp off holds the current speed"
        );
        expectFailure(() -> ramp.setManual(
            201,
            0
        ));
    }

    private static void testStrokeRange() {
        check(StrokeRange.trackInput(0, 50, true) == 1
            && StrokeRange.trackInput(0.25, 50, true) == 0.5
            && StrokeRange.trackInput(0.5, 50, true) == 0
            && StrokeRange.trackInput(0.8, 50, true) == 0,
            "Top track maps its upper half to the full input range and clamps below it");
        check(StrokeRange.trackInput(0.2, 50, false) == 1
            && StrokeRange.trackInput(0.5, 50, false) == 1
            && StrokeRange.trackInput(0.75, 50, false) == 0.5
            && StrokeRange.trackInput(1, 50, false) == 0,
            "Bottom track maps its lower half to the full input range and clamps above it");
        check(StrokeRange.trackInput(0.25, 100, true) == 0.75
            && StrokeRange.trackInput(0.25, 100, false) == 0.75,
            "Full track preserves the original touch mapping");
        expectFailure(() -> StrokeRange.trackInput(Double.NaN, 50, true));
        StrokeRange range = new StrokeRange();
        range.reset(0.5);
        for (int i = 0; i < 80; i++) {
            double logical = 0.5 + 0.3 * Math.sin(i * 0.1);
            check(Math.abs(range.output(logical) - logical) < 1e-9, "Full range preserves feasible output");
        }
        range.reset(0.2);
        range.setPercent(50);
        check(range.logicalPosition(0.75) == 0.5 && range.logicalPosition(0.2) == 0, "Physical start maps into the selected range");
        double previous = 0.2;
        double priorVelocity = 0;
        for (int i = 0; i < 100; i++) {
            double next = range.output(0);
            double speed = (next - previous) / 0.02;
            check(Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - priorVelocity) <= 5 + 1e-8,
                "A narrowed range transitions with bounded velocity and acceleration");
            previous = next;
            priorVelocity = speed;
        }
        check(Math.abs(previous - 0.5) < 1e-6, "50% range maps minimum to the midpoint");
        for (int i = 0; i < 100; i++) previous = range.output(1);
        check(Math.abs(previous - 1) < 1e-6, "50% range maps maximum to the top");
        MotionEngine engine = new MotionEngine();
        engine.reset(1);
        range.reset(1);
        priorVelocity = 0;
        previous = 1;
        for (int i = 0; i < 2000; i++) {
            long now = 10000 + i * 20L;
            engine.input((i / 10) % 2 == 0 ? 0 : 1, now);
            double next = range.output(engine.output(i * 20, now).position());
            double speed = (next - previous) / 0.02;
            check(next >= 0.5 - 1e-8 && next <= 1 + 1e-8,
                "50% range contains ongoing bounded live motion");
            check(Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - priorVelocity) <= 5 + 1e-8,
                "Range mapping preserves motion bounds during live direction changes");
            previous = next;
            priorVelocity = speed;
        }
        range.setTop(false);
        check(range.logicalPosition(0.25) == 0.5 && range.logicalPosition(0.9) == 1,
            "Bottom range maps physical positions into logical playback positions");
        for (int i = 0; i < 100; i++) {
            double next = range.output(0.3);
            double speed = (next - previous) / 0.02;
            check(Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - priorVelocity) <= 5 + 1e-8,
                "Switching from top to bottom preserves motion bounds");
            previous = next;
            priorVelocity = speed;
        }
        check(Math.abs(previous - 0.15) < 1e-6, "50% bottom range maps positions to the lower half");
        for (int i = 0; i < 100; i++) previous = range.output(1);
        check(Math.abs(previous - 0.5) < 1e-6, "50% bottom range maps maximum to the midpoint");
        for (int i = 0; i < 100; i++) previous = range.output(0);
        check(Math.abs(previous) < 1e-6, "50% bottom range maps minimum to the bottom");
        range.setPercent(75);
        for (int i = 0; i < 100; i++) previous = range.output(1);
        check(Math.abs(previous - 0.75) < 1e-6, "75% bottom range maps maximum to 75%");
        range.setTop(true);
        for (int i = 0; i < 100; i++) previous = range.output(0);
        check(Math.abs(previous - 0.25) < 1e-6, "75% range maps minimum to 25%");
        range.setPercent(100);
        for (int i = 0; i < 100; i++) previous = range.output(0);
        check(Math.abs(previous) < 1e-6, "Restoring full range restores the original minimum");
        expectFailure(() -> range.setPercent(49));
        expectFailure(() -> range.setPercent(101));
    }

    private static void testPausedGraph() {
        StrokeHistory graph = new StrokeHistory();
        graph.update(0.5, true);
        graph.acknowledged(List.of(
            new MotionEngine.Point(0, 0.301),
            new MotionEngine.Point(20, 0.304),
            new MotionEngine.Point(120, 0.716)
        ));
        graph.acknowledged(List.of(new MotionEngine.Point(180, 0.724)));
        graph.update(0, true);
        List<StrokeHistory.Sample> samples = graph.samples();
        check(samples.size() == 4 && samples.get(0).position() == 0.30 && samples.get(1).position() == 0.30
            && samples.get(2).position() == 0.72 && samples.get(3).position() == 0.72,
            "Keep every rounded target across multiple acknowledged batches");
        check(samples.get(1).timeMs() - samples.get(0).timeMs() == 20
            && samples.get(2).timeMs() - samples.get(1).timeMs() == 100
            && samples.get(3).timeMs() - samples.get(2).timeMs() == 60, "Graph spacing follows timestamps");
        graph.measure(80, 0.42);
        graph.measure(79, 0.50);
        graph.measure(190, 0.50);
        check(graph.measurements().size() == 1 && graph.measurements().get(0).timeMs() == samples.get(0).timeMs() + 80
            && graph.measurements().get(0).position() == 0.42, "Measurements align with playback, not queue tail");
        graph.update(0, false);
        graph.measure(180, 0.5);
        check(graph.measurements().size() == 1, "Paused graph never fabricates measurements");
        graph.samplePaused();
        graph.samplePaused();
        check(graph.paused() && graph.position() == 0.72 && graph.samples().get(6).paused(),
            "Pause holds the last acknowledged position");
        graph.update(0, true);
        check(graph.position() == 0.72 && graph.samples().size() == 7, "Resume adds no artificial target");
        graph.acknowledged(List.of(new MotionEngine.Point(0, 0.6)));
        check(!graph.paused() && graph.position() == 0.6 && graph.samples().get(7).timeMs() > graph.samples().get(6).timeMs(),
            "A new timestamp origin continues the graph");
        graph.acknowledged(List.of(new MotionEngine.Point(StrokeHistory.WINDOW_MS, 0.8)));
        check(graph.measurements().isEmpty(), "Trim expired measured positions");
        check(graph.samples().size() == 2 && samples.size() == 4, "Time window trims old targets without changing snapshots");
    }

    private static void testMinimumSpeed() {
        var loop = List.of(
            new MotionEngine.Point(0, 0), new MotionEngine.Point(500, 0.12),
            new MotionEngine.Point(1000, 0.96), new MotionEngine.Point(1400, 0.96),
            new MotionEngine.Point(1900, 0.84), new MotionEngine.Point(2400, 0)
        );
        check(LoopTiming.retime(loop, 0, 25, 100) == loop, "Off preserves the input");
        check(LoopTiming.retime(loop, 12, 100, 100).equals(loop), "Fast enough at normal speed");
        var retimed = LoopTiming.retime(loop, 12, 25, 100);
        check(retimed.get(1).t() == 250 && retimed.get(4).t() == 1650, "Both directions reach target speed");
        for (int i = 0; i < loop.size(); i++) {
            check(retimed.get(i).position() == loop.get(i).position(), "Retiming keeps all positions");
            if (i != 1 && i != 4) check(loop.get(i).equals(retimed.get(i)), "Turns, holds and duration stay fixed");
        }
        check(LoopTiming.retime(loop, 12, 25, 50).get(1).t() == 125, "Stroke range scales speed");
        var slow = List.of(new MotionEngine.Point(0, 0), new MotionEngine.Point(500, 0.01),
            new MotionEngine.Point(1000, 0.02));
        check(LoopTiming.retime(slow, 12, 25, 100).equals(slow), "Uniform slow motion never gains a hold");
        var engine = new MotionEngine();
        expectFailure(() -> engine.setMinimumSpeed(21, 100));
        expectFailure(() -> engine.setMinimumSpeed(-1, 100));
        engine.reset(0);
        engine.setLoopSpeedPercent(25);
        engine.setMinimumSpeed(12, 100);
        var samples = new ArrayList<MotionEngine.Point>();
        for (int t = 0; t <= 1000; t += 20) {
            samples.add(new MotionEngine.Point(t, t <= 500 ? 0.12 * t / 500 : 0.12 + 0.84 * (t - 500) / 500));
        }
        engine.playLoop(samples);
        engine.setReduction(10);
        for (int t = 0; t <= 2000; t += 20) {
            engine.output(t, t);
            if (engine.snapshotAt(t).phase() == 25000) {
                check(Math.abs(engine.position() - 0.12) < 1e-6, "Playback follows retimed curve after reduction");
                return;
            }
        }
        throw new AssertionError("Retimed loop did not advance");
    }

    private static void testBluetoothReduction() {
        BlePointReducer reducer = new BlePointReducer();
        List<MotionEngine.Point> sent = new ArrayList<>();
        for (int i = 0; i <= 10; i++) reducer.add(new MotionEngine.Point(i * 20, 0.2 + i * 0.002), 100, sent);
        check(sent.size() == 3 && sent.get(1).t() == 100 && sent.get(2).t() == 200,
            "Slow ramp sends only timed endpoints across ticks");
        reducer.add(new MotionEngine.Point(220, 0.22), 100, sent);
        reducer.add(new MotionEngine.Point(240, 0.22), 100, sent);
        reducer.add(new MotionEngine.Point(260, 0.2201), 100, sent);
        reducer.add(new MotionEngine.Point(280, 0.22), 100, sent);
        reducer.flush(sent);
        check(sent.get(3).t() == 240 && sent.get(4).t() == 260 && sent.get(5).t() == 280,
            "Keep hold boundaries and small reversals");
        reducer.reset();
        sent.clear();
        BleQueueTiming timing = new BleQueueTiming();
        for (int t = 0; t <= 2000; t += 20) {
            int elapsed = Math.max(0, t - 240);
            if (t > 240) timing.end(elapsed, reducer.emittedTime());
            reducer.add(new MotionEngine.Point(t, 0.4), 160, sent);
            if (t == 240 || timing.needsRefill(elapsed, reducer.emittedTime())) reducer.flush(sent);
            if (t >= 240) check(reducer.emittedTime() >= elapsed + 120, "Retain queue reserve");
        }
        check(sent.size() < 30, "Long hold coalesced");
        timing.acknowledge(130);
        check(timing.needsRefill(0, 240), "Slow writes trigger earlier refill");
        reducer.reset();
        sent.clear();
        for (int t = 0; t <= 100; t += 20) reducer.add(new MotionEngine.Point(t, 0.5), 20, sent);
        check(sent.size() == 6, "20 ms sends every sample");

        for (int i = 0; i <= 27; i++) {
            check(BlePointReducer.progressFor(BlePointReducer.gapAt(i)) == i, "Interval slider round trip");
        }
        reducer.reset();
        sent.clear();
        // One percent per second, with the same refill policy as the service.
        int tail = -20;
        timing.reset();
        for (int elapsed = 0; elapsed <= 2000; elapsed += 20) {
            int end = elapsed == 0 ? 240 : timing.recordedEnd(elapsed, reducer.emittedTime(), 2000);
            while (tail + 20 <= end || (timing.needsRefill(elapsed, reducer.emittedTime(), 2000) && reducer.extendingRamp(2000))) {
                tail += 20;
                double x = 0.2 + Math.max(0, Math.min(2000, tail - 300)) / 100000.0;
                reducer.add(new MotionEngine.Point(tail, x), 2000, sent);
            }
            if (elapsed == 0 || timing.needsRefill(elapsed, reducer.emittedTime(), 2000)) reducer.flush(sent);
        }
        check(timing.recordedEnd(0, 100, 500) == 760 && timing.needsRefill(0, 600, 500)
            && !timing.needsRefill(0, 280, 0), "Recorded ramps refill sooner than touch");
        check(sent.stream().anyMatch(p -> p.t() == 300 && Rpc.positionPercent(p) == 20)
            && sent.stream().noneMatch(p -> p.t() > 300 && p.t() < 2300)
            && sent.stream().anyMatch(p -> p.t() == 2300 && Rpc.positionPercent(p) == 22),
            "Queue refills preserve the two endpoints of a straight two-second ramp");
        reducer.reset();
        sent.clear();
        for (int t = 0; t <= 3000; t += 20) {
            reducer.add(new MotionEngine.Point(t, 0.2 + Math.min(t, 1000) / 50000.0), 2000, sent);
        }
        check(sent.get(1).t() == 1000 && sent.get(2).t() == 1160,
            "One-second 20 to 22 percent ramp ends at hold, then uses short intervals");
        reducer.reset();
        sent.clear();
        for (int t = 0; t <= 2500; t += 20) {
            reducer.add(new MotionEngine.Point(t, 0.32 + t * 0.00016), 1000, sent);
        }
        reducer.flush(sent);
        check(sent.size() == 4 && sent.get(0).t() == 0 && sent.get(1).t() == 1000
            && sent.get(2).t() == 2000 && sent.get(3).t() == 2500,
            "Whole-percent crossings do not add targets between interval boundaries");
    }

    private static void testLoopSmoothing() {
        List<MotionEngine.Point> original = new ArrayList<>();
        for (int i = 0; i <= 100; i++) {
            double position;
            if (i < 20) position = 0.1 + i * 0.025;
            else if (i < 60) position = 0.6 + (i % 2 == 0 ? 0.008 : -0.008);
            else if (i < 80) position = 0.6 - (i - 60) * 0.025;
            else position = 0.1;
            original.add(new MotionEngine.Point(
                i * 20,
                position
            ));
        }
        List<MotionEngine.Point> smoothed = LoopSmoother.smooth(original);
        check(
            original.get(30).position() != original.get(31).position(),
            "The original saved samples are unchanged"
        );
        double low = 1;
        double high = 0;
        for (int i = 25; i < 55; i++) {
            low = Math.min(
                low,
                smoothed.get(i).position()
            );
            high = Math.max(
                high,
                smoothed.get(i).position()
            );
        }
        check(
            high - low < 1e-8,
            "A noisy sustained hold becomes flat"
        );
        check(
            smoothed.size() == original.size()
                && smoothed.get(0).position() == smoothed.get(smoothed.size() - 1).position(),
            "Smoothing retains duration and loop closure"
        );
        for (int i = 0; i < original.size(); i++) {
            check(
                Math.abs(smoothed.get(i).position() - original.get(i).position()) <= 0.07,
                "Smoothing preserves the intended shape and travel"
            );
        }
        List<MotionEngine.Point> bridge = MotionEngine.bridge(
            0.1,
            0,
            0.9,
            0,
            400
        );
        check(
            bridge.get(bridge.size() - 1).t() >= 400,
            "Loop-to-loop transitions take at least 400 ms"
        );
        MotionEngine engine = new MotionEngine();
        engine.reset(0.5);
        engine.playLoop(original);
        engine.input(
            0.6,
            1000
        );
        check(
            !engine.replaceLoopIfCurrent(
                original,
                smoothed
            ),
            "A delayed result cannot replace a newer live touch"
        );
        engine.reset(0.5);
        engine.playLoop(original);
        check(
            engine.replaceLoopIfCurrent(
                original,
                smoothed
            ),
            "A prepared loop replaces its own still-active recording"
        );
        check(
            !engine.replaceLoopIfCurrent(
                original,
                smoothed
            ),
            "An old prepared result cannot replace a newer loop"
        );
    }

    private static void testPreparationAndAdaptiveBlends() {
        List<MotionEngine.Point> original = new ArrayList<>();
        List<MotionEngine.Point> smoothed = new ArrayList<>();
        for (int i = 0; i <= 100; i++) {
            double wave = Math.sin(i * Math.PI / 50) * 0.04;
            original.add(new MotionEngine.Point(
                i * 20,
                0.5 + wave
            ));
            smoothed.add(new MotionEngine.Point(
                i * 20,
                0.5 + wave * 0.25
            ));
        }
        MotionEngine pending = new MotionEngine();
        pending.reset(0.5);
        pending.input(
            0.5,
            1000
        );
        pending.output(
            0,
            1000
        );
        List<MotionEngine.Point> recording = pending.release(1020);
        for (int t = 20; t <= 400; t += 20) {
            check(
                Math.abs(pending.output(
                    t,
                    1020 + t
                ).position() - 0.5) < 1e-9,
                "A recording holds position until preparation finishes"
            );
        }
        check(
            pending.active() && pending.replaceLoopIfCurrent(
                recording,
                recording
            ),
            "The prepared recording starts after the hold"
        );
        pending.input(
            0.6,
            2000
        );
        check(
            !pending.replaceLoopIfCurrent(
                recording,
                recording
            ),
            "A new touch rejects stale preparation"
        );
        pending.reset(0.5);
        pending.input(
            0.5,
            3000
        );
        recording = pending.release(3020);
        List<MotionEngine.Point> stoppedRecording = recording;
        pending.reset(0.5);
        check(
            !pending.replaceLoopIfCurrent(
                stoppedRecording,
                stoppedRecording
            ),
            "Stop prevents a prepared loop from restarting playback"
        );
        pending.input(
            0.5,
            4000
        );
        recording = pending.release(4020);
        pending.playLoop(original);
        check(
            !pending.replaceLoopIfCurrent(
                recording,
                recording
            ),
            "Selecting another loop rejects stale preparation"
        );
        pending.reset(0.5);
        pending.input(
            0.5,
            5000
        );
        recording = pending.release(5020);
        check(
            pending.startUnsmoothedIfPreparing(recording) && pending.replaceLoopIfCurrent(
                recording,
                recording
            ),
            "Disabling smoothing starts the original and accepts its prepared variant later"
        );
        MotionEngine raw = new MotionEngine();
        MotionEngine filtered = new MotionEngine();
        MotionEngine half = new MotionEngine();
        raw.reset(0.5);
        filtered.reset(0.5);
        half.reset(0.5);
        raw.setSmoothingPercent(0);
        half.setSmoothingPercent(50);
        raw.playLoop(
            original,
            smoothed
        );
        filtered.playLoop(
            original,
            smoothed
        );
        half.playLoop(
            original,
            smoothed
        );
        double largestDifference = 0;
        for (int t = 0; t <= 1000; t += 20) {
            if (t == 800) filtered.setSmoothingPercent(0);
            double a = raw.output(
                t,
                t
            ).position();
            double b = filtered.output(
                t,
                t
            ).position();
            double middle = half.output(
                t,
                t
            ).position();
            if (t >= 400 && t < 800) check(
                Math.abs(middle - (a + b) / 2) < 1e-8,
                "Intermediate smoothing blends original and prepared samples"
            );
            if (t < 800) largestDifference = Math.max(
                largestDifference,
                Math.abs(a - b)
            );
            if (t >= 820) check(
                Math.abs(a - b) < 1e-8,
                "A live smoothing change keeps the current loop phase"
            );
        }
        check(
            largestDifference > 0.02,
            "The strength setting changes loop playback"
        );
        expectFailure(() -> filtered.setSmoothingPercent(101));
        expectFailure(() -> filtered.setReduction(-1));
        expectFailure(() -> filtered.setReduction(201));
        MotionEngine reduced = new MotionEngine();
        reduced.reset(0.5);
        reduced.setSmoothingPercent(50);
        reduced.setReduction(10);
        reduced.playLoop(original, smoothed);
        for (int t = 0; t <= 1000; t += 20) {
            if (t == 800) reduced.setReduction(0);
            reduced.output(t, t);
            if (t < 400) continue;
            var snapshot = reduced.snapshotAt(t);
            int index = (int) (snapshot.phase() / 2000);
            double expected = (original.get(index).position() + smoothed.get(index).position()) / 2;
            check(Math.abs(reduced.position() - expected) <= (t < 800 ? 0.00100001 : 1e-8),
                "Reduction follows blended positions and can be disabled live");
        }
        int small = MotionEngine.adaptiveDuration(
            0.5,
            0,
            0.5,
            0
        );
        int large = MotionEngine.adaptiveDuration(
            0.1,
            0,
            0.9,
            0
        );
        check(
            small == 400 && large > small && large <= 1000,
            "Larger transitions receive a longer bounded bridge"
        );
        check(
            MotionEngine.adaptiveDuration(
                0.5,
                0,
                0.5,
                5
            ) > small,
            "Velocity mismatch also lengthens the bridge"
        );
        List<MotionEngine.Point> adaptive = MotionEngine.bridge(
            0.1,
            0,
            0.9,
            0,
            large
        );
        List<MotionEngine.Point> fixed = MotionEngine.bridge(
            0.1,
            0,
            0.9,
            0,
            400
        );
        double previous = 0.1;
        double previousSpeed = 0;
        double peak = 0;
        for (MotionEngine.Point point : adaptive) {
            double speed = (point.position() - previous) / 0.02;
            check(
                Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - previousSpeed) <= 5 + 1e-8,
                "Adaptive bridge respects motion bounds"
            );
            peak = Math.max(
                peak,
                Math.abs(speed)
            );
            previous = point.position();
            previousSpeed = speed;
        }
        check(
            Math.abs(previous - 0.9) < 1e-8,
            "The adaptive bridge reaches its endpoint"
        );
        double fixedPeak = 0;
        previous = 0.1;
        for (MotionEngine.Point point : fixed) {
            fixedPeak = Math.max(
                fixedPeak,
                Math.abs(point.position() - previous) / 0.02
            );
            previous = point.position();
        }
        check(
            peak < fixedPeak,
            "The adaptive long-distance bridge lowers peak speed"
        );
    }

    private static void testPauseAndResumePhase() {
        List<MotionEngine.Point> original = new ArrayList<>();
        List<MotionEngine.Point> smoothed = new ArrayList<>();
        for (int i = 0; i <= 200; i++) {
            double wave = Math.sin(i * Math.PI / 100) * 0.1;
            original.add(new MotionEngine.Point(
                i * 20,
                0.5 + wave
            ));
            smoothed.add(new MotionEngine.Point(
                i * 20,
                0.5 + wave * 0.5
            ));
        }
        MotionEngine engine = new MotionEngine();
        engine.reset(0.5);
        engine.playLoop(
            original,
            smoothed
        );
        for (int t = 0; t <= 1200; t += 20) engine.output(
            t,
            10000 + t
        );
        MotionEngine.LoopSnapshot paused = engine.snapshotAt(800);
        MotionEngine.LoopSnapshot queued = engine.snapshotAt(1200);
        check(
            paused != null && queued != null && paused.phase() > 0 && queued.phase() - paused.phase() == 40000,
            "Pause captures the estimated played phase rather than the queued tail"
        );
        engine.reset(0.5);
        check(
            !engine.active(),
            "Stopping does not restart the paused loop"
        );
        engine.resumeLoop(paused);
        check(
            engine.snapshotAt(0).phase() == paused.phase(),
            "Pausing again before the first output preserves the resumed phase"
        );
        double previous = 0.5;
        double priorSpeed = 0;
        for (int t = 0; t <= 1000; t += 20) {
            double next = engine.output(
                t,
                20000 + t
            ).position();
            double speed = (next - previous) / 0.02;
            check(
                Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - priorSpeed) <= 5 + 1e-8,
                "Resuming from a paused phase keeps motion bounded"
            );
            if (t == 0) check(
                engine.snapshotAt(0).phase() == paused.phase(),
                "Resuming starts its transition at the paused phase"
            );
            previous = next;
            priorSpeed = speed;
        }
        engine.input(
            0.6,
            30000
        );
        check(
            engine.snapshotAt(1000) == null,
            "An unfinished touch is not resumable as a loop"
        );
        List<MotionEngine.Point> recording = engine.release(30020);
        MotionEngine.LoopSnapshot preparing = engine.snapshotAt(1000);
        check(
            preparing != null && preparing.source() == recording && preparing.smoothed() == null,
            "A paused unprepared recording retains its original for later preparation"
        );
        engine.reset(0.5);
        engine.resumeLoop(preparing);
        check(
            engine.replaceLoopIfCurrent(
                recording,
                recording
            ),
            "Preparation can complete after resuming an unsmoothed recording"
        );
    }

    private static void testLoopSlots() throws Exception {
        List<MotionEngine.Point> low = List.of(
            new MotionEngine.Point(
                0,
                0.1
            ),
            new MotionEngine.Point(
                20,
                0.1
            ),
            new MotionEngine.Point(
                40,
                0.1
            )
        );
        LoopLibrary library = new LoopLibrary();
        for (int i = 0; i < LoopLibrary.CAPACITY; i++) check(
            library.save(low) == i,
            "Recording fills the lowest empty slot"
        );
        check(
            library.save(low) == -1,
            "A full library does not overwrite recordings"
        );
        library.clear(3);
        check(
            library.save(low) == 3,
            "A cleared slot is reused"
        );
        Random random = new Random(7);
        for (int i = 0; i < 100; i++) check(
            library.randomNext(
                3,
                random
            ) != 3,
            "Random playback avoids the previous slot when alternatives exist"
        );
        Path directory = Files.createTempDirectory("handy-loops-test");
        Path file = directory.resolve("loops.dat");
        Path temporary = directory.resolve("loops.dat.new");
        try {
            LoopStore store = new LoopStore(file);
            store.save(library.encode());
            LoopLibrary restored = store.load();
            check(
                restored.get(3).equals(low) && restored.save(low) == -1,
                "All slots persist across a reload"
            );
            Files.createDirectory(temporary);
            expectIOException(() -> store.save(new byte[] {1}));
            check(
                store.load().get(3).equals(low),
                "A failed write preserves the previous library"
            );
            Files.delete(temporary);
            Files.write(
                file,
                new byte[] {1, 2, 3}
            );
            expectIOException(store::load);
            check(
                Files.size(file) == 3,
                "Corrupt data is rejected without overwriting it"
            );
        } finally {
            Files.deleteIfExists(temporary);
            Files.deleteIfExists(file);
            Files.delete(directory);
        }
        for (int i = 0; i < LoopLibrary.CAPACITY; i++) if (i != 3) library.clear(i);
        check(
            library.randomNext(
                3,
                random
            ) == 3,
            "One saved loop repeats"
        );
        library.clear(3);
        check(
            library.randomNext(
                -1,
                random
            ) == -1,
            "No random loop is selected from an empty library"
        );
        expectFailure(() -> library.save(List.of(
            new MotionEngine.Point(
                0,
                Double.NaN
            ),
            new MotionEngine.Point(
                20,
                0.5
            )
        )));
    }

    private static void testLoopTransitions() {
        List<MotionEngine.Point> low = List.of(
            new MotionEngine.Point(
                0,
                0.1
            ),
            new MotionEngine.Point(
                20,
                0.1
            ),
            new MotionEngine.Point(
                40,
                0.1
            )
        );
        List<MotionEngine.Point> high = List.of(
            new MotionEngine.Point(
                0,
                0.9
            ),
            new MotionEngine.Point(
                20,
                0.9
            ),
            new MotionEngine.Point(
                40,
                0.9
            )
        );
        MotionEngine engine = new MotionEngine();
        engine.reset(0.5);
        engine.playLoop(low);
        AtomicInteger cycles = new AtomicInteger();
        engine.setRandomNext(() -> {
            List<MotionEngine.Point> next = cycles.getAndIncrement() % 2 == 0 ? high : low;
            return new MotionEngine.LoopChoice(
                next,
                next
            );
        });
        double previous = 0.5;
        double priorSpeed = 0;
        for (int t = 0; t < 5000; t += 20) {
            if (t == 1000) engine.playLoop(high);
            double next = engine.output(
                t,
                10000 + t
            ).position();
            double speed = (next - previous) / 0.02;
            check(
                Math.abs(speed) <= 10 + 1e-8 && Math.abs(speed - priorSpeed) <= 5 + 1e-8,
                "Manual and random transitions respect speed and acceleration bounds"
            );
            previous = next;
            priorSpeed = speed;
        }
        check(
            cycles.get() > 2,
            "Random playback advances repeatedly at loop boundaries"
        );
        engine.reset(previous);
        check(
            !engine.active(),
            "Stop does not restart a saved loop"
        );
    }

    private interface IOAction { void run() throws IOException; }

    private static void expectIOException(IOAction action) {
        try {
            action.run();
        } catch (IOException expected) {
            return;
        }
        throw new AssertionError("Expected an I/O failure");
    }

    private static void expectFailure(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException expected) {
            return;
        }
        throw new AssertionError("Expected an explicit failure");
    }
}
