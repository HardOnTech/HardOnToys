package app.handy.phone.direct

/** A successful Stop acknowledges the command, but cannot clear a prior control fault. */
internal class MotionSafety {
    @Volatile
    var requiresReconnect = false
        private set

    fun fault() {
        requiresReconnect = true
    }

    fun beginConnection(automatic: Boolean) {
        check(!automatic || !requiresReconnect) { "Reconnect manually after a fault" }
        requiresReconnect = false
    }

    fun temperature(celsius: Double, ageMs: Long): Double =
        if (ageMs in 0L until 3000L) celsius else Double.NaN

    fun requireCoolMotor(celsius: Double, ageMs: Long = 0L) {
        try {
            Rpc.requireCoolMotor(temperature(celsius, ageMs))
        } catch (error: IllegalStateException) {
            fault()
            throw error
        }
    }

    // Homing may briefly report a position outside the normalized stroke.
    // Retry only position errors, never a failed transport or temperature check.
    fun initialPosition(
        read: () -> ByteArray,
        cancelled: () -> Boolean,
        onRejected: (Int, Double) -> Unit = { _, _ -> },
        waitForSample: () -> Unit,
    ): Double? {
        repeat(11) { attempt ->
            if (cancelled()) return null
            val response = read()
            requireCoolMotor(Rpc.motorTemperature(response))
            try {
                return Rpc.sliderPosition(response)
            } catch (error: Rpc.InvalidSliderPosition) {
                onRejected(attempt + 1, error.position)
                if (attempt == 10) {
                    throw IllegalStateException(
                        "Invalid slider position. Wait for startup to finish and reconnect.",
                        error,
                    )
                }
                if (cancelled()) return null
                waitForSample()
            }
        }
        error("No slider position")
    }

    fun requestStop(ready: Boolean, send: () -> Unit) {
        try {
            check(ready) { "Bluetooth is unavailable" }
            send()
        } catch (error: Exception) {
            fault()
            throw error
        }
    }
}
