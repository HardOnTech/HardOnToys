package app.handy.phone.direct

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.ArrayList
import java.util.Arrays

/** The small wire subset used here follows Handy2's public FW4 protobuf schema. */
object Rpc {
    data class Field(val number: Int, val wire: Int, val value: Long, val bytes: ByteArray)

    fun join(vararg parts: ByteArray): ByteArray {
        var `out`: ByteArrayOutputStream = ByteArrayOutputStream()
        for (part in parts) {
            `out`.write(part, 0, part.size)
        }
        return `out`.toByteArray()
    }

    private fun varint(input: Long): ByteArray {
        var value = input
        var `out`: ByteArrayOutputStream = ByteArrayOutputStream()
        do {
            val next: Int = ((value).toInt() and 127)
            value = value ushr 7
            `out`.write((next or ((if (value == 0L) 0 else 128))))
        } while (value != 0L)
        return `out`.toByteArray()
    }

    fun integer(field: Int, value: Long): ByteArray {
        return join(varint(((field).toLong() shl 3)), varint(value))
    }

    fun message(field: Int, value: ByteArray): ByteArray {
        return join(varint(((((field).toLong() shl 3)) or 2)), varint((value.size).toLong()), value)
    }

    fun decimal(field: Int, value: Float): ByteArray {
        val bits: Int = java.lang.Float.floatToIntBits(value)
        return join(
            varint(((((field).toLong() shl 3)) or 5)),
            byteArrayOf(
                (bits).toByte(),
                (((bits ushr 8))).toByte(),
                (((bits ushr 16))).toByte(),
                (((bits ushr 24))).toByte(),
            ),
        )
    }

    fun request(id: Int, method: Int, body: ByteArray): ByteArray {
        return join(
            integer(1, 1L),
            message(2, join(integer(2, (id).toLong()), message(method, body))),
        )
    }

    private fun readVarint(data: ByteArray, cursor: IntArray): Long {
        var value = 0L
        for (shift in 0 until 64 step 7) {
            if (cursor[0] >= data.size) {
                throw IllegalArgumentException("Truncated protobuf varint")
            }
            val next: Int = (data[cursor[0]++].toInt() and 255)
            if (shift == 63 && ((next and 254)) != 0) {
                throw IllegalArgumentException("Protobuf varint overflow")
            }
            value = value or ((((next and 127))).toLong() shl shift)
            if (((next and 128)) == 0) {
                return value
            }
        }
        throw IllegalArgumentException("Invalid protobuf varint")
    }

    fun fields(data: ByteArray): List<Field> {
        val fields: MutableList<Field> = ArrayList()
        val cursor: IntArray = intArrayOf(0)
        while (cursor[0] < data.size) {
            val tag: Long = readVarint(data, cursor)
            val number: Int = (((tag ushr 3))).toInt()
            val wire: Int = ((tag).toInt() and 7)
            if (number < 1 || number > 536870911) {
                throw IllegalArgumentException("Invalid protobuf field")
            }
            if (wire == 0) {
                fields.add(Field(number, wire, readVarint(data, cursor), ByteArray(0)))
            } else if (wire == 2 || wire == 5 || wire == 1) {
                val length: Long =
                    (if (wire == 2) readVarint(data, cursor)
                    else ((if (wire == 5) 4 else 8)).toLong())
                if (length < 0 || length > data.size - cursor[0]) {
                    throw IllegalArgumentException("Truncated protobuf field")
                }
                val bytes: ByteArray =
                    Arrays.copyOfRange(data, cursor[0], cursor[0] + (length).toInt())
                cursor[0] += (length).toInt()
                var value = 0L
                if (wire != 2) {
                    for (i in 0 until bytes.size) {
                        value = value or ((((bytes[i].toInt() and 255))).toLong() shl (8 * i))
                    }
                }
                fields.add(Field(number, wire, value, bytes))
            } else {
                throw IllegalArgumentException("Unsupported protobuf wire type " + wire)
            }
        }
        return fields
    }

    fun value(data: ByteArray, field: Int): Long {
        return fields(data)
            .stream()
            .filter({ f -> f.number == field })
            .mapToLong(Field::value)
            .findFirst()
            .orElse(0L)
    }

    fun body(data: ByteArray, field: Int): ByteArray {
        return fields(data)
            .stream()
            .filter({ f -> f.number == field })
            .map(Field::bytes)
            .findFirst()
            .orElse(ByteArray(0))
    }

    fun checkResponse(response: ByteArray) {
        val error: ByteArray = body(response, 2)
        if (error.size > 0) {
            throw IllegalStateException(
                "Handy2 error " +
                    value(error, 1) +
                    ": " +
                    String(body(error, 2), StandardCharsets.UTF_8)
            )
        }
    }

