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

    public int lookAhead() {
        long slowest = 0;
        for (long duration : durations) slowest = Math.max(
            slowest,
            duration
        );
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
