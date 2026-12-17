package app.focusguard.phone

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.Button

/** Priyamx look: black and orange, square boxes. */
object Theme {
    val BG = Color.rgb(10, 10, 10)
    val CARD = Color.rgb(22, 22, 22)
    val CARD2 = Color.rgb(34, 34, 34)
    val LINE = Color.rgb(52, 52, 52)
    val ORANGE = Color.rgb(255, 122, 0)
    val TEXT = Color.WHITE
    val MUTED = Color.rgb(160, 160, 160)
    val GOOD = Color.rgb(255, 160, 60)
    val BAD = Color.rgb(255, 80, 70)

    fun rounded(color: Int, radius: Float, stroke: Int = 0, strokeColor: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius
        if (stroke > 0) setStroke(stroke, strokeColor)
    }

    /** A square box, optionally with a border. */
    fun box(color: Int, stroke: Int = 0, strokeColor: Int = 0) = rounded(color, 0f, stroke, strokeColor)

    /** Filled orange button (main action) or orange outline (small action). Square. */
    fun style(b: Button, dp: Float, main: Boolean) {
        b.isAllCaps = false
        b.textSize = if (main) 17f else 14f
        b.setTextColor(if (main) Color.BLACK else ORANGE)
        b.setTypeface(b.typeface, android.graphics.Typeface.BOLD)
        b.background = if (main) box(ORANGE) else box(Color.TRANSPARENT, (1.5f * dp).toInt(), ORANGE)
        b.stateListAnimator = null
        val v = ((if (main) 14 else 8) * dp).toInt(); val h = (16 * dp).toInt()
        b.setPadding(h, v, h, v)
        b.minHeight = 0; b.minimumHeight = 0; b.minWidth = 0; b.minimumWidth = 0
    }
}
