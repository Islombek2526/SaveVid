package uz.ekranvaqti

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

/** Birinchi ishga tushganda parol o'rnatish. Parolni tiklash imkoni yo'q. */
class SetupActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = this
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(c, 22), Ui.dp(c, 40), Ui.dp(c, 22), Ui.dp(c, 22))
        }
        col.addView(Ui.text(c, "Parol o'rnatish", 26f, Ui.PRIMARY, true))
        col.addView(Ui.text(c,
            "Bu parol limitdan oshgan ilovani ochish va limitlarni o'zgartirish uchun kerak bo'ladi.",
            15f, Ui.TEXT2).apply { setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 16)) })

        val card = Ui.card(c).apply {
            background = Ui.round(0xFFFFEBEE.toInt(), Ui.dp(c, 12))
        }
        card.addView(Ui.text(c,
            "⚠️ DIQQAT: Parolni tiklab bo'lmaydi! Hech qanday \"parolni unutdim\" tugmasi yo'q. " +
            "Parolni unutsangiz, limit qo'yilgan ilovalarni bugun ochib bo'lmaydi.",
            14f, Ui.RED, true))
        col.addView(card)

        val p1 = Ui.passwordField(c, "Yangi parol (kamida 4 belgi)")
        val p2 = Ui.passwordField(c, "Parolni takrorlang")
        col.addView(p1); col.addView(p2)
        val agree = CheckBox(c).apply {
            text = "Tushundim, parolni tiklab bo'lmaydi"
            setTextColor(Color.BLACK)
        }
        col.addView(agree)
        col.addView(Ui.button(c, "Saqlash") {
            val a = p1.text.toString()
            when {
                a.length < 4 -> toast("Parol kamida 4 belgidan iborat bo'lsin")
                a != p2.text.toString() -> toast("Parollar mos kelmadi")
                !agree.isChecked -> toast("Ogohlantirishni tasdiqlang")
                else -> { Prefs.setPassword(c, a); toast("Parol saqlandi"); finish() }
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(c, 14) })

        setContentView(ScrollView(c).apply { setBackgroundColor(Ui.BG); addView(col) })
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Parol o'rnatmasdan chiqish — ilovani yopish
        finishAffinity()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
