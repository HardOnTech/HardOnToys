package app.handy.phone.direct

import android.content.Context
import android.graphics.Canvas
import android.widget.Button

internal class SlotButton(context: Context) : Button(context) {
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

    var saved = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    private val marker = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = LooperColors.blue
        strokeWidth = dp(3).toFloat()
        strokeCap = android.graphics.Paint.Cap.ROUND
    }
    private var pulsing = false

    fun pulse(active: Boolean) {
        if (pulsing == active) return
        pulsing = active
        if (active && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            startAnimation(android.view.animation.AlphaAnimation(1f, 0.58f).apply {
                duration = 650
                repeatCount = android.view.animation.Animation.INFINITE
                repeatMode = android.view.animation.Animation.REVERSE
            })
        } else clearAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (saved) {
            val x = width / 2f
            val y = height - dp(10).toFloat()
            canvas.drawLine(x - dp(3), y, x + dp(3), y, marker)
        }
    }
}
