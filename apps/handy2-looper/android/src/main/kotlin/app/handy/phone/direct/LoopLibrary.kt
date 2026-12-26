package app.handy.phone.direct

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.util.ArrayList
import java.util.Collections
import java.util.Random

class LoopLibrary {
    @Synchronized
    fun preferredSlot(last: Int): Int =
        if (slots.getOrNull(last) != null) last else slots.indexOfFirst { it != null }

    private val slots: MutableList<List<MotionEngine.Point>?> =
        ArrayList(Collections.nCopies(CAPACITY, null))

    @Synchronized
    fun save(points: List<MotionEngine.Point>): Int {
        val checked: List<MotionEngine.Point> = validate(points)
        for (i in 0 until CAPACITY) {
            if (slots[i] == null) {
                slots.set(i, checked)
                return i
            }
        }
        return -1
    }

    @Synchronized
    fun clear(slot: Int) {
        checkIndex(slot)
        slots.set(slot, null)
    }

    @Synchronized
    fun get(slot: Int): List<MotionEngine.Point> {
        checkIndex(slot)
        val points: List<MotionEngine.Point>? = slots[slot]
        if (points == null) {
            throw IllegalStateException("Loop slot is empty")
        }
        return points
    }

    @Synchronized
    fun occupied(): BooleanArray {
        val result = BooleanArray(CAPACITY)
        for (i in 0 until CAPACITY) {
            result[i] = slots[i] != null
        }
        return result
    }

    @Synchronized
    fun randomNext(previous: Int, random: Random): Int {
        val choices: MutableList<Int> = ArrayList()
        for (i in 0 until CAPACITY) {
            if (slots[i] != null && i != previous) {
                choices.add(i)
            }
        }
        if (choices.isEmpty() && previous >= 0 && previous < CAPACITY && slots[previous] != null) {
            return previous
        }
        if (choices.isEmpty()) {
            return -1
        }
        return choices.get(random.nextInt(choices.size))
    }

    @Synchronized
    fun encode(): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { `out` ->
            `out`.writeInt(MAGIC)
            `out`.writeInt(CAPACITY)
            for (slot in slots) {
                `out`.writeInt((if (slot == null) 0 else slot.size))
                if (slot != null) {
                    for (point in slot) {
                        `out`.writeInt(point.t)
                        `out`.writeDouble(point.position)
                    }
                }
            }
        }
        return bytes.toByteArray()
    }

    companion object {
        const val CAPACITY: Int = 10
        private val MAGIC: Int = 0x484c5031
        private const val MAX_POINTS: Int = 3101

        fun decode(bytes: ByteArray): LoopLibrary {
            val result = LoopLibrary()
            DataInputStream(ByteArrayInputStream(bytes)).use { `in` ->
                if (`in`.readInt() != MAGIC || `in`.readInt() != CAPACITY) {
                    throw IOException("Unknown loop library format")
                }
                for (slot in 0 until CAPACITY) {
                    val count: Int = `in`.readInt()
                    if (count < 0 || count > MAX_POINTS) {
                        throw IOException("Invalid loop length")
                    }
                    if (count == 0) {
                        continue
                    }
                    val points: MutableList<MotionEngine.Point> = ArrayList(count)
                    for (i in 0 until count) {
                        points.add(MotionEngine.Point(`in`.readInt(), `in`.readDouble()))
                    }
                    try {
                        result.slots.set(slot, validate(points))
                    } catch (error: IllegalArgumentException) {
                        throw IOException("Invalid saved loop in slot " + (slot + 1), error)
                    }
                }
                if (`in`.read() != -1) {
                    throw IOException("Unexpected data after loop library")
                }
            }
            return result
        }

        fun validate(points: List<MotionEngine.Point>): List<MotionEngine.Point> {
            if (points.size < 2 || points.size > MAX_POINTS) {
                throw IllegalArgumentException("Invalid loop length")
            }
            for (i in 0 until points.size) {
                val point: MotionEngine.Point = points[i]
                if (
                    point.t != i * 20 ||
                        !(point.position).isFinite() ||
                        point.position < 0 ||
                        point.position > 1
                ) {
                    throw IllegalArgumentException("Invalid loop point at index " + i)
                }
            }
            return Collections.unmodifiableList(ArrayList(points))
        }

        private fun checkIndex(slot: Int) {
            if (slot < 0 || slot >= CAPACITY) {
                throw IllegalArgumentException("Invalid loop slot")
            }
        }
    }
}
