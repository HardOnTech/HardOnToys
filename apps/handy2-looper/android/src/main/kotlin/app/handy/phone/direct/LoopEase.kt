package app.handy.phone.direct

/** Times are on the outgoing motion timeline, including buffered frames. */
class LoopEase {
    private var start = 0
    private var duration = 0
    private var initial = 0.0
    @Volatile var pausing = false
        private set

    @Synchronized fun begin(t: Int, ms: Int) {
        start = t
        duration = ms
        initial = 0.0
        pausing = false
    }

    @Synchronized fun pause(t: Int, ms: Int) {
        if (pausing) return
        initial = rate(t)
        start = t
        duration = ms
        pausing = true
    }

    @Synchronized fun rate(t: Int): Double {
        val x = if (duration == 0) 1.0 else ((t - start).toDouble() / duration).coerceIn(0.0, 1.0)
        val fraction = x * x * (3 - 2 * x)
        return if (pausing) initial * (1 - fraction) else fraction
    }

    @Synchronized fun complete(t: Int) = pausing && t - start >= duration
}