    fun validateResponse(response: ByteArray, method: Int) {
        checkResponse(response)
        // Stop-current-mode returns a blank success response in the public RPC.
        if (
            method != 715 &&
                method != 864 &&
                fields(response).stream().noneMatch({ field -> field.number == method })
        ) {
            throw IllegalStateException(
                "Handy2 response is missing the requested state (" + method + ")"
            )
        }
    }

    fun firmware(response: ByteArray): String {
        return String(body(body(response, 718), 3), StandardCharsets.UTF_8).trim()
    }

    fun supportsHspOptions(version: String): Boolean {
        // Only the FW4 protocol family has been verified.
        return version.matches(Regex("(?i)v?4\\.(?:[4-9]|[1-9][0-9]+)(?:[.\\-+].*)?"))
    }

    fun slideProfile(response: ByteArray): String {
        validateResponse(response, 2019)
        val state: ByteArray = body(response, 2019)
        // Balanced is the protobuf zero value and can be omitted from the reply.
        val id: Int = (value(state, 1)).toInt()
        val label: String =
            when (id) {
                0 -> "Balanced"
                1 -> "Silent"
                2 -> "Sport"
                3 -> "Accuracy"
                4 -> "Custom"
                5 -> "Fluid"
                6 -> "Custom 1"
                7 -> "Custom 2"
                8 -> "Raw"
                9 -> "Pure"
                else -> "Unknown (" + id + ")"
            }
        return (if (value(state, 2) == 0L) label else label + " (modified)")
    }

    fun optionEnabled(response: ByteArray, method: Int): Boolean {
        val field: Int =
            when (method) {
                873 -> 14
                874 -> 16
                else -> throw IllegalArgumentException("Unknown HSP option")
            }
        val wrapper: ByteArray = body(response, method)
        if (fields(wrapper).stream().noneMatch({ f -> f.number == 1 && f.wire == 2 })) {
            throw IllegalStateException("Missing HSP state")
        }
        return value(body(wrapper, 1), field) != 0L
    }

    const val MOTOR_STOP_C: Double = 60.0

    fun motorTemperature(response: ByteArray): Double {
        for (f in fields(body(response, 842))) {
            if (f.number == 3 && f.wire == 5) {
                return Float.fromBits((f.value).toInt()).toDouble()
            }
        }
        return Double.NaN
    }

    fun requireCoolMotor(celsius: Double) {
        if (!(celsius).isFinite()) {
            throw IllegalStateException("Motor temperature unavailable")
        }
        if (celsius >= MOTOR_STOP_C) {
            throw IllegalStateException(
                "Motor auto-stop at ${motorReading(celsius)}"
            )
        }
    }

    class InvalidSliderPosition(val position: Double) : IllegalArgumentException("Invalid slider position")

    fun sliderPosition(response: ByteArray): Double {
        val state: ByteArray = body(response, 842)
        if (state.size == 0) {
            throw IllegalArgumentException("Empty slider state")
        }
        // FW4 returns slider position as a fraction. Only HSP target commands use integer percent.
        val position: Double = (Float.fromBits((value(state, 1)).toInt())).toDouble()
        if (!(position).isFinite() || position < 0 || position > 1) {
            throw InvalidSliderPosition(position)
        }
        return position
    }

    data class Battery(val level: Int, val charging: Boolean)

    // BatteryGet and BatteryChanged both wrap BatteryState in field 1.
    fun battery(wrapper: ByteArray): Battery? {
        if (fields(wrapper).stream().noneMatch({ f -> f.number == 1 && f.wire == 2 })) {
            return null
        }
        val state: ByteArray = body(wrapper, 1)
        val level: Long = value(state, 1)
        if (level < 0 || level > 100) {
            return null
        }
        return Battery((level).toInt(), value(state, 18) != 0L)
    }

    fun playbackTime(response: ByteArray): Int {
        try {
            val state: ByteArray = body(body(response, 861), 1)
            for (field in fields(state)) {
                if (field.number == 5 && field.wire == 0) {
                    return (field.value).toInt()
                }
            }
        } catch (ignored: IllegalArgumentException) {}

        return -1
    }

    fun positionPercent(point: MotionEngine.Point): Long {
        return Math.round(point.position * 100)
    }

    fun add(points: List<MotionEngine.Point>, tail: Int): ByteArray {
        var `out`: ByteArrayOutputStream = ByteArrayOutputStream()
        for (point in points) {
            val encoded: ByteArray =
                message(1, join(integer(1, (point.t).toLong()), integer(2, positionPercent(point))))
            `out`.write(encoded, 0, encoded.size)
        }
        val encodedTail: ByteArray = integer(3, (tail).toLong())
        `out`.write(encodedTail, 0, encodedTail.size)
        return `out`.toByteArray()
    }
}
