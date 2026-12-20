package uz.qarzdaftari

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

object Ui {
    const val PRIMARY = 0xFF00897B.toInt()
    const val RED = 0xFFE53935.toInt()
    const val GREEN = 0xFF43A047.toInt()
    const val ORANGE = 0xFFFB8C00.toInt()
    const val BG = 0xFFF2F3F8.toInt()
    const val TEXT2 = 0xFF666A7A.toInt()

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun text(c: Context, s: String, size: Float = 15f, color: Int = Color.BLACK, bold: Boolean = false) =
        TextView(c).apply {
            text = s; textSize = size; setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    fun button(c: Context, s: String, color: Int = PRIMARY, onClick: () -> Unit) = Button(c).apply {
        text = s; isAllCaps = false; setTextColor(Color.WHITE); textSize = 15f
        background = round(color, dp(c, 10))
        setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8))
        setOnClickListener { onClick() }
    }

    fun round(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = radius.toFloat() }

    fun card(c: Context) = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = round(Color.WHITE, dp(c, 14))
        setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(c, 10) }
    }

    /** Oddiy progress chizig'i (0..1). */
    fun bar(c: Context, frac: Float, color: Int): View {
        val outer = LinearLayout(c).apply {
            background = round(0xFFE3E5EE.toInt(), dp(c, 4))
            layoutParams = LinearLayout.LayoutParams(-1, dp(c, 7)).apply { topMargin = dp(c, 6) }
        }
        val f = frac.coerceIn(0f, 1f)
        outer.addView(View(c).apply { background = round(color, dp(c, 4)) },
            LinearLayout.LayoutParams(0, -1, f))
        outer.addView(View(c), LinearLayout.LayoutParams(0, -1, 1f - f))
        return outer
    }

    private val moneyFmt get() = java.text.DecimalFormat("#,###", java.text.DecimalFormatSymbols(java.util.Locale.US).apply { groupingSeparator = ' ' })
    fun money(v: Long, cur: String) = moneyFmt.format(v) + if (cur == "USD") " $" else " so'm"
    fun date(t: Long): String = java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.US).format(java.util.Date(t))

    fun dayStart(t: Long = System.currentTimeMillis()): Long {
        val c = java.util.Calendar.getInstance(); c.timeInMillis = t
        c.set(java.util.Calendar.HOUR_OF_DAY, 0); c.set(java.util.Calendar.MINUTE, 0)
        c.set(java.util.Calendar.SECOND, 0); c.set(java.util.Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun field(c: Context, hint: String, type: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) =
        EditText(c).apply { this.hint = hint; inputType = type; isSingleLine = type and InputType.TYPE_TEXT_FLAG_MULTI_LINE == 0 }

    fun toast(c: Context, s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()

    fun header(c: Context, s: String) = text(c, s, 13f, TEXT2, true).apply {
        setPadding(dp(c, 4), dp(c, 8), 0, dp(c, 6))
        gravity = Gravity.START
    }
}
