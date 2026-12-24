package app.handy.phone.direct;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.List;
import java.util.function.Supplier;

public final class MotionEngine {
    public record Point(
        int t,
        double position
    ) {}
    public record LoopChoice(
        List<Point> original,
        List<Point> smoothed
    ) {}
    public record LoopSnapshot(
        List<Point> original,
        List<Point> smoothed,
        List<Point> source,
        long phase
    ) {}
    private record PhasePoint(
        int t,
        List<Point> original,
        long phase
    ) {}
    private final List<Point> recording = new ArrayList<>();
    private final ArrayDeque<PhasePoint> phaseHistory = new ArrayDeque<>();
    private List<Point> loop;
    private List<Point> originalLoop;
    private List<Point> playbackSource;
    private boolean preparing;
    private List<Point> transition;
    private int transitionStart;
    private Supplier<LoopChoice> randomNext;
    private long recordStart;
    private long lastInput;
    private int loopStart;
    private long loopPhase;
    private long loopStartPhase;
    private int loopSpeedPercent = 100;
    private List<Point> curve;
    private List<Point> reducedCurve;
    private int minimumSpeed;
    private int strokePercent = 100;
    private int reduction;
    private int smoothingPercent = 100;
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
        originalLoop = null;
        playbackSource = null;
        preparing = false;
        transition = null;
        randomNext = null;
        touching = false;
        recording.clear();
        phaseHistory.clear();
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
            originalLoop = null;
            playbackSource = null;
            preparing = false;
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
        recording.clear();
        playbackSource = saved;
        preparing = true;
        return saved;
    }

    public synchronized void playLoop(List<Point> points) {
        playLoop(
            points,
            points
        );
    }

    public synchronized void playLoop(
        List<Point> original,
        List<Point> smoothed
    ) {
        startLoop(
            original,
            smoothed,
            original,
            0
        );
    }

    public synchronized void resumeLoop(LoopSnapshot snapshot) {
        if (snapshot == null) throw new IllegalArgumentException("No paused loop");
        startLoop(
            snapshot.original(),
            snapshot.smoothed() == null ? snapshot.original() : snapshot.smoothed(),
            snapshot.source(),
            snapshot.phase()
        );
    }

    public synchronized LoopSnapshot snapshotAt(int elapsed) {
        if (touching) return null;
        if (preparing) return new LoopSnapshot(
            playbackSource,
            null,
            playbackSource,
            0
        );
        if (loop == null) return null;
        long phase = loopStartPhase;
        for (PhasePoint point : phaseHistory) {
            if (point.t() > elapsed) break;
            if (point.original() == originalLoop) phase = point.phase();
        }
        return new LoopSnapshot(
            originalLoop,
            loop,
            playbackSource,
            phase
        );
    }

    private void startLoop(
        List<Point> original,
        List<Point> smoothed,
        List<Point> source,
        long phase
    ) {
        if (touching) throw new IllegalStateException("Release the touch before selecting a loop");
        List<Point> checkedOriginal = LoopLibrary.validate(original);
        List<Point> checked = LoopLibrary.validate(smoothed);
        if (checked.size() != checkedOriginal.size()) throw new IllegalArgumentException("Loop variants have different durations");
        long period = (long) checked.get(checked.size() - 1).t * 100;
        if (phase < 0 || phase >= period) throw new IllegalArgumentException("Invalid paused loop phase");
        List<Point> reduced = buildCurve(checkedOriginal, checked);
        List<Point> playback = timedCurve(reduced);
        double start = interpolate(playback, phase / 100.0);
        long nextPhase = (phase + 20L * loopSpeedPercent) % period;
        double next = interpolate(playback, nextPhase / 100.0);
        double outgoing = (next - start) / 0.02;
        int duration = adaptiveDuration(
            position,
            frameVelocity,
            start,
            outgoing
        );
        List<Point> join = bridge(
            position,
            frameVelocity,
            start,
            outgoing,
            duration
        );
        loop = checked;
        originalLoop = checkedOriginal;
        reducedCurve = reduced;
        curve = playback;
        playbackSource = source;
        preparing = false;
        transition = join;
        transitionStart = lastOutput;
        loopStart = lastOutput + join.get(join.size() - 1).t;
        loopPhase = phase;
        loopStartPhase = phase;
        recording.clear();
        transitioning = true;
    }

    public synchronized boolean replaceLoopIfCurrent(
        List<Point> expected,
        List<Point> replacement
    ) {
        if (touching || playbackSource != expected || (!preparing && loop == null)) return false;
        if (preparing) {
            playLoop(
                expected,
                replacement
            );
        } else {
            List<Point> checked = LoopLibrary.validate(replacement);
            if (checked.size() != originalLoop.size()) throw new IllegalArgumentException("Loop variants have different durations");
            loop = checked;
            rebuildCurve();
        }
        playbackSource = replacement;
        return true;
    }

    public synchronized boolean startUnsmoothedIfPreparing(List<Point> expected) {
        if (!preparing || playbackSource != expected) return false;
        playLoop(expected);
        return true;
    }

    public synchronized boolean preparing(List<Point> expected) {
        return preparing && playbackSource == expected;
    }

    public synchronized void setSmoothingPercent(int percent) {
        if (percent < 0 || percent > 100) throw new IllegalArgumentException("Smoothing must be 0% to 100%");
        smoothingPercent = percent;
        if (loop != null) rebuildCurve();
    }

    public synchronized int reduction() { return reduction; }

    public synchronized void setReduction(int hundredths) {
        if (hundredths < 0 || hundredths > 200) throw new IllegalArgumentException("Reduction must be 0% to 2%");
        reduction = hundredths;
        if (loop != null) rebuildCurve();
    }

    private List<Point> timedCurve(List<Point> reduced) {
        return LoopTiming.retime(reduced, minimumSpeed, loopSpeedPercent, strokePercent);
    }

    private void rebuildCurve() {
        reducedCurve = buildCurve(originalLoop, loop);
        curve = timedCurve(reducedCurve);
    }

    public synchronized int minimumSpeed() { return minimumSpeed; }

    public synchronized void setMinimumSpeed(int percentPerSecond, int range) {
        if (percentPerSecond < 0 || percentPerSecond > 20 || range < 50 || range > 100) {
            throw new IllegalArgumentException("Invalid minimum speed or stroke range");
        }
        minimumSpeed = percentPerSecond;
        strokePercent = range;
        if (loop != null) curve = timedCurve(reducedCurve);
    }

    private List<Point> buildCurve(List<Point> original, List<Point> smoothed) {
        if (smoothingPercent == 0) return simplify(original, reduction);
        if (smoothingPercent == 100) return simplify(smoothed, reduction);
        List<Point> blended = new ArrayList<>(original.size());
        for (int i = 0; i < original.size(); i++) {
            Point p = original.get(i);
            blended.add(new Point(p.t, p.position + (smoothed.get(i).position - p.position) * smoothingPercent / 100.0));
        }
        return simplify(blended, reduction);
    }

    // Split at the largest vertical error, measured at the original sample time.
    static List<Point> simplify(List<Point> points, int hundredths) {
        if (hundredths == 0 || points.size() < 3) return points;
        int last = points.size() - 1;
        boolean[] keep = new boolean[points.size()];
        keep[0] = keep[last] = true;
        ArrayDeque<int[]> pending = new ArrayDeque<>();
        pending.push(new int[]{0, last});
        while (!pending.isEmpty()) {
            int[] span = pending.pop();
            int start = span[0], end = span[1];
            Point a = points.get(start), b = points.get(end);
            double worst = hundredths / 10000.0;
            int split = -1;
            for (int i = start + 1; i < end; i++) {
                Point p = points.get(i);
                double fraction = (double) (p.t - a.t) / (b.t - a.t);
                double error = Math.abs(p.position - (a.position + fraction * (b.position - a.position)));
                if (error > worst) {
                    worst = error;
                    split = i;
                }
            }
            if (split >= 0) {
                keep[split] = true;
                if (split > start + 1) pending.push(new int[]{start, split});
                if (end > split + 1) pending.push(new int[]{split, end});
            }
        }
        List<Point> result = new ArrayList<>();
        for (int i = 0; i <= last; i++) if (keep[i]) result.add(points.get(i));
        return result;
    }

    static int adaptiveDuration(
        double from,
        double incoming,
        double to,
        double outgoing
    ) {
        double mismatch = Math.abs(to - from) * 400 + Math.max(
            0,
            Math.abs(incoming - outgoing) - 0.25
        ) * 40;
        return Math.min(
            1000,
            400 + (int) Math.ceil(mismatch / 20) * 20
        );
    }

    public synchronized void setRandomNext(Supplier<LoopChoice> selector) {
        randomNext = selector;
    }

    public synchronized void setLoopSpeedPercent(int percent) {
        if (percent < 25 || percent > 200) throw new IllegalArgumentException("Loop speed must be 25% to 200%");
        if (loopSpeedPercent == percent) return;
        loopSpeedPercent = percent;
        if (loop != null && minimumSpeed > 0) curve = timedCurve(reducedCurve);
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
                LoopChoice next = randomNext.get();
                if (next != null) {
                    playLoop(
                        next.original(),
                        next.smoothed()
                    );
                    target = transition.get(0).position;
                } else {
                    loopPhase %= period;
                    target = loopTarget();
                }
            } else {
                loopPhase %= period;
                target = loopTarget();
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
        if (loop != null) {
            phaseHistory.addLast(new PhasePoint(
                t,
                originalLoop,
                loopPhase
            ));
        }
        while (!phaseHistory.isEmpty() && phaseHistory.peekFirst().t() < t - BlePointReducer.MAX_GAP_MS - 2000) phaseHistory.removeFirst();
        return new Point(
            t,
            position
        );
    }

    private double loopTarget() {
        return interpolate(curve, loopPhase / 100.0);
    }

    // Avoid precomputing a transition, touch input, or the next random recording.
    public synchronized boolean canExtendRamp() {
        if (loop == null || transition != null || transitioning) return false;
        long period = (long) loop.get(loop.size() - 1).t * 100;
        return loopPhase + 20L * loopSpeedPercent < period;
    }

    public synchronized boolean active() { return touching || preparing || loop != null; }
    public synchronized boolean preparingPlayback() { return preparing; }
    public synchronized boolean touching() { return touching; }
    public synchronized double position() { return position; }

    public synchronized void checkFresh(long now) {
        if (touching && now - lastInput > 1000) throw new IllegalStateException("Touch input timed out");
    }
}
