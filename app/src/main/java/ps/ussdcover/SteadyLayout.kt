package ps.ussdcover

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.view.ViewGroup

/** Shows its child turned by quarter turns, so the content can stay put when the system turns the display. */
@SuppressLint("ViewConstructor")
class SteadyLayout(context: Context, private val child: View) : ViewGroup(context) {
    /** Clockwise quarter turns the system has added since the session began. */
    var systemTurns = 0
        set(v) { if (field != v) { field = v; requestLayout() } }

    init { setBackgroundColor(android.graphics.Color.BLACK); addView(child) }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec); val h = MeasureSpec.getSize(heightSpec)
        setMeasuredDimension(w, h)
        val iw = w - paddingLeft - paddingRight; val ih = h - paddingTop - paddingBottom
        val swap = systemTurns % 2 != 0
        child.measure(MeasureSpec.makeMeasureSpec(if (swap) ih else iw, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(if (swap) iw else ih, MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val cw = child.measuredWidth; val ch = child.measuredHeight
        val x = paddingLeft + (r - l - paddingLeft - paddingRight - cw) / 2
        val y = paddingTop + (b - t - paddingTop - paddingBottom - ch) / 2
        child.layout(x, y, x + cw, y + ch)
        child.pivotX = cw / 2f; child.pivotY = ch / 2f
        child.rotation = -90f * systemTurns
    }
}
