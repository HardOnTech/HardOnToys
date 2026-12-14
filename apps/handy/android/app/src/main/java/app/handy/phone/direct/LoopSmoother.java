package app.handy.phone.direct;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

public final class LoopSmoother {
    private static final int WINDOW = 11;
    private static final int ITERATIONS = 400;

    private LoopSmoother() {}

    public static List<MotionEngine.Point> smooth(List<MotionEngine.Point> points) {
        List<MotionEngine.Point> checked = LoopLibrary.validate(points);
        int n = checked.size() - 1;
        if (n == 1) return checked;
        double[] source = new double[n];
        double min = 1;
        double max = 0;
        for (int i = 0; i < n; i++) {
            source[i] = checked.get(i).position();
            min = Math.min(
                min,
                source[i]
            );
            max = Math.max(
                max,
                source[i]
            );
        }
        double[] estimate = source.clone();
        double[] extrapolated = source.clone();
        double[] curvature = new double[n];
        double[] next = new double[n];
        double momentum = 1;
        for (int iteration = 0; iteration < ITERATIONS; iteration++) {
            for (int i = 0; i < n; i++) {
                curvature[i] = extrapolated[(i + 1) % n] - 2 * extrapolated[i] + extrapolated[(i + n - 1) % n];
            }
            double nextMomentum = (1 + Math.sqrt(1 + 4 * momentum * momentum)) / 2;
            double factor = (momentum - 1) / nextMomentum;
            for (int i = 0; i < n; i++) {
                double gradient = curvature[(i + 1) % n] - 2 * curvature[i] + curvature[(i + n - 1) % n]
                    + 0.1 * (extrapolated[i] - source[i]);
                double low = Math.max(
                    min,
                    source[i] - 0.02
                );
                double high = Math.min(
                    max,
                    source[i] + 0.02
                );
                next[i] = Math.max(
                    low,
                    Math.min(
                        high,
                        extrapolated[i] - gradient / 16.1
                    )
                );
                extrapolated[i] = next[i] + factor * (next[i] - estimate[i]);
            }
            double[] swap = estimate;
            estimate = next;
            next = swap;
            momentum = nextMomentum;
        }
        flattenHolds(estimate);
        List<MotionEngine.Point> result = new ArrayList<>(checked.size());
        for (int i = 0; i <= n; i++) result.add(new MotionEngine.Point(
            i * 20,
            estimate[i % n]
        ));
        return LoopLibrary.validate(result);
    }

    private static void flattenHolds(double[] values) {
        int n = values.length;
        List<Hold> clusters = new ArrayList<>();
        for (int start = 0; start + WINDOW <= n; start++) {
            double low = 1;
            double high = 0;
            double weighted = 0;
            for (int i = 0; i < WINDOW; i++) {
                double value = values[start + i];
                low = Math.min(
                    low,
                    value
                );
                high = Math.max(
                    high,
                    value
                );
                weighted += (i - 5) * value;
            }
            double slope = weighted / 2.2;
            if (high - low > 0.035 || Math.abs(slope) > 0.1) continue;
            double level = median(
                values,
                start,
                start + WINDOW
            );
            Hold last = clusters.isEmpty() ? null : clusters.get(clusters.size() - 1);
            if (last != null && start <= last.end && Math.abs(level - last.levels.median()) <= 0.02) {
                last.end = Math.max(
                    last.end,
                    start + WINDOW
                );
                last.levels.add(level);
            } else {
                clusters.add(new Hold(
                    start,
                    start + WINDOW,
                    level
                ));
            }
        }
        double[] baseline = values.clone();
        int previousEnd = 0;
        for (Hold cluster : clusters) {
            double level = median(
                baseline,
                cluster.start,
                cluster.end
            );
            int start = cluster.start;
            int end = cluster.end;
            while (start > 0 && Math.abs(baseline[start - 1] - level) <= 0.05) start--;
            while (end < n && Math.abs(baseline[end] - level) <= 0.05) end++;
            start = Math.max(
                start,
                previousEnd
            );
            if (end - start < WINDOW) continue;
            previousEnd = end;
            int fade = Math.min(
                5,
                (end - start) / 3
            );
            for (int i = start; i < end; i++) {
                double weight = Math.min(
                    1,
                    Math.min(
                        (double) (i - start) / fade,
                        (double) (end - 1 - i) / fade
                    )
                );
                weight = weight * weight * (3 - 2 * weight);
                values[i] = baseline[i] * (1 - weight) + level * weight;
            }
        }
    }

    private static double median(
        double[] values,
        int start,
        int end
    ) {
        double[] copy = Arrays.copyOfRange(
            values,
            start,
            end
        );
        Arrays.sort(copy);
        int middle = copy.length / 2;
        return copy.length % 2 == 0 ? (copy[middle - 1] + copy[middle]) / 2 : copy[middle];
    }

    private static final class Hold {
        final int start;
        int end;
        final RunningMedian levels = new RunningMedian();

        Hold(
            int start,
            int end,
            double level
        ) {
            this.start = start;
            this.end = end;
            levels.add(level);
        }
    }

    private static final class RunningMedian {
        final PriorityQueue<Double> lower = new PriorityQueue<>(Collections.reverseOrder());
        final PriorityQueue<Double> upper = new PriorityQueue<>();

        void add(double value) {
            if (lower.isEmpty() || value <= lower.peek()) lower.add(value);
            else upper.add(value);
            if (lower.size() > upper.size() + 1) upper.add(lower.remove());
            if (upper.size() > lower.size()) lower.add(upper.remove());
        }

        double median() {
            return lower.size() == upper.size() ? (lower.peek() + upper.peek()) / 2 : lower.peek();
        }
    }
}
