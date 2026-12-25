package app.handy.phone.direct

import org.junit.Assert.*
import org.junit.Test

class PlaybackSettingsTest {
    @Test
    fun newInstallUsesTestedAdvancedSettings() {
        val settings = PlaybackSettings(emptyMap<String, Any>())
        assertEquals(100, settings.smoothing)
        assertEquals(70, settings.reduction)
        assertEquals(80, settings.interval)
        assertEquals(0, settings.minimumSpeed)
        assertFalse(settings.script || settings.jitter || settings.measured || settings.auto)
        assertEquals(100, settings.speed)
        assertEquals(100, settings.range)
        assertTrue(settings.top)
    }

    @Test
    fun previouslySavedAndNewChoicesOverrideDefaults() {
        val settings =
            PlaybackSettings(
                mapOf(
                    "reduction" to 10,
                    "minimumSpeed" to 6,
                    "bluetoothGap" to 500,
                    "smoothing" to 0,
                    "strokeRange" to 65,
                    "strokeTop" to false,
                    "loopSpeed" to 25,
                    "auto" to true,
                    "measured" to true,
                    "script" to true,
                    "jitter" to true,
                )
            )
        assertEquals(10, settings.reduction)
        assertEquals(6, settings.minimumSpeed)
        assertEquals(500, settings.interval)
        assertEquals(0, settings.smoothing)
        assertEquals(65, settings.range)
        assertFalse(settings.top)
        assertEquals(25, settings.speed)
        assertTrue(settings.auto && settings.measured && settings.script && settings.jitter)
    }
}
