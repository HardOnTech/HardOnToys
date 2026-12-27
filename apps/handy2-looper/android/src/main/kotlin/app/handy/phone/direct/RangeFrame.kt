package app.handy.phone.direct

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.Drawable

/** Keep the full travel visible even when only part of it is selected. */
internal class RangeFrame(private val density: Float) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val clip = Path()

    fun draw(canvas: Canvas, width: Int, height: Int, percent: Int, top: Boolean): GraphScale {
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
        val scale = GraphScale(height, density, percent, top)
        val upper = scale.start - scale.margin
        val lower = scale.end + scale.margin
        if (reduced) {
            frame(inset, upper, lower, 11 * density, LooperColors.graph, LooperColors.blue)
        }
        val center = scale.center
        paint.color = 0xff385676.toInt()
        canvas.drawLine(inset + rim, center, w - inset - rim, center, paint)
        // Earlier samples can belong to a different anchor. Never move them onto a false endpoint.
        canvas.save()
        val r = 11 * density
        clip.rewind()
        clip.addRoundRect(inset + density, upper + density, w - inset - density, lower - density,
            r, r, Path.Direction.CW)
        canvas.clipPath(clip)
        return scale
    }

    fun finish(canvas: Canvas, scale: GraphScale, handle: Drawable, x: Float, position: Double?) {
        canvas.restore()
        val y = position?.let { scale.y(it).coerceIn(scale.start, scale.end) } ?: scale.center
        paint.strokeWidth = 5 * density
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = LooperColors.track
        canvas.drawLine(x, scale.start, x, scale.end, paint)
        paint.color = LooperColors.mint
        canvas.drawLine(x, y, x, scale.end, paint)
        paint.strokeCap = Paint.Cap.BUTT
        handle.drawVertical(canvas, x, y, minOf(16 * density, scale.margin))
    }
}
