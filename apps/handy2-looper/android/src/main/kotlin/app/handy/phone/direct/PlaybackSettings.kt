package app.handy.phone.direct

/** Playback choices only. Never restore an active loop or a motion command. */
internal class PlaybackSettings(private val values: Map<String, *>) {
    companion object {
        const val DEFAULT_REDUCTION = 70
        const val DEFAULT_INTERVAL = 80
    }

    private fun number(key: String, range: IntRange, default: Int) =
        (values[key] as? Int)?.takeIf { it in range } ?: default

    val smoothing = number("smoothing", 0..100, 100)
    val reduction = number("reduction", 0..200, DEFAULT_REDUCTION)
    val minimumSpeed = number("minimumSpeed", 0..20, 0)
    val interval =
        number("bluetoothGap", 20..BlePointReducer.MAX_GAP_MS, DEFAULT_INTERVAL).takeIf {
            it % 20 == 0
        } ?: DEFAULT_INTERVAL
    val range = number("strokeRange", 50..100, 100)
    val top = values["strokeTop"] as? Boolean ?: true
    val speed = number("loopSpeed", 25..200, 100)
    val auto = values["auto"] == true
    val measured = values["measured"] == true
    val script = values["script"] == true
    val jitter = values["jitter"] == true
}
