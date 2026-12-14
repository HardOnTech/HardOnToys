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

    private static void testPausedGraph() {
        StrokeHistory graph = new StrokeHistory();
        graph.update(
            0.72,
            true,
            true
        );
        graph.update(
            0,
            false,
            false
        );
        graph.samplePaused();
        graph.samplePaused();
        List<StrokeHistory.Sample> samples = graph.samples();
        check(
            graph.paused() && graph.position() == 0.72
                && samples.get(samples.size() - 1).position() == 0.72
                && samples.get(samples.size() - 1).paused(),
            "Paused graph samples form a flat dotted continuation at the last scheduled position"
        );
        graph.update(
            0,
            true,
            false
        );
        check(
            graph.position() == 0.72 && samples.get(samples.size() - 1).paused(),
            "A resume state update does not add an unscheduled zero-position sample"
        );
        graph.update(
            0.6,
            true,
            true
        );
        check(
            !graph.paused() && graph.position() == 0.6 && !samples.get(samples.size() - 1).paused(),
            "Resumed motion updates the graph normally"
        );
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
