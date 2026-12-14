package app.handy.phone.direct;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class MotionEngine {
    public record Point(
        int t,
        double position
    ) {}
    private final List<Point> recording = new ArrayList<>();
    private List<Point> loop;
    private List<Point> playbackSource;
    private List<Point> transition;
    private int transitionStart;
    private Supplier<List<Point>> randomNext;
    private long recordStart;
    private long lastInput;
    private int loopStart;
    private long loopPhase;
    private int loopSpeedPercent = 100;
    private double position = 0.5;
    private double velocity;
    private double frameVelocity;
    private boolean touching;
    private boolean transitioning = true;
    private int lastOutput = -20;

    private static double clamp(
        double value,
        double min,
        double max
    ) {
        return Math.min(
            Math.max(
                value,
                min
            ),
            max
        );
    }

    public synchronized void reset(double initial) {
        if (!Double.isFinite(initial) || initial < 0 || initial > 1) throw new IllegalArgumentException("Invalid initial position");
        position = initial;
        velocity = 0;
        frameVelocity = 0;
        loop = null;
        playbackSource = null;
        transition = null;
        randomNext = null;
        touching = false;
        recording.clear();
        lastOutput = -20;
        transitioning = true;
    }

    public synchronized void input(
        double value,
        long now
    ) {
        if (!Double.isFinite(value) || value < 0 || value > 1) throw new IllegalArgumentException("Invalid touch position");
        if (!touching) {
            recording.clear();
            recordStart = now;
            loop = null;
            playbackSource = null;
            transition = null;
            touching = true;
            transitioning = true;
        }
        // Android can deliver historical samples older than the latest held-finger keepalive.
        if (now <= lastInput && !recording.isEmpty()) return;
        if (now - recordStart > 60000) throw new IllegalStateException("Recording limit reached (60 seconds)");
        int t = (int) (now - recordStart);
        if (recording.isEmpty() || t > recording.get(recording.size() - 1).t) recording.add(new Point(
                t,
                value
            ));
        lastInput = now;
    }

    public synchronized List<Point> release(long now) {
        if (!touching) throw new IllegalStateException("No touch recording is active");
        if (now - lastInput > 1000) throw new IllegalStateException("Touch timed out");
        int duration = Math.max(
            20,
            (int) (now - recordStart + 19) / 20 * 20
        );
        List<Point> recorded = new ArrayList<>();
        for (int t = 0; t <= duration; t += 20) recorded.add(new Point(
                t,
                interpolate(
                    recording,
                    t
                )
            ));
        double endVelocity = (recorded.get(recorded.size() - 1).position - recorded.get(recorded.size() - 2).position) / 0.02;
        double startVelocity = (recorded.get(1).position - recorded.get(0).position) / 0.02;
        List<Point> bridge = bridge(
            recorded.get(recorded.size() - 1).position,
            endVelocity,
            recorded.get(0).position,
            startVelocity
        );
        for (Point point : bridge) recorded.add(new Point(
                duration + point.t,
                point.position
            ));
        touching = false;
        List<Point> saved = LoopLibrary.validate(recorded);
        playLoop(saved);
        return saved;
    }

    public synchronized void playLoop(List<Point> points) {
        if (touching) throw new IllegalStateException("Release the touch before selecting a loop");
        List<Point> checked = LoopLibrary.validate(points);
        double outgoing = (checked.get(1).position - checked.get(0).position) / 0.02 * loopSpeedPercent / 100.0;
        List<Point> join = bridge(
            position,
            frameVelocity,
            checked.get(0).position,
            outgoing,
            400
        );
        loop = checked;
        playbackSource = points;
        transition = join;
        transitionStart = lastOutput;
        loopStart = lastOutput + join.get(join.size() - 1).t;
        loopPhase = 0;
        recording.clear();
        transitioning = true;
    }

    public synchronized boolean replaceLoopIfCurrent(
        List<Point> expected,
        List<Point> replacement
    ) {
        if (touching || loop == null || playbackSource != expected) return false;
        playLoop(replacement);
        return true;
    }

    public synchronized void setRandomNext(Supplier<List<Point>> selector) {
        randomNext = selector;
    }

    public synchronized void setLoopSpeedPercent(int percent) {
        if (percent < 25 || percent > 200) throw new IllegalArgumentException("Loop speed must be 25% to 200%");
        loopSpeedPercent = percent;
    }

    public synchronized int loopSpeedPercent() { return loopSpeedPercent; }

    private static double interpolate(
        List<Point> points,
        double t
    ) {
        if (points.isEmpty()) throw new IllegalStateException("No touch samples");
        if (t <= points.get(0).t) return points.get(0).position;
        for (int i = points.size() - 1; i > 0; i--) {
            Point before = points.get(i - 1);
            Point after = points.get(i);
            if (t >= after.t) return after.position;
            if (t >= before.t) return before.position + (after.position - before.position) * (t - before.t) / (after.t - before.t);
        }
        return points.get(0).position;
    }

    // A Hermite seam preserves feasible endpoint velocities, with bounded fallbacks for fast input.
    static List<Point> bridge(
        double from,
        double incoming,
        double to,
        double outgoing
    ) {
        return bridge(
            from,
            incoming,
            to,
            outgoing,
            60
        );
    }

    static List<Point> bridge(
        double from,
        double incoming,
        double to,
        double outgoing,
        int minimumDuration
    ) {
        for (double scale : new double[] {1, 0.5, 0}) {
            for (int duration = minimumDuration; duration <= 1000; duration += 20) {
                List<Point> result = new ArrayList<>();
                double previous = from;
                double priorVelocity = clamp(
                    incoming,
                    -10,
                    10
                ) * scale;
                boolean valid = true;
                for (int t = 20; t <= duration; t += 20) {
                    double u = (double) t / duration;
                    double seconds = duration / 1000.0;
                    double value = (2 * u * u * u - 3 * u * u + 1) * from
                        + (u * u * u - 2 * u * u + u) * seconds * clamp(
                            incoming,
                            -10,
                            10
                        ) * scale
                        + (-2 * u * u * u + 3 * u * u) * to
                        + (u * u * u - u * u) * seconds * clamp(
                            outgoing,
                            -10,
                            10
                        ) * scale;
                    double nextVelocity = (value - previous) / 0.02;
                    if (value < 0 || value > 1 || Math.abs(nextVelocity) > 10 || Math.abs(nextVelocity - priorVelocity) > 5) {
                        valid = false;
                        break;
                    }
                    result.add(new Point(
                            t,
                            value
                        ));
                    previous = value;
                    priorVelocity = nextVelocity;
                }
                if (valid && Math.abs(clamp(
                        outgoing,
                        -10,
                        10
                    ) * scale - priorVelocity) <= 5) return result;
            }
        }
        throw new IllegalStateException("Could not join the recorded loop");
    }

    public synchronized Point output(
        int t,
        long sourceTime
    ) {
        if (t != lastOutput + 20) throw new IllegalArgumentException("Output grid must advance by 20 ms");
        if (touching && sourceTime - lastInput > 1000) throw new IllegalStateException("Touch input timed out");
        double target;
        if (loop != null && transition != null && t <= loopStart) {
            target = transition.get((t - transitionStart) / 20 - 1).position;
        } else if (loop != null) {
            transition = null;
            long period = (long) loop.get(loop.size() - 1).t * 100;
            loopPhase += 20L * loopSpeedPercent;
            if (randomNext != null && loopPhase >= period) {
                List<Point> next = randomNext.get();
                if (next != null) {
                    playLoop(next);
                    target = transition.get(0).position;
                } else {
                    loopPhase %= period;
                    target = interpolate(
                        loop,
                        loopPhase / 100.0
                    );
                }
            } else {
                loopPhase %= period;
                target = interpolate(
                    loop,
                    loopPhase / 100.0
                );
            }
        } else if (!recording.isEmpty()) {
            target = interpolate(
                recording,
                (int) (sourceTime - recordStart)
            );
        } else {
            target = position;
        }
        double nextVelocity = (target - position) / 0.02;
        double oldPosition = position;
        if (!transitioning && Math.abs(nextVelocity) <= 10 && Math.abs(nextVelocity - frameVelocity) <= 5) {
            position = target;
            velocity = nextVelocity;
        } else {
            double previous = position;
            for (int i = 0; i < 8; i++) {
                double acceleration = clamp(
                    6400 * (target - position) - 160 * velocity,
                    -250,
                    250
                );
                velocity = clamp(
                    velocity + acceleration * 0.0025,
                    -10,
                    10
                );
                position = clamp(
                    position + velocity * 0.0025,
                    0,
                    1
                );
                if ((position == 0 && velocity < 0) || (position == 1 && velocity > 0)) velocity = 0;
            }
            double actualVelocity = (position - previous) / 0.02;
            transitioning = Math.abs(position - target) > 0.003 || Math.abs(nextVelocity - actualVelocity) > 2;
        }
        double outputVelocity = clamp(
            (position - oldPosition) / 0.02,
            Math.max(
                -10,
                frameVelocity - 5
            ),
            Math.min(
                10,
                frameVelocity + 5
            )
        );
        double bounded = clamp(
            oldPosition + outputVelocity * 0.02,
            0,
            1
        );
        if (Math.abs(bounded - position) > 1e-9) {
            transitioning = true;
            velocity = outputVelocity;
        }
        position = bounded;
        frameVelocity = (position - oldPosition) / 0.02;
        lastOutput = t;
        return new Point(
            t,
            position
        );
    }

    public synchronized boolean active() { return touching || loop != null; }
    public synchronized boolean touching() { return touching; }
    public synchronized double position() { return position; }

    public synchronized void checkFresh(long now) {
        if (touching && now - lastInput > 1000) throw new IllegalStateException("Touch input timed out");
    }
}
