package app.handy.phone.direct

import android.content.Context
import android.view.View
import android.widget.LinearLayout

/** Same two rows and 7% viewport sizing as the web controller. */
internal class SlotDock(context: Context) : LinearLayout(context) {
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
    private val gap = dp(7)
    private val rows = List(2) { LinearLayout(context) }

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        rows.forEachIndexed { index, row ->
            addView(row, LayoutParams(-1, 0, 1f).apply {
                topMargin = if (index == 0) 0 else gap
            })
        }
    }

    fun addTile(tile: SlotButton, index: Int) {
        rows[index / 5].addView(tile, LayoutParams(0, -1, 1f).apply {
            leftMargin = if (index % 5 == 0) 0 else gap
        })
    }

    fun dockHeight(): Int {
        val height = dp(resources.configuration.screenHeightDp)
        return 2 * ((height * 0.07f + 0.5f).toInt().coerceIn(dp(48), dp(88))) + gap
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dockHeight(), MeasureSpec.EXACTLY))
    }
}
