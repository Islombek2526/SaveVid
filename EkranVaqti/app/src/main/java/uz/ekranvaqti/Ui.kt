package uz.ekranvaqti

import android.app.Activity
import android.app.AlertDialog
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

object Ui {
    const val PRIMARY = 0xFF3949AB.toInt()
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

    fun fmt(ms: Long): String {
        val totalMin = ms / 60_000
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h > 0 && m > 0 -> "$h soat $m daq"
            h > 0 -> "$h soat"
            m > 0 -> "$m daq"
            else -> "${ms / 1000} son"
        }
    }

    fun fmtLimit(min: Int): String = fmt(min * 60_000L)

    // -------- Ilova nomi va belgisi (kesh bilan) --------
    private val labelCache = HashMap<String, String>()
    fun label(c: Context, pkg: String): String = labelCache.getOrPut(pkg) {
        try {
            val pm = c.packageManager
            pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
        } catch (e: PackageManager.NameNotFoundException) { pkg }
    }

    fun icon(c: Context, pkg: String): Drawable? = try {
        c.packageManager.getApplicationIcon(pkg)
    } catch (e: Exception) { null }

    // -------- Ruxsatlar --------
    fun hasUsageAccess(c: Context): Boolean {
        val ops = c.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        else @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasOverlay(c: Context) = Settings.canDrawOverlays(c)

    // -------- Parol so'rash oynasi --------
    fun passwordField(c: Context, hint: String) = EditText(c).apply {
        this.hint = hint
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        isSingleLine = true
    }

    fun askPassword(a: Activity, title: String, onOk: () -> Unit) {
        val wait = Prefs.lockoutRemaining(a)
        if (wait > 0) {
            Toast.makeText(a, "Ko'p xato urinish. ${wait / 1000 + 1} soniyadan keyin qayta urining", Toast.LENGTH_LONG).show()
            return
        }
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(a, 20), dp(a, 8), dp(a, 20), 0)
        }
        val pw = passwordField(a, "Parol")
        box.addView(pw)
        AlertDialog.Builder(a)
            .setTitle(title)
            .setView(box)
            .setPositiveButton("OK") { _, _ ->
                if (Prefs.checkPassword(a, pw.text.toString())) onOk()
                else Toast.makeText(a, "Parol noto'g'ri", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Bekor qilish", null)
            .show()
    }

    fun header(c: Context, s: String) = text(c, s, 13f, TEXT2, true).apply {
        setPadding(dp(c, 4), dp(c, 8), 0, dp(c, 6))
        gravity = Gravity.START
    }
}
