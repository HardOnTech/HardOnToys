package app.handy.phone.direct;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class LoopLibrary {
    public static final int CAPACITY = 10;
    private static final int MAGIC = 0x484c5031;
    private static final int MAX_POINTS = 3101;
    private final List<List<MotionEngine.Point>> slots = new ArrayList<>(
        Collections.nCopies(
            CAPACITY,
            null
        )
    );

    public synchronized int save(List<MotionEngine.Point> points) {
        List<MotionEngine.Point> checked = validate(points);
        for (int i = 0; i < CAPACITY; i++) {
            if (slots.get(i) == null) {
                slots.set(
                    i,
                    checked
                );
                return i;
            }
        }
        return -1;
    }

    public synchronized void clear(int slot) {
        checkIndex(slot);
        slots.set(
            slot,
            null
        );
    }

    public synchronized List<MotionEngine.Point> get(int slot) {
        checkIndex(slot);
        List<MotionEngine.Point> points = slots.get(slot);
        if (points == null) throw new IllegalStateException("Loop slot is empty");
        return points;
    }

    public synchronized boolean[] occupied() {
        boolean[] result = new boolean[CAPACITY];
        for (int i = 0; i < CAPACITY; i++) result[i] = slots.get(i) != null;
        return result;
    }

    public synchronized int randomNext(
        int previous,
        Random random
    ) {
        List<Integer> choices = new ArrayList<>();
        for (int i = 0; i < CAPACITY; i++) if (slots.get(i) != null && i != previous) choices.add(i);
        if (choices.isEmpty() && previous >= 0 && previous < CAPACITY && slots.get(previous) != null) return previous;
        if (choices.isEmpty()) return -1;
        return choices.get(random.nextInt(choices.size()));
    }

    public synchronized byte[] encode() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(MAGIC);
            out.writeInt(CAPACITY);
            for (List<MotionEngine.Point> slot : slots) {
                out.writeInt(slot == null ? 0 : slot.size());
                if (slot != null) for (MotionEngine.Point point : slot) {
                    out.writeInt(point.t());
                    out.writeDouble(point.position());
                }
            }
        }
        return bytes.toByteArray();
    }

    public static LoopLibrary decode(byte[] bytes) throws IOException {
        LoopLibrary result = new LoopLibrary();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != MAGIC || in.readInt() != CAPACITY) throw new IOException("Unknown loop library format");
            for (int slot = 0; slot < CAPACITY; slot++) {
                int count = in.readInt();
                if (count < 0 || count > MAX_POINTS) throw new IOException("Invalid loop length");
                if (count == 0) continue;
                List<MotionEngine.Point> points = new ArrayList<>(count);
                for (int i = 0; i < count; i++) points.add(new MotionEngine.Point(
                    in.readInt(),
                    in.readDouble()
                ));
                try {
                    result.slots.set(
                        slot,
                        validate(points)
                    );
                } catch (IllegalArgumentException error) {
                    throw new IOException(
                        "Invalid saved loop in slot " + (slot + 1),
                        error
                    );
                }
            }
            if (in.read() != -1) throw new IOException("Unexpected data after loop library");
        }
        return result;
    }

    public static List<MotionEngine.Point> validate(List<MotionEngine.Point> points) {
        if (points == null || points.size() < 2 || points.size() > MAX_POINTS) {
            throw new IllegalArgumentException("Invalid loop length");
        }
        for (int i = 0; i < points.size(); i++) {
            MotionEngine.Point point = points.get(i);
            if (point == null || point.t() != i * 20 || !Double.isFinite(point.position())
                || point.position() < 0 || point.position() > 1) {
                throw new IllegalArgumentException("Invalid loop point at index " + i);
            }
        }
        return Collections.unmodifiableList(new ArrayList<>(points));
    }

    private static void checkIndex(int slot) {
        if (slot < 0 || slot >= CAPACITY) throw new IllegalArgumentException("Invalid loop slot");
    }
}
