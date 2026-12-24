package app.handy.phone.direct;

import java.util.ArrayList;
import java.util.List;
import app.handy.phone.direct.MotionEngine.Point;

/** Redistribute time within a sweep. Holds, turns and the loop seam stay fixed. */
final class LoopTiming {
    private LoopTiming() {}

    static List<Point> retime(List<Point> points, int floor, int speed, int range) {
        if (floor == 0 || points.size() < 3) return points;
        // Logical distance * stroke range gives percentage points of physical travel.
        // Timestamps run at speed/100 of wall time.
        double msPerUnit = 10.0 * range * speed / floor;
        int frame = Math.max(1, (int) Math.ceil(speed * 0.2));
        List<Point> result = new ArrayList<>(points);
        double[] adjustment = new double[points.size()];
        for (int start = 0; start + 1 < points.size();) {
            int end = start + 1;
            int direction = direction(points, end);
            while (end + 1 < points.size() && direction(points, end + 1) == direction) end++;
            if (direction != 0 && end > start + 1) {
                double shorten = 0, lengthen = 0;
                for (int i = start + 1; i <= end; i++) {
                    Point a = points.get(i - 1), b = points.get(i);
                    int duration = b.t() - a.t();
                    double limit = Math.abs(b.position() - a.position()) * msPerUnit;
                    // Do not compress a small movement below one output frame.
                    double change = Math.max(Math.min(frame, duration), limit) - duration;
                    adjustment[i] = change;
                    if (change < 0) shorten -= change;
                    else lengthen += change;
                }
                double transfer = Math.min(shorten, lengthen);
                if (transfer > 0) {
                    double shift = 0;
                    for (int i = start + 1; i < end; i++) {
                        double change = adjustment[i];
                        shift += change * (transfer / (change < 0 ? shorten : lengthen));
                        Point p = points.get(i);
                        int t = p.t() + (int) Math.round(shift);
                        if (t != p.t()) result.set(i, new Point(t, p.position()));
                    }
                }
            }
            start = end;
        }
        return result;
    }

    private static int direction(List<Point> points, int i) {
        double delta = points.get(i).position() - points.get(i - 1).position();
        return Math.abs(delta) < 1e-10 ? 0 : delta > 0 ? 1 : -1;
    }
}
