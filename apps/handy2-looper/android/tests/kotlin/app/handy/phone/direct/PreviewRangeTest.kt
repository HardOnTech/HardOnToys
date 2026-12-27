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
}
