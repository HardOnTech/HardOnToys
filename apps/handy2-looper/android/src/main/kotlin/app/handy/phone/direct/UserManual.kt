package app.handy.phone.direct

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

internal fun scrollbarSide(leftHand: Boolean) =
    if (leftHand) View.SCROLLBAR_POSITION_LEFT else View.SCROLLBAR_POSITION_RIGHT

/** The help page is local. Only headings and bold text need styling in the manual. */
internal class UserManual(context: Context) : ScrollView(context) {
    private val emphasis = Regex("""\*\*(.+?)\*\*""")

    init {
        val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val gap = (context.resources.displayMetrics.density * 12).toInt()
        content.setPadding(gap, 0, gap, gap)
        addView(content)
        isVerticalScrollBarEnabled = true
        isScrollbarFadingEnabled = false
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        context.assets.open("user-manual.md").bufferedReader().useLines { lines ->
            for (line in lines.filter { it.isNotBlank() }) {
                if (line.startsWith("<img src=\"images/looper-icon.png\"")) {
                    content.addView(android.widget.ImageView(context).apply {
                        setImageResource(R.mipmap.ic_launcher)
                    }, gap * 4, gap * 4)
                    continue
                }
                val heading = line.startsWith("#")
                val paragraph =
                    TextView(context).apply {
                        text = styled(line.trimStart('#', ' '))
                        textSize =
                            when {
                                line.startsWith("# ") -> 23f
                                heading -> 19f
                                else -> 16f
                            }
                        setTextColor(if (heading) 0xff75e8ae.toInt() else 0xffe6edf5.toInt())
                        setLineSpacing(0f, 1.12f)
                        setPadding(0, if (heading) gap * 2 else gap, gap, 0)
                        if (heading) {
                            setTypeface(typeface, Typeface.BOLD)
                            if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
                        }
                    }
                content.addView(paragraph)
            }
        }
    }

    private fun styled(line: String): CharSequence {
        val result = SpannableStringBuilder()
        var offset = 0
        for (match in emphasis.findAll(line)) {
            result.append(line, offset, match.range.first)
            result.append(
                match.groupValues[1],
                StyleSpan(Typeface.BOLD),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            offset = match.range.last + 1
        }
        return result.append(line, offset, line.length)
    }
}
