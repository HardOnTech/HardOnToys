package app.handy.phone.direct

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.widget.Button
import android.widget.LinearLayout
import kotlin.math.roundToInt

/** Reveal content by clipping its measured height, without scaling the controls. */
internal class ExpandablePanel(context: Context) : LinearLayout(context) {
    private var fraction = 0f
    private var animation: ValueAnimator? = null

    init {
        orientation = VERTICAL
        visibility = GONE
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        setMeasuredDimension(measuredWidth, (measuredHeight * fraction).roundToInt())
    }

    fun bind(button: Button, onToggle: (Boolean) -> Unit) {
        button.setTextColor(Color.WHITE)
        button.backgroundTintList =
            ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()),
                intArrayOf(LooperColors.selected, LooperColors.button),
            )
        button.setOnClickListener {
            val expand = !button.isSelected
            button.isSelected = expand
            animation?.cancel()
            onToggle(expand)
            visibility = VISIBLE
            val target = if (expand) 1f else 0f
            val animator = ValueAnimator.ofFloat(fraction, target)
            animation = animator
            animator.duration = 200
            animator.addUpdateListener {
                fraction = it.animatedValue as Float
                requestLayout()
            }
            animator.addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (fraction == 0f) visibility = GONE
                        this@ExpandablePanel.animation = null
                    }
                }
            )
            animator.start()
        }
    }
}
