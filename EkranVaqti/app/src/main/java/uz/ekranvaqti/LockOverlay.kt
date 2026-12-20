package uz.ekranvaqti

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** Limit tugaganda ilova ustidan butun ekranni yopuvchi qulf oynasi. */
class LockOverlay(private val ctx: Context) {
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var root: View? = null
    var shownFor: String? = null
        private set

    fun isShowing() = root != null

    fun show(pkg: String, usedMs: Long, limitMin: Int) {
        if (shownFor == pkg && root != null) return
        hide()
        if (!Ui.hasOverlay(ctx)) return
        shownFor = pkg
        val c = ctx
        val dp = { v: Int -> Ui.dp(c, v) }

        val frame = object : FrameLayout(c) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP) goHome()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        frame.setBackgroundColor(0xF0101425.toInt())

        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(24), dp(28), dp(24))
        }
        col.addView(Ui.text(c, "🔒", 64f).apply { gravity = Gravity.CENTER })
        col.addView(Ui.text(c, "Vaqt tugadi", 26f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8))
        })
        val name = Ui.label(c, pkg)
        col.addView(Ui.text(c,
            "\"$name\" uchun kunlik limit: ${Ui.fmtLimit(limitMin)}\nBugun ishlatildi: ${Ui.fmt(usedMs)}",
            15f, 0xFFC8CCE0.toInt()).apply { gravity = Gravity.CENTER })

        val pw = Ui.passwordField(c, "Parolni kiriting").apply {
            setTextColor(Color.WHITE); setHintTextColor(0xFF8A90A8.toInt())
            gravity = Gravity.CENTER
        }
        col.addView(pw, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })

        val msg = Ui.text(c, "", 14f, 0xFFFF8A80.toInt()).apply { gravity = Gravity.CENTER }
        col.addView(msg)

        val choices = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }

        val unlockBtn = Ui.button(c, "Parol bilan ochish") {
            val wait = Prefs.lockoutRemaining(c)
            if (wait > 0) {
                msg.text = "Ko'p xato urinish. ${wait / 1000 + 1} soniya kuting"
            } else if (Prefs.checkPassword(c, pw.text.toString())) {
                msg.text = ""
                pw.visibility = View.GONE
                choices.visibility = View.VISIBLE
                hideKeyboard(pw)
            } else {
                pw.setText("")
                val w = Prefs.lockoutRemaining(c)
                msg.text = if (w > 0) "Parol noto'g'ri. ${w / 1000 + 1} soniya kuting" else "Parol noto'g'ri"
            }
        }
        col.addView(unlockBtn, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        choices.addView(Ui.text(c, "Qancha vaqtga ochilsin?", 15f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(4))
        })
        val now = { System.currentTimeMillis() }
        listOf(
            "15 daqiqa" to { now() + 15 * 60_000L },
            "30 daqiqa" to { now() + 30 * 60_000L },
            "1 soat" to { now() + 60 * 60_000L },
            "Bugun oxirigacha" to { DayTracker.nextDayStart(DayTracker.todayStart()) },
        ).forEach { (label, until) ->
            choices.addView(Ui.button(c, label, Ui.GREEN) {
                Prefs.setUnlockUntil(c, pkg, until())
                hide()
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
        col.addView(choices, LinearLayout.LayoutParams(-1, -2))

        col.addView(Ui.button(c, "Bosh ekranga qaytish", 0xFF424A66.toInt()) { goHome() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })

        frame.addView(col, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            gravity = Gravity.CENTER
        }
        try {
            wm.addView(frame, lp)
            root = frame
        } catch (e: Exception) {
            shownFor = null
        }
    }

    private fun hideKeyboard(v: View) {
        (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(v.windowToken, 0)
    }

    fun goHome() {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(i) } catch (_: Exception) {}
    }

    fun hide() {
        root?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        root = null
        shownFor = null
    }
}
