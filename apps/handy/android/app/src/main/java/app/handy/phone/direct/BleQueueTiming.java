package app.handy.phone.direct;

import java.util.ArrayDeque;
import java.util.Deque;

/** Queue budget for serialized Bluetooth writes and their acknowledgements. */
public final class BleQueueTiming {
    private static final int GRID_MS = 20;
    private static final int MIN_QUEUE_MS = 240;
    private static final int MAX_QUEUE_MS = 600;
    private static final int JITTER_MARGIN_MS = 100;
    private final Deque<Long> durations = new ArrayDeque<>();
    // Allow one following target to arrive before a 500 ms ramp starts.
    // Cap the extra reserve so a two-second interval cannot double the lag.
    private static int recordedReserve(int gap) {
        return Math.max(300, Math.min(gap, 500) + JITTER_MARGIN_MS + GRID_MS);
    }

    private long lastSource = Long.MIN_VALUE;

    public void reset() {
        durations.clear();
        lastSource = Long.MIN_VALUE;
    }

    public void acknowledge(long durationMs) {
        if (durationMs < 0) throw new IllegalArgumentException("Invalid Bluetooth request duration");
        durations.addLast(durationMs);
        if (durations.size() > 10) durations.removeFirst();
    }

    private long slowestWrite() {
        long slowest = 0;
        for (long duration : durations) slowest = Math.max(
            slowest,
            duration
        );
        return slowest;
    }

    boolean needsRefill(int elapsed, int sentThrough) {
        return sentThrough - elapsed < slowestWrite() + JITTER_MARGIN_MS + GRID_MS;
    }

    boolean needsRefill(int elapsed, int sentThrough, int recordedGap) {
        return (recordedGap > 0 && sentThrough - elapsed < recordedReserve(recordedGap)) || needsRefill(elapsed, sentThrough);
    }

    boolean canSample(int elapsed, int sentThrough) {
        long slowest = slowestWrite();
        return slowest <= 80 && sentThrough - elapsed >= 220 + slowest;
    }

    public int lookAhead() {
        long slowest = slowestWrite();
        long budget = Math.min(
            MAX_QUEUE_MS,
            Math.max(
                MIN_QUEUE_MS,
                slowest + JITTER_MARGIN_MS
            )
        );
        return (int) ((budget + GRID_MS - 1) / GRID_MS * GRID_MS);
    }

    public int end(
        int elapsed,
        int tail
    ) {
        if (elapsed < 0) throw new IllegalArgumentException("Invalid elapsed playback time");
        if (elapsed > tail) throw new IllegalStateException("Bluetooth stream underrun; stopped");
        return (elapsed + lookAhead()) / GRID_MS * GRID_MS;
    }

    int recordedEnd(int elapsed, int sentThrough, int gap) {
        return Math.max(end(elapsed, sentThrough), (elapsed / GRID_MS) * GRID_MS + recordedReserve(gap) + 140);
    }

    public long sourceTime(
        long playBase,
        int pointTime,
        int lookAhead
    ) {
        long next = playBase + pointTime - lookAhead;
        lastSource = Math.max(
            lastSource,
            next
        );
        return lastSource;
    }
}
