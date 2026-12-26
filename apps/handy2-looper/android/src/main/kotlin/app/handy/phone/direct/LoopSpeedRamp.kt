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
    private var running = false

    constructor(random: Random) {
        this.random = random
    }

    fun enabled(): Boolean {
        return enabled
    }

    fun connect(manual: Int): Int {
        require(manual in 25..TARGET)
        dragging = false
        running = false
        speed = if (enabled) minOf(100, manual) else manual
        return speed
    }

    fun advance(now: Long, playing: Boolean = running): Int {
        if (!playing) running = false
        if (!enabled || dragging || !playing) {
            return speed
        }
        if (!running) {
            running = true
            start(now)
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
        if (running && enabled && !dragging) {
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
        if (running && enabled && !dragging) {
            start(now)
        }
        return speed
    }

    fun endDrag(now: Long): Int {
        if (!dragging) {
            return advance(now)
        }
        dragging = false
        if (enabled && running) {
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
