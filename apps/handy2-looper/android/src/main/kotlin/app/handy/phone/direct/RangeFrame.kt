package app.handy.phone.direct

import android.graphics.Canvas
import android.graphics.Paint

/** Keep the full travel visible even when only part of it is selected. */
internal class RangeFrame(private val density: Float) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(canvas: Canvas, width: Int, height: Int, percent: Int, top: Boolean): Float {
        val w = width.toFloat()
        val h = height.toFloat()
        val reduced = percent < 100
        fun frame(left: Float, upper: Float, lower: Float, radius: Float, fill: Int, edge: Int) {
            paint.style = Paint.Style.FILL
            paint.color = fill
            canvas.drawRoundRect(left, upper, w - left, lower, radius, radius, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = density
            paint.color = edge
            canvas.drawRoundRect(left, upper, w - left, lower, radius, radius, paint)
        }
        val rim = density / 2
        frame(rim, rim, h - rim, 15 * density,
            if (reduced) 0xff102036.toInt() else LooperColors.graph, LooperColors.track)
        val inset = if (reduced) 4 * density else rim
        val span = h * percent / 100f
        val upper = if (top) inset else h - span
        val lower = if (top) span else h - inset
        if (reduced) {
            frame(inset, upper, lower, 11 * density, LooperColors.graph, LooperColors.blue)
        }
        val center = (upper + lower) / 2f
        paint.color = 0xff385676.toInt()
        canvas.drawLine(inset + rim, center, w - inset - rim, center, paint)
        return center
    }
}
