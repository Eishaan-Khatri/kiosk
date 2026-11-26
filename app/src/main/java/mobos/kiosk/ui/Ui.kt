package mobos.kiosk.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * All screens are built in Kotlin code (no XML layouts), so each screen is one readable file.
 * These helpers keep that code short. Colours are in [C].
 */
object C {
    val BG = Color.rgb(250, 250, 247)
    val TEXT = Color.rgb(25, 25, 25)
    val MUTED = Color.rgb(110, 110, 110)
    val GREEN = Color.rgb(0, 128, 60)
    val RED = Color.rgb(200, 30, 30)
    val CARD = Color.WHITE
    val WARN_BG = Color.rgb(255, 243, 205)
    val DANGER_BG = Color.rgb(253, 226, 226)
    val LINE = Color.rgb(230, 230, 225)
}

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun Context.label(text: CharSequence = "", size: Float = 16f, bold: Boolean = false, color: Int = C.TEXT) =
    TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

fun Context.button(text: String, onClick: () -> Unit) = Button(this).apply {
    this.text = text
    isAllCaps = false
    textSize = 16f
    gravity = Gravity.CENTER
    setOnClickListener { onClick() }
    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = dp(6) }
}

fun Context.column(padding: Int = 16) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
}

fun Context.row() = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

fun Context.card(bg: Int = C.CARD): LinearLayout = column(14).apply {
    background = GradientDrawable().apply { setColor(bg); cornerRadius = dp(12).toFloat(); setStroke(dp(1), C.LINE) }
    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = dp(10) }
}

fun View.weight(w: Float): View = apply {
    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w)
}

fun View.visible(v: Boolean) { visibility = if (v) View.VISIBLE else View.GONE }
