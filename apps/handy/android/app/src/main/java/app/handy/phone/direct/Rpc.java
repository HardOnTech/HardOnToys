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
                        Math.round(point.position() * 100)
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
