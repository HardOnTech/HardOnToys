package app.handy.phone.direct;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class StrokeHistory {
    public record Sample(
        double position,
        boolean paused
    ) {}
    private final List<Sample> samples = new ArrayList<>();
    private final List<Sample> view = Collections.unmodifiableList(samples);
    private double position = 0.5;
    private boolean paused = true;
    private boolean hasPlayed;

    public double position() { return position; }
    public boolean paused() { return paused; }
    public List<Sample> samples() { return view; }

    public void update(
        double value,
        boolean playing,
        boolean scheduled
    ) {
        if (!Double.isFinite(value) || value < 0 || value > 1) throw new IllegalArgumentException("Invalid graph position");
        if (playing) {
            paused = false;
            if (scheduled) {
                hasPlayed = true;
                position = value;
                add(false);
            }
        } else {
            if (!hasPlayed) position = value;
            if (!paused) {
                paused = true;
                add(true);
            }
        }
    }

    public void samplePaused() {
        if (paused) add(true);
    }

    private void add(boolean isPaused) {
        samples.add(new Sample(
            position,
            isPaused
        ));
        if (samples.size() > 120) samples.remove(0);
    }
}
