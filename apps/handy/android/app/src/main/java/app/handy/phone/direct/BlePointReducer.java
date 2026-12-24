package app.handy.phone.direct;

import java.util.ArrayList;
import java.util.List;

/** Coalesce straight runs before RPC rounds positions to whole percentages. */
final class BlePointReducer {
    static final int SHORT_GAP_MS = 160;
    static final int MAX_GAP_MS = 2000;
    private static final double MAX_RAMP_SPEED = 0.5; // full strokes per second
    private static final double HOLD_EPSILON = 1e-10;
    private static final double MAX_ERROR = 0.0005;
    private final List<MotionEngine.Point> pending = new ArrayList<>();
    private MotionEngine.Point anchor;

    // Fine 20 ms steps through 200 ms, then 100 ms steps up to two seconds.
    static int gapAt(int progress) {
        return progress < 10 ? (progress + 1) * 20 : 200 + (progress - 9) * 100;
    }

    static int progressFor(int gap) {
        return gap <= 200 ? gap / 20 - 1 : 9 + (gap - 200) / 100;
    }

    void reset() {
        anchor = null;
        pending.clear();
    }

    int emittedTime() { return anchor == null ? -20 : anchor.t(); }

    void add(MotionEngine.Point next, int gap, List<MotionEngine.Point> output) {
        if (anchor == null) {
            output.add(next);
            anchor = next;
            return;
        }
        if (!pending.isEmpty() && (next.t() - anchor.t() > gap || !straightTo(next))) flush(output);
        pending.add(next);
        int elapsed = next.t() - anchor.t();
        // A rounded position change alone is not a bend in the recorded ramp.
        if (elapsed >= gap || (elapsed >= SHORT_GAP_MS && !extendingRamp(gap))) flush(output);
    }

    boolean extendingRamp(int gap) {
        if (gap <= SHORT_GAP_MS || pending.isEmpty()) return false;
        MotionEngine.Point last = pending.get(pending.size() - 1);
        double distance = Math.abs(last.position() - anchor.position());
        int duration = last.t() - anchor.t();
        return duration < gap && distance > HOLD_EPSILON && distance <= MAX_RAMP_SPEED * duration / 1000.0;
    }

    private static int direction(double difference) {
        return Math.abs(difference) <= HOLD_EPSILON ? 0 : difference > 0 ? 1 : -1;
    }

    private boolean straightTo(MotionEngine.Point next) {
        MotionEngine.Point last = pending.get(pending.size() - 1);
        // Keep both ends of a hold, even when a reversal is smaller than the tolerance.
        if (direction(last.position() - anchor.position()) != direction(next.position() - last.position())) return false;
        for (MotionEngine.Point p : pending) {
            double fraction = (double) (p.t() - anchor.t()) / (next.t() - anchor.t());
            double expected = anchor.position() + fraction * (next.position() - anchor.position());
            if (Math.abs(expected - p.position()) > MAX_ERROR) return false;
        }
        return true;
    }

    void flush(List<MotionEngine.Point> output) {
        if (pending.isEmpty()) return;
        anchor = pending.get(pending.size() - 1);
        pending.clear();
        output.add(anchor);
    }
}
