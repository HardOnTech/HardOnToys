package app.handy.phone.direct

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.MotionEvent
import android.widget.Button
import kotlin.math.cos

/** The slot number remains visible while the icon shows the pending action. */
internal class SlotButton(context: Context) : Button(context) {
    var saved = false
        set(value) {
            if (field == value) return
            field = value
            if (!value) cancelHold()
            invalidate()
        }
    var recording = false
        set(value) {
            if (field == value) return
            field = value
            if (value) cancelHold()
            invalidate()
        }
    var playing = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1.8f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val disk = Path().apply {
        moveTo(-6f, -6f); lineTo(3f, -6f); lineTo(6f, -3f)
        lineTo(6f, 6f); lineTo(-6f, 6f); close()
        moveTo(-3f, -6f); lineTo(-3f, -2f); lineTo(2f, -2f); lineTo(2f, -6f)
        moveTo(-3f, 6f); lineTo(-3f, 1f); lineTo(3f, 1f); lineTo(3f, 6f)
    }
    private val play = Path().apply {
        moveTo(-5f, -7f); lineTo(7f, 0f); lineTo(-5f, 7f); close()
    }
    private val trash = Path().apply {
        moveTo(-6f, -4f); lineTo(6f, -4f)
        moveTo(-2f, -6.5f); lineTo(2f, -6.5f)
        moveTo(-5f, -4f); lineTo(-4f, 6f); lineTo(4f, 6f); lineTo(5f, -4f)
        moveTo(-1.5f, -1.5f); lineTo(-1.5f, 3f)
        moveTo(1.5f, -1.5f); lineTo(1.5f, 3f)
    }

    private var started = -1L
    private val clear = Runnable {
        if (started >= 0 && saved && isEnabled && isPressed && isShown && hasWindowFocus()) {
            cancelHold()
            performLongClick()
        }
    }

    private fun cancelHold() {
        started = -1
        isPressed = false
        removeCallbacks(clear)
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (started < 0 && !(event.actionMasked == MotionEvent.ACTION_DOWN && saved && isEnabled)) {
            return super.onTouchEvent(event)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                started = SystemClock.uptimeMillis()
                isPressed = true
                postDelayed(clear, HOLD_MS)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> if (event.x !in 0f..width.toFloat() ||
                event.y !in 0f..height.toFloat()) cancelHold()
            MotionEvent.ACTION_UP -> {
                val tap = SystemClock.uptimeMillis() - started < PREVIEW_MS && isEnabled && saved
                cancelHold()
                if (tap) performClick()
            }
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> cancelHold()
        }
        return true
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) cancelHold()
    }

    override fun onDetachedFromWindow() {
        cancelHold()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!saved && !recording) return
        val now = SystemClock.uptimeMillis()
        val holding = started >= 0 && now - started >= PREVIEW_MS
        val animate = ValueAnimator.areAnimatorsEnabled()
        val scale = resources.displayMetrics.density
        canvas.save()
        canvas.translate(width / 2f, height / 2f + 11 * scale)
        canvas.scale(scale, scale)
        marker.style = Paint.Style.STROKE
        when {
            holding -> {
                val t = (now - started - PREVIEW_MS).toDouble() / (HOLD_MS - PREVIEW_MS)
                marker.color = 0xffed394b.toInt()
                if (animate) marker.alpha = pulse(t + 2 * t * t)
                canvas.drawPath(trash, marker)
            }
            recording -> {
                marker.style = Paint.Style.FILL
                marker.color = 0xffbf102f.toInt()
                if (animate) marker.alpha = pulse(now / 1_600.0)
                canvas.drawCircle(0f, 0f, 6f, marker)
            }
            playing -> {
                marker.style = Paint.Style.FILL
                marker.color = 0xff066334.toInt()
                canvas.drawPath(play, marker)
            }
            else -> {
                marker.color = currentTextColor
                canvas.drawPath(disk, marker)
            }
        }
        canvas.restore()
        if (started >= 0 || (recording && animate)) postInvalidateOnAnimation()
    }

    private fun pulse(cycles: Double) = (160 + 95 * cos(2 * Math.PI * cycles)).toInt()

    private companion object {
        const val PREVIEW_MS = 250L
        const val HOLD_MS = 1600L
    }
}
