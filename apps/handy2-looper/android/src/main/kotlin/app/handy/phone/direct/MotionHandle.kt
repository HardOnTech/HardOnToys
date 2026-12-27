package app.handy.phone.direct

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.widget.SeekBar

internal fun SeekBar.useHandle() {
    progressTintList = ColorStateList.valueOf(LooperColors.mint)
    progressBackgroundTintList = ColorStateList.valueOf(LooperColors.track)
    thumbTintList = null
    thumb = context.getDrawable(R.drawable.motion_handle)
    val radius = thumb.intrinsicWidth / 2
    thumbOffset = radius
    setPadding(radius, 0, radius, 0)
}

internal fun Drawable.drawVertical(canvas: Canvas, x: Float, y: Float, radius: Float) {
    canvas.save()
    canvas.translate(x, y)
    canvas.rotate(90f)
    val r = radius.toInt()
    setBounds(-r, -r, r, r)
    draw(canvas)
    canvas.restore()
}
