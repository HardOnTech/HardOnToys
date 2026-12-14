package app.handy.phone.direct;

import java.util.Random;

public final class LoopSpeedRamp {
    private static final int TARGET = 200;
    private final Random random;
    private int speed = 100;
    private int startSpeed;
    private long startTime;
    private long duration;
    private boolean enabled;
    private boolean dragging;

    public LoopSpeedRamp(Random random) {
        if (random == null) throw new IllegalArgumentException("Random source is required");
        this.random = random;
    }

    public boolean enabled() { return enabled; }

    public int advance(long now) {
        if (!enabled || dragging) return speed;
        long elapsed = now - startTime;
        if (elapsed < 0) throw new IllegalArgumentException("Time must be monotonic");
        if (elapsed >= duration) speed = TARGET;
        else speed = startSpeed + (int) ((TARGET - startSpeed) * elapsed / duration);
        return speed;
    }

    public int setEnabled(
        boolean value,
        long now
    ) {
        if (enabled == value) return advance(now);
        if (enabled) advance(now);
        enabled = value;
        if (enabled && !dragging) start(now);
        return speed;
    }

    public int beginDrag(long now) {
        advance(now);
        dragging = true;
        return speed;
    }

    public int setManual(
        int percent,
        long now
    ) {
        if (percent < 25 || percent > TARGET) throw new IllegalArgumentException("Loop speed must be 25% to 200%");
        if (percent == speed) return speed;
        speed = percent;
        if (enabled && !dragging) start(now);
        return speed;
    }

    public int endDrag(long now) {
        if (!dragging) return advance(now);
        dragging = false;
        if (enabled) start(now);
        return speed;
    }

    private void start(long now) {
        startTime = now;
        startSpeed = speed;
        duration = 300000L + random.nextInt(420001);
    }
}
