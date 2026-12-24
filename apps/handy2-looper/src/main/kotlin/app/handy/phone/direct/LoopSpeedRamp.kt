package app.handy.phone.direct

import java.util.Random

class LoopSpeedRamp {
    private val random: Random
    private var speed: Int = 100
    private var startSpeed: Int = 0
    private var startTime: Long = 0L
    private var duration: Long = 0L
    private var enabled: Boolean = false
    private var dragging: Boolean = false

    constructor(random: Random) {
        this.random = random
    }

    fun enabled(): Boolean {
        return enabled
    }

    fun advance(now: Long): Int {
        if (!enabled || dragging) {
            return speed
        }
        val elapsed: Long = now - startTime
        if (elapsed < 0) {
            throw IllegalArgumentException("Time must be monotonic")
        }
        if (elapsed >= duration) {
            speed = TARGET
        } else {
            speed = startSpeed + (((TARGET - startSpeed) * elapsed / duration)).toInt()
        }
        return speed
    }

    fun setEnabled(value: Boolean, now: Long): Int {
        if (enabled == value) {
            return advance(now)
        }
        if (enabled) {
            advance(now)
        }
        enabled = value
        if (enabled && !dragging) {
            start(now)
        }
        return speed
    }

    fun beginDrag(now: Long): Int {
        advance(now)
        dragging = true
        return speed
    }

    fun setManual(percent: Int, now: Long): Int {
        if (percent < 25 || percent > TARGET) {
            throw IllegalArgumentException("Loop speed must be 25% to 200%")
        }
        if (percent == speed) {
            return speed
        }
        speed = percent
        if (enabled && !dragging) {
            start(now)
        }
        return speed
    }

    fun endDrag(now: Long): Int {
        if (!dragging) {
            return advance(now)
        }
        dragging = false
        if (enabled) {
            start(now)
        }
        return speed
    }

    private fun start(now: Long) {
        startTime = now
        startSpeed = speed
        duration = 300000L + random.nextInt(420001)
    }

    companion object {
        private const val TARGET: Int = 200
    }
}
