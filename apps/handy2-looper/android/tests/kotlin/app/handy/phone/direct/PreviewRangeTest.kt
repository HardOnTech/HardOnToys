package app.handy.phone.direct

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PreviewRangeTest {
    @Test
    fun mapsBothLimitsAndRestoresStandardAnchor() {
        val range = StrokeRange()
        range.setLimits(20, 80)
        assertEquals(60, range.percent())
        assertEquals(0.5, range.logicalPosition(0.5), 1e-8)
        repeat(150) { range.output(0.0) }
        assertEquals(0.2, range.output(0.0), 1e-8)
        repeat(150) { range.output(1.0) }
        assertEquals(0.8, range.output(1.0), 1e-8)
        range.setTop(true)
        assertEquals(0.0, range.logicalPosition(0.4), 1e-8)
        range.setLimits(0, 100)
        assertEquals(0.35, range.logicalPosition(0.35), 1e-8)
    }

    @Test
    fun rejectsInvalidUpdatesWithoutChangingMinimumBand() {
        val range = StrokeRange()
        range.setLimits(25, 75)
        for ((low, high) in listOf(-1 to 70, 10 to 101, 25 to 74, 80 to 20)) {
            assertThrows(IllegalArgumentException::class.java) { range.setLimits(low, high) }
        }
        assertEquals(50, range.percent())
        assertEquals(0.5, range.logicalPosition(0.5), 1e-8)
    }

    @Test
    fun compensationIsOptionalProportionalAndCapped() {
        val engine = MotionEngine()
        engine.setMinimumSpeed(0, 50)
        assertEquals(100, engine.effectiveSpeedPercent())
        engine.setStrokeCompensation(true)
        assertEquals(200, engine.effectiveSpeedPercent())
        assertEquals(100, engine.loopSpeedPercent())
        engine.setMinimumSpeed(0, 75)
        assertEquals(133, engine.effectiveSpeedPercent())
        engine.setLoopSpeedPercent(180)
        assertEquals(200, engine.effectiveSpeedPercent())
        engine.setMinimumSpeed(0, 100)
        assertEquals(180, engine.effectiveSpeedPercent())
        engine.setMinimumSpeed(0, 50)
        engine.setLoopSpeedPercent(25)
        assertEquals(50, engine.effectiveSpeedPercent())
        engine.setStrokeCompensation(false)
        assertEquals(25, engine.effectiveSpeedPercent())
    }

    @Test
    fun compensationChangesRecordedPhaseWithoutRestartingOrSkippingOutputFrames() {
        val engine = MotionEngine()
        engine.reset(0.5)
        engine.setMinimumSpeed(5, 50)
        engine.playLoop((0..2000 step 20).map {
            MotionEngine.Point(it, 0.5 + 0.2 * kotlin.math.sin(it * Math.PI / 1000))
        })
        for (t in 0..1200 step 20) engine.output(t, t.toLong())
        val phase = engine.snapshotAt(1200)!!.phase
        engine.setStrokeCompensation(true)
        engine.output(1220, 1220L)
        assertEquals((phase + 4000) % 200000, engine.snapshotAt(1220)!!.phase)
        engine.setStrokeCompensation(false)
        engine.output(1240, 1240L)
        assertEquals((phase + 6000) % 200000, engine.snapshotAt(1240)!!.phase)
    }
}
