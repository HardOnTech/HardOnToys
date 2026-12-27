package app.handy.phone.direct

import org.junit.Assert.*
import org.junit.Test

class BackgroundQueueTest {
    private val timing = BleQueueTiming()
    private val gap = PlaybackSettings.DEFAULT_INTERVAL

    @Test
    fun leavingTheGraphKeepsEnoughAcknowledgedTargetsForAStall() {
        val reducer = BlePointReducer()
        var generated = -20
        var acknowledged = -20
        fun refill(elapsed: Int, visible: Boolean) {
            val reserve = timing.recordedGap(gap, visible, measuring = true)
            val end = when {
                elapsed == 0 -> timing.lookAhead()
                reserve > 0 -> timing.recordedEnd(elapsed, acknowledged, reserve)
                else -> timing.end(elapsed, acknowledged)
            }
            val batch = mutableListOf<MotionEngine.Point>()
            while (generated < end) {
                generated += 20
                reducer.add(MotionEngine.Point(generated, 0.5), gap, batch)
            }
            if (elapsed == 0 || timing.needsRefill(elapsed, reducer.emittedTime(), reserve)) {
                reducer.flush(batch)
            }
            if (batch.isNotEmpty()) {
                timing.acknowledge(20)
                acknowledged = batch.last().t
            }
        }

        // After the foreground buffer has drained, a temperature read and scheduling
        // delay occupy 260 ms between refills, including the previous write.
        for (elapsed in 0..1000 step 40) refill(elapsed, visible = elapsed < 400)
        val writeMs = 20
        val temperatureReadMs = 160
        val workerDelayMs = 80
        val resumedAt = 1000 + writeMs + temperatureReadMs + workerDelayMs
        refill(resumedAt, visible = false)
        refill(resumedAt + 40, visible = true)
        assertThrows(IllegalStateException::class.java) { refill(acknowledged + 1, visible = false) }
    }

    @Test
    fun backgroundChecksNeedRoomEvenWithoutAnOverlay() {
        assertEquals(gap, timing.recordedGap(gap, visible = false, measuring = false))
        assertEquals(0, timing.recordedGap(gap, visible = true, measuring = false))
        assertEquals(gap, timing.recordedGap(gap, visible = true, measuring = true))
        assertEquals(500, timing.recordedGap(500, visible = true, measuring = false))
    }
}
