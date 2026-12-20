package uz.oyinlar

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView

class MainActivity : Activity() {
    private lateinit var col: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 16), 0, Ui.dp(this@MainActivity, 16), 0)
        }
        val sv = ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(col) }
        Ui.insets(sv)
        setContentView(sv)
    }

    override fun onResume() {
        super.onResume()
        val c = this
        val p = Ui.prefs(c)
        col.removeAllViews()
        col.addView(Ui.text(c, "🎮 O'yinlar", 30f, bold = true).apply { setPadding(Ui.dp(c, 4), Ui.dp(c, 20), 0, Ui.dp(c, 4)) })
        col.addView(Ui.text(c, "O'ynang, o'ylang, rekord qo'ying!", 15f, Ui.TEXT2).apply { setPadding(Ui.dp(c, 4), 0, 0, Ui.dp(c, 16)) })

        fun game(emoji: String, title: String, desc: String, best: String, color: Int, cls: Class<*>) {
            val card = LinearLayout(c).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = Ui.round(color, Ui.dp(c, 20))
                setPadding(Ui.dp(c, 18), Ui.dp(c, 18), Ui.dp(c, 18), Ui.dp(c, 18))
                setOnClickListener { startActivity(Intent(c, cls)) }
            }
            card.addView(Ui.text(c, emoji, 42f), LinearLayout.LayoutParams(-2, -2).apply { marginEnd = Ui.dp(c, 16) })
            val t = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
            t.addView(Ui.text(c, title, 20f, bold = true))
            t.addView(Ui.text(c, desc, 13f, 0xDDFFFFFF.toInt()))
            t.addView(Ui.text(c, best, 13f, 0xFFFFE082.toInt(), true).apply { setPadding(0, Ui.dp(c, 4), 0, 0) })
            card.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
            col.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(c, 14) })
        }
        game("🏃", "Yugur!", "3 yo'lakli cheksiz yugurish: sakra, egil, tanga yig'", "🏆 Rekord: ${p.getInt("run_best", 0)}  ·  🪙 ${p.getInt("run_coins", 0)}", 0xFFE65100.toInt(), RunnerActivity::class.java)
        game("➕", "Matematik poyga", "60 soniyada iloji boricha ko'p misol yeching", "🏆 Rekord: ${maxOf(p.getInt("math_best_0", 0), p.getInt("math_best_1", 0), p.getInt("math_best_2", 0))}", 0xFF1E88E5.toInt(), MathActivity::class.java)
        game("🔤", "So'z topish", "Harflardan o'zbekcha so'zlar tuzing", "📈 Daraja: ${p.getInt("word_level", 0) + 1}", 0xFF43A047.toInt(), WordActivity::class.java)
        game("🧠", "Xotira o'yini", "Bir xil juft kartalarni toping", "🏆 Eng kam yurish: ${p.getInt("mem_best_1", 0).let { if (it == 0) "—" else it.toString() }}", 0xFF8E24AA.toInt(), MemoryActivity::class.java)
    }
}
