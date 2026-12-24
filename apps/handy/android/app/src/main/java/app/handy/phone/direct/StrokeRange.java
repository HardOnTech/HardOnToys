package app.handy.phone.direct;

public final class StrokeRange {
    private int percent = 100;
    private boolean top = true;
    private double position = 0.5;
    private double velocity;
    private double frameVelocity;
    private boolean transitioning;

    public synchronized int percent() { return percent; }
    public synchronized boolean top() { return top; }

    public synchronized void setTop(boolean value) {
        top = value;
    }

    public synchronized void setPercent(int value) {
        if (value < 50 || value > 100) throw new IllegalArgumentException("Stroke range must be 50% to 100%");
        percent = value;
    }

    public static double trackInput(double y, int percent, boolean top) {
        if (!Double.isFinite(y)) throw new IllegalArgumentException("Invalid touch position");
        if (percent < 50 || percent > 100) throw new IllegalArgumentException("Stroke range must be 50% to 100%");
        double span = percent / 100.0;
        double start = top ? 0 : 1 - span;
        return Math.max(0, Math.min(1, 1 - (y - start) / span));
    }

    public synchronized void reset(double initial) {
        if (!Double.isFinite(initial) || initial < 0 || initial > 1) throw new IllegalArgumentException("Invalid initial position");
        position = initial;
        velocity = 0;
        frameVelocity = 0;
        transitioning = false;
    }

    public synchronized double logicalPosition(double physical) {
        if (!Double.isFinite(physical) || physical < 0 || physical > 1) throw new IllegalArgumentException("Invalid position");
        double span = percent / 100.0;
        double minimum = top ? 1 - span : 0;
        return Math.max(0, Math.min(1, (physical - minimum) / span));
    }

    public synchronized double output(double logical) {
        if (!Double.isFinite(logical) || logical < 0 || logical > 1) throw new IllegalArgumentException("Invalid position");
        double span = percent / 100.0;
        double target = (top ? 1 - span : 0) + span * logical;
        double nextVelocity = (target - position) / 0.02;
        double old = position;
        if (!transitioning && Math.abs(nextVelocity) <= 10 && Math.abs(nextVelocity - frameVelocity) <= 5) {
            position = target;
            velocity = nextVelocity;
        } else {
            for (int i = 0; i < 8; i++) {
                double acceleration = Math.max(-250, Math.min(250, 6400 * (target - position) - 160 * velocity));
                velocity = Math.max(-10, Math.min(10, velocity + acceleration * 0.0025));
                position = Math.max(0, Math.min(1, position + velocity * 0.0025));
                if ((position == 0 && velocity < 0) || (position == 1 && velocity > 0)) velocity = 0;
            }
            double actualVelocity = (position - old) / 0.02;
            transitioning = Math.abs(position - target) > 0.003 || Math.abs(nextVelocity - actualVelocity) > 2;
        }
        double boundedVelocity = Math.max(
            Math.max(-10, frameVelocity - 5),
            Math.min(Math.min(10, frameVelocity + 5), (position - old) / 0.02)
        );
        double bounded = Math.max(0, Math.min(1, old + boundedVelocity * 0.02));
        if (Math.abs(bounded - position) > 1e-9) {
            transitioning = true;
            velocity = boundedVelocity;
        }
        position = bounded;
        frameVelocity = (position - old) / 0.02;
        return position;
    }
}
