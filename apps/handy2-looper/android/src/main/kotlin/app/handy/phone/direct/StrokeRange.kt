package app.handy.phone.direct

class StrokeRange {
    private var percent: Int = 100
    private var top: Boolean = true
    private var position: Double = 0.5
    private var velocity: Double = 0.0
    private var frameVelocity: Double = 0.0
    private var transitioning: Boolean = false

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
        top = value
    }

    @Synchronized
    fun setPercent(value: Int) {
        if (value < 50 || value > 100) {
            throw IllegalArgumentException("Stroke range must be 50% to 100%")
        }
        percent = value
    }

    @Synchronized
    fun reset(initial: Double) {
        if (!(initial).isFinite() || initial < 0 || initial > 1) {
            throw IllegalArgumentException("Invalid initial position")
        }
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
        val minimum: Double = (if (top) 1 - span else 0.0)
        return Math.max(0.0, Math.min(1.0, (physical - minimum) / span))
    }

    @Synchronized
    fun output(logical: Double): Double {
        if (!(logical).isFinite() || logical < 0 || logical > 1) {
            throw IllegalArgumentException("Invalid position")
        }
        val span: Double = percent / 100.0
        val target: Double = ((if (top) 1 - span else 0.0)) + span * logical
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
