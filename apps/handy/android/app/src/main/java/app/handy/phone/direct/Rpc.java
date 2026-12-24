package app.handy.phone.direct;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The small wire subset used here follows Handy's public FW4 protobuf schema. */
public final class Rpc {
    private Rpc() {}

    public record Field(
        int number,
        int wire,
        long value,
        byte[] bytes
    ) {}

    public static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) out.write(
            part,
            0,
            part.length
        );
        return out.toByteArray();
    }

    private static byte[] varint(long value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        do {
            int next = (int) value & 127;
            value >>>= 7;
            out.write(next | (value == 0 ? 0 : 128));
        } while (value != 0);
        return out.toByteArray();
    }

    public static byte[] integer(
        int field,
        long value
    ) {
        return join(
            varint((long) field << 3),
            varint(value)
        );
    }

    public static byte[] message(
        int field,
        byte[] value
    ) {
        return join(
            varint(((long) field << 3) | 2),
            varint(value.length),
            value
        );
    }

    public static byte[] decimal(
        int field,
        float value
    ) {
        int bits = Float.floatToIntBits(value);
        return join(
            varint(((long) field << 3) | 5),
            new byte[] {(byte) bits, (byte) (bits >>> 8), (byte) (bits >>> 16), (byte) (bits >>> 24)}
        );
    }

    public static byte[] request(
        int id,
        int method,
        byte[] body
    ) {
        return join(
            integer(
                1,
                1
            ),
            message(
                2,
                join(
                    integer(
                        2,
                        id
                    ),
                    message(
                        method,
                        body
                    )
                )
            )
        );
    }

    private static long readVarint(
        byte[] data,
        int[] cursor
    ) {
        long value = 0;
        for (int shift = 0; shift < 64; shift += 7) {
            if (cursor[0] >= data.length) throw new IllegalArgumentException("Truncated protobuf varint");
            int next = data[cursor[0]++] & 255;
            if (shift == 63 && (next & 254) != 0) throw new IllegalArgumentException("Protobuf varint overflow");
            value |= (long) (next & 127) << shift;
            if ((next & 128) == 0) return value;
        }
        throw new IllegalArgumentException("Invalid protobuf varint");
    }

    public static List<Field> fields(byte[] data) {
        List<Field> fields = new ArrayList<>();
        int[] cursor = {0};
        while (cursor[0] < data.length) {
            long tag = readVarint(
                data,
                cursor
            );
            int number = (int) (tag >>> 3);
            int wire = (int) tag & 7;
            if (number < 1 || number > 536870911) throw new IllegalArgumentException("Invalid protobuf field");
            if (wire == 0) {
                fields.add(new Field(
                        number,
                        wire,
                        readVarint(
                            data,
                            cursor
                        ),
                        new byte[0]
                    ));
            } else if (wire == 2 || wire == 5 || wire == 1) {
                long length = wire == 2 ? readVarint(
                    data,
                    cursor
                ) : wire == 5 ? 4 : 8;
                if (length < 0 || length > data.length - cursor[0]) throw new IllegalArgumentException("Truncated protobuf field");
                byte[] bytes = Arrays.copyOfRange(
                    data,
                    cursor[0],
                    cursor[0] + (int) length
                );
                cursor[0] += (int) length;
                long value = 0;
                if (wire != 2) for (int i = 0; i < bytes.length; i++) value |= (long) (bytes[i] & 255) << (8 * i);
                fields.add(new Field(
                        number,
                        wire,
                        value,
                        bytes
                    ));
            } else {
                throw new IllegalArgumentException("Unsupported protobuf wire type " + wire);
            }
        }
        return fields;
    }

    public static long value(
        byte[] data,
        int field
    ) {
        return fields(data).stream().filter(f -> f.number == field).mapToLong(Field::value).findFirst().orElse(0);
    }

    public static byte[] body(
        byte[] data,
        int field
    ) {
        return fields(data).stream().filter(f -> f.number == field).map(Field::bytes).findFirst().orElse(new byte[0]);
    }

    public static void checkResponse(byte[] response) {
        byte[] error = body(
            response,
            2
        );
        if (error.length > 0) {
            throw new IllegalStateException("Handy error " + value(
                    error,
                    1
                ) + ": "
                + new String(
                    body(
                        error,
                        2
                    ),
                    StandardCharsets.UTF_8
                ));
        }
    }

    public static void validateResponse(
        byte[] response,
        int method
    ) {
        checkResponse(response);
        // Stop-current-mode returns a blank success response in the public RPC.
        if (method != 715 && method != 864
            && fields(response).stream().noneMatch(field -> field.number() == method)) {
            throw new IllegalStateException("Handy response is missing the requested state (" + method + ")");
        }
    }

    static String firmware(byte[] response) {
        return new String(body(body(response, 718), 3), StandardCharsets.UTF_8).trim();
    }

    static boolean supportsHspOptions(String version) {
        // Only the FW4 protocol family has been verified.
        return version.matches("(?i)v?4\\.(?:[4-9]|[1-9][0-9]+)(?:[.\\-+].*)?");
    }

    static String slideProfile(byte[] response) {
        validateResponse(response, 2019);
        byte[] state = body(response, 2019);
        // Balanced is the protobuf zero value and can be omitted from the reply.
        int id = (int) value(state, 1);
        String label = switch (id) {
            case 0 -> "Balanced";
            case 1 -> "Silent";
            case 2 -> "Sport";
            case 3 -> "Accuracy";
            case 4 -> "Custom";
            case 5 -> "Fluid";
            case 6 -> "Custom 1";
            case 7 -> "Custom 2";
            case 8 -> "Raw";
            case 9 -> "Pure";
            default -> "Unknown (" + id + ")";
        };
        return value(state, 2) == 0 ? label : label + " (modified)";
    }

    static boolean optionEnabled(byte[] response, int method) {
        int field = switch (method) {
            case 873 -> 14;
            case 874 -> 16;
            default -> throw new IllegalArgumentException("Unknown HSP option");
        };
        byte[] wrapper = body(response, method);
        if (fields(wrapper).stream().noneMatch(f -> f.number() == 1 && f.wire() == 2)) {
            throw new IllegalStateException("Missing HSP state");
        }
        return value(body(wrapper, 1), field) != 0;
    }

    static final double MOTOR_STOP_C = 60;

    static double motorTemperature(byte[] response) {
        for (Field f : fields(body(response, 842))) {
            if (f.number() == 3 && f.wire() == 5) return Float.intBitsToFloat((int) f.value());
        }
        return Double.NaN;
    }

    static void requireCoolMotor(double celsius) {
        if (!Double.isFinite(celsius)) throw new IllegalStateException("Motor temperature unavailable");
        if (celsius >= MOTOR_STOP_C) throw new IllegalStateException(
            String.format(java.util.Locale.ROOT, "Motor auto-stop at %.1f C", celsius));
    }

    static double sliderPosition(byte[] response) {
        byte[] state = body(response, 842);
        if (state.length == 0) throw new IllegalArgumentException("Empty slider state");
        // FW4 returns slider position as a fraction. Only HSP target commands use integer percent.
        double position = Float.intBitsToFloat((int) value(state, 1));
        if (!Double.isFinite(position) || position < 0 || position > 1) {
            throw new IllegalArgumentException("Invalid slider position");
        }
        return position;
    }

    public record Battery(int level, boolean charging) {}

    // BatteryGet and BatteryChanged both wrap BatteryState in field 1.
    static Battery battery(byte[] wrapper) {
        if (fields(wrapper).stream().noneMatch(f -> f.number() == 1 && f.wire() == 2)) return null;
        byte[] state = body(wrapper, 1);
        long level = value(state, 1);
        if (level < 0 || level > 100) return null;
        return new Battery((int) level, value(state, 18) != 0);
    }

    static int playbackTime(byte[] response) {
        try {
            byte[] state = body(body(response, 861), 1);
            for (Field field : fields(state)) {
                if (field.number() == 5 && field.wire() == 0) return (int) field.value();
            }
        } catch (IllegalArgumentException ignored) {
            // Optional diagnostics must never interrupt playback.
        }
        return -1;
    }

    static long positionPercent(MotionEngine.Point point) {
        return Math.round(point.position() * 100);
    }

    public static byte[] add(
        List<MotionEngine.Point> points,
        int tail
    ) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (MotionEngine.Point point : points) {
            byte[] encoded = message(
                1,
                join(
                    integer(
                        1,
                        point.t()
                    ),
                    integer(
                        2,
                        positionPercent(point)
                    )
                )
            );
            out.write(
                encoded,
                0,
                encoded.length
            );
        }
        byte[] encodedTail = integer(
            3,
            tail
        );
        out.write(
            encodedTail,
            0,
            encodedTail.length
        );
        return out.toByteArray();
    }
}
