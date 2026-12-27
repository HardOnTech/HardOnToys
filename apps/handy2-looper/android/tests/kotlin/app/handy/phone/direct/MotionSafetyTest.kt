package app.handy.phone.direct

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class MotionSafetyTest {
    private val safety = MotionSafety()

    private fun sample(position: Float, temp: Float = 25f) =
        Rpc.message(842, Rpc.join(Rpc.decimal(1, position), Rpc.decimal(3, temp)))

    @Test
    fun regionalReadings() {
        fun reading(tag: String) = motorReading(60.0, java.util.Locale.forLanguageTag(tag))
        assertEquals("140.0°F", reading("en-US"))
        assertEquals("60.0°C", reading("en-GB"))
        assertEquals("60,0°C", reading("nl-NL"))
        assertEquals("60.0°C", reading("en-US-u-mu-celsius"))
        assertEquals("140.0°F", reading("en-GB-u-mu-fahrenhe"))
        assertEquals("140.0°F", reading("en-GB-u-rg-uszzzz"))
    }

    @Test
    fun temperatureLimits() {
        safety.requireCoolMotor(59.99, 2999)
        assertFalse(safety.requiresReconnect)
        for ((temp, age) in listOf(60.0 to 0L, 28.0 to 3000L, Double.NaN to 0L, 22.0 to -1L)) {
            safety.beginConnection(false)
            assertThrows(IllegalStateException::class.java) { safety.requireCoolMotor(temp, age) }
            assertTrue(safety.requiresReconnect)
        }
    }

    @Test
    fun coolingAndConfirmedStopDoNotClearFault() {
        assertThrows(IllegalStateException::class.java) { safety.requireCoolMotor(65.0) }
        var stops = 0
        safety.requestStop(true) { stops++ }
        assertEquals(1, stops)
        safety.requireCoolMotor(25.0)
        assertThrows(IllegalStateException::class.java) { safety.beginConnection(true) }
        assertTrue(safety.requiresReconnect)
        safety.beginConnection(false)
        assertFalse(safety.requiresReconnect)
    }

    @Test
    fun missingBluetoothAndUnconfirmedStopBlockRecovery() {
        safety.requestStop(true) {}
        assertFalse(safety.requiresReconnect)
        assertThrows(IllegalStateException::class.java) {
            safety.requestStop(false) { fail("Transport unavailable") }
        }
        assertTrue(safety.requiresReconnect)
        safety.beginConnection(false)
        assertThrows(IOException::class.java) {
            safety.requestStop(true) { throw IOException("No acknowledgement") }
        }
        safety.requestStop(true) {}
        assertTrue(safety.requiresReconnect)
    }

    @Test
    fun homingCanSettleAtEitherEndpoint() {
        for (endpoint in listOf(0f, 1f)) {
            val readings = listOf(Float.NaN, -0.01f, 1.01f, endpoint).iterator()
            var waits = 0
            val result = safety.initialPosition({ sample(readings.next()) }, { false }) { waits++ }
            assertEquals(endpoint.toDouble(), result)
            assertEquals(3, waits)
        }
    }

    @Test
    fun startupDoesNotRetryTransportFailureOrMissingTemperature() {
        assertThrows(IOException::class.java) {
            safety.initialPosition({ throw IOException("Disconnected") }, { false }) { fail() }
        }
        val missing = Rpc.message(842, Rpc.decimal(1, 1f))
        assertThrows(IllegalStateException::class.java) {
            safety.initialPosition({ missing }, { false }) { fail() }
        }
        assertTrue(safety.requiresReconnect)
    }

    @Test
    fun reportsOnlyRejectedStartupReadingsInOrder() {
        val readings = listOf(-0.01f, Float.NaN, Float.POSITIVE_INFINITY, 1.02f, 1f).iterator()
        val rejected = mutableListOf<Pair<Int, Double>>()
        val result = safety.initialPosition(
            { sample(readings.next()) },
            { false },
            onRejected = { attempt, position -> rejected.add(attempt to position) },
        ) {}
        assertEquals(1.0, result)
        assertEquals(
            listOf(1 to (-0.01f).toDouble(), 2 to Double.NaN, 3 to Double.POSITIVE_INFINITY, 4 to 1.02f.toDouble()),
            rejected,
        )
    }

    @Test
    fun permanentInvalidPositionIsNeverClamped() {
        val attempts = mutableListOf<Int>()
        var reads = 0
        assertThrows(IllegalStateException::class.java) {
            safety.initialPosition(
                {
                    reads++
                    sample(1.02f)
                },
                { false },
                onRejected = { attempt, _ -> attempts.add(attempt) },
            ) {}
        }
        assertEquals(11, reads)
        assertEquals((1..11).toList(), attempts)
    }

    @Test
    fun stopCancelsStartupAndTemperatureFaultNeverRetries() {
        var cancelled = false
        assertNull(safety.initialPosition({ sample(-1f) }, { cancelled }) { cancelled = true })
        assertThrows(IllegalStateException::class.java) {
            safety.initialPosition({ sample(1.01f, 60f) }, { false }) { fail("Unsafe retry") }
        }
        assertTrue(safety.requiresReconnect)
    }
}
