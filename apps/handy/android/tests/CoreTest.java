package app.handy.phone.direct;

import java.util.List;

public final class CoreTest {
    private static void check(
        boolean condition,
        String message
    ) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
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
        engine.release(1400);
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
        engine.release(10600);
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
        System.out.println("Core tests passed: RPC, motion, touch timeout and Bluetooth queue timing.");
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
