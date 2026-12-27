package app.handy.phone.direct

class StrokeRange {
    private var percent: Int = 100
    private var lowerLimit: Int? = null
    private var top: Boolean = true
    private var position: Double = 0.5
    private var velocity: Double = 0.0
    private var frameVelocity: Double = 0.0
    private var transitioning: Boolean = false
    private var anchor = Double.NaN
    private var from = 0.0
    private var destination = 0.0
    private var step = 0

    // Advance only when generating a new 20 ms target, never on a UI or wall-clock tick.
    private fun anchorOffset(span: Double): Double {
        val travel = 1.0 - span
        if (travel == 0.0) {
            anchor = Double.NaN
            return 0.0
        }
        val requested = lowerLimit?.let { it.toDouble() / (100 - percent) } ?: if (top) 1.0 else 0.0
        if (anchor.isNaN()) {
            // Start with the closest band containing the measured startup position.
            anchor = requested.coerceIn(
                ((position - span) / travel).coerceIn(0.0, 1.0),
                (position / travel).coerceIn(0.0, 1.0),
            )
            destination = Double.NaN
        }
        if (requested != destination) {
            from = anchor
            destination = requested
            step = 0
        }
        val t = minOf(++step, 100) / 100.0
        anchor = from + (destination - from) * t * t * (3 - 2 * t)
        return travel * anchor
    }

    @Synchronized
    fun percent(): Int {
        return percent
    }

    @Synchronized
    fun top(): Boolean {
        return top
    }

    @Synchronized
    fun setTop(value: Boolean) {
        lowerLimit = null
        top = value
    }

    @Synchronized
    fun setPercent(value: Int) {
        if (value < 50 || value > 100) {
            throw IllegalArgumentException("Stroke range must be 50% to 100%")
        }
        lowerLimit = null
        percent = value
    }

    @Synchronized
    fun setLimits(lower: Int, upper: Int) {
        require(lower in 0..50 && upper in (lower + 50)..100)
        percent = upper - lower
        top = upper == 100
        lowerLimit = lower
    }

    @Synchronized
    fun reset(initial: Double) {
        if (!(initial).isFinite() || initial < 0 || initial > 1) {
            throw IllegalArgumentException("Invalid initial position")
        }
        anchor = Double.NaN
        position = initial
        velocity = 0.0
        frameVelocity = 0.0
        transitioning = false
    }

    @Synchronized
    fun logicalPosition(physical: Double): Double {
        if (!(physical).isFinite() || physical < 0 || physical > 1) {
            throw IllegalArgumentException("Invalid position")
        }
        val span: Double = percent / 100.0
        val minimum = lowerLimit?.div(100.0) ?: if (top) 1 - span else 0.0
        return Math.max(0.0, Math.min(1.0, (physical - minimum) / span))
    }

    @Synchronized
    fun output(logical: Double): Double {
        if (!(logical).isFinite() || logical < 0 || logical > 1) {
            throw IllegalArgumentException("Invalid position")
        }
        val span: Double = percent / 100.0
        val target: Double = anchorOffset(span) + span * logical
        val nextVelocity: Double = (target - position) / 0.02
        val old: Double = position
        if (
            !transitioning &&
                Math.abs(nextVelocity) <= 10 &&
                Math.abs(nextVelocity - frameVelocity) <= 5
        ) {
            position = target
            velocity = nextVelocity
        } else {
            for (i in 0 until 8) {
                val acceleration: Double =
                    Math.max(-250.0, Math.min(250.0, 6400 * (target - position) - 160 * velocity))
                velocity = Math.max(-10.0, Math.min(10.0, velocity + acceleration * 0.0025))
                position = Math.max(0.0, Math.min(1.0, position + velocity * 0.0025))
                if ((position == 0.0 && velocity < 0) || (position == 1.0 && velocity > 0)) {
                    velocity = 0.0
                }
            }
            val actualVelocity: Double = (position - old) / 0.02
            transitioning =
                Math.abs(position - target) > 0.003 || Math.abs(nextVelocity - actualVelocity) > 2
        }
        val boundedVelocity: Double =
            Math.max(
                Math.max(-10.0, frameVelocity - 5),
                Math.min(Math.min(10.0, frameVelocity + 5), (position - old) / 0.02),
            )
        val bounded: Double = Math.max(0.0, Math.min(1.0, old + boundedVelocity * 0.02))
        if (Math.abs(bounded - position) > 1e-9) {
            transitioning = true
            velocity = boundedVelocity
        }
        position = bounded
        frameVelocity = (position - old) / 0.02
        return position
    }

    companion object {
        fun trackInput(y: Double, percent: Int, top: Boolean): Double {
            if (!(y).isFinite()) {
                throw IllegalArgumentException("Invalid touch position")
            }
            if (percent < 50 || percent > 100) {
                throw IllegalArgumentException("Stroke range must be 50% to 100%")
            }
            val span: Double = percent / 100.0
            val start: Double = (if (top) 0.0 else 1 - span)
            return Math.max(0.0, Math.min(1.0, 1 - (y - start) / span))
        }
    }
}
