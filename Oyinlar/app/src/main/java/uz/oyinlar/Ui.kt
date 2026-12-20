package uz.oyinlar

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.Button
import android.widget.TextView

object Ui {
    const val BG = 0xFF1A1B2E.toInt()
    const val CARD = 0xFF262842.toInt()
    const val PURPLE = 0xFF7E57C2.toInt()
    const val GREEN = 0xFF43A047.toInt()
    const val RED = 0xFFE53935.toInt()
    const val ORANGE = 0xFFFB8C00.toInt()
    const val BLUE = 0xFF1E88E5.toInt()
    const val TEXT2 = 0xFFA8ABC8.toInt()

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun text(c: Context, s: String, size: Float = 15f, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(c).apply { text = s; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD }

    fun round(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = radius.toFloat() }

    fun button(c: Context, s: String, color: Int = PURPLE, size: Float = 16f, onClick: () -> Unit) = Button(c).apply {
        text = s; isAllCaps = false; setTextColor(Color.WHITE); textSize = size
        typeface = Typeface.DEFAULT_BOLD
        background = round(color, dp(c, 14))
        stateListAnimator = null
        setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10))
        setOnClickListener { onClick() }
    }

    fun prefs(c: Context) = c.getSharedPreferences("games", Context.MODE_PRIVATE)

    /** Tizim panellari ostiga kirmaslik uchun. */
    fun insets(v: View) = v.setOnApplyWindowInsetsListener { view, ins ->
        @Suppress("DEPRECATION") view.setPadding(view.paddingLeft, ins.systemWindowInsetTop, view.paddingRight, ins.systemWindowInsetBottom); ins
    }

    fun shake(v: View) {
        v.animate().translationX(18f).setDuration(50).withEndAction {
            v.animate().translationX(-18f).setDuration(50).withEndAction {
                v.animate().translationX(0f).setDuration(50).start()
            }.start()
        }.start()
    }

    fun pop(v: View) {
        v.animate().scaleX(1.12f).scaleY(1.12f).setDuration(90).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
        }.start()
    }

    fun vibrate(a: Activity, ms: Long = 40) {
        try {
            val vib = a.getSystemService(android.os.Vibrator::class.java)
            vib?.vibrate(android.os.VibrationEffect.createOneShot(ms, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }
}
