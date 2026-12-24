package app.handy.phone.direct;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Shared by the Bluetooth worker and the graph. Only acknowledged targets enter the trace. */
public final class StrokeHistory {
    static final int WINDOW_MS = 2400;
    static final int PAUSE_STEP_MS = 100;
    public record Sample(long timeMs, double position, boolean paused) {}

    private final ArrayDeque<Sample> samples = new ArrayDeque<>();
    public record Measurement(long timeMs, double position) {}
    private final ArrayDeque<Measurement> measured = new ArrayDeque<>();

    public synchronized List<Measurement> measurements() { return new ArrayList<>(measured); }
    public synchronized void clearMeasurements() { measured.clear(); }

    // Map the device playback clock into the same window as the queued targets.
    public synchronized boolean measure(int elapsed, double value) {
        if (paused || elapsed < 0 || elapsed > previousTarget || !Double.isFinite(value) || value < 0 || value > 1) return false;
        long time = timeMs - previousTarget + elapsed;
        if (time < timeMs - WINDOW_MS || (!measured.isEmpty() && time <= measured.getLast().timeMs())) return false;
        measured.addLast(new Measurement(time, value));
        return true;
    }

    private double position = 0.5;
    private boolean paused = true;
    private int previousTarget = -1;
    private long timeMs;

    public synchronized double position() { return position; }
    public synchronized boolean paused() { return paused; }
    public synchronized List<Sample> samples() { return new ArrayList<>(samples); }

    public synchronized void update(double initialPosition, boolean playing) {
        if (previousTarget < 0) position = initialPosition;
        if (!playing && !paused) add(PAUSE_STEP_MS, true);
        paused = !playing;
    }

    public synchronized void acknowledged(List<MotionEngine.Point> batch) {
        for (MotionEngine.Point point : batch) {
            // HSP timestamps restart at zero when the device is prepared again.
            int delta = point.t() > previousTarget && previousTarget >= 0 ? point.t() - previousTarget : 20;
            paused = false;
            previousTarget = point.t();
            position = Rpc.positionPercent(point) / 100.0;
            add(delta, false);
        }
    }

    public synchronized void samplePaused() {
        if (paused) add(PAUSE_STEP_MS, true);
    }

    private void add(int delta, boolean hold) {
        timeMs += delta;
        samples.addLast(new Sample(timeMs, position, hold));
        while (!measured.isEmpty() && measured.getFirst().timeMs() < timeMs - WINDOW_MS) measured.removeFirst();
        while (samples.getFirst().timeMs() < timeMs - WINDOW_MS) samples.removeFirst();
    }
}
