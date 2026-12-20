package uz.oyinlar

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView

class MemoryActivity : Activity() {
    private lateinit var root: LinearLayout
    private val h = Handler(Looper.getMainLooper())
    private val emojis = listOf("🍎", "🍉", "🍇", "🍒", "🥕", "🌻", "🐱", "🐶", "🦊", "🐢", "🚗", "⚽", "🎈", "⭐", "🌙", "🎁", "🐟", "🦋")
    private var level = 0
    private var moves = 0
    private var found = 0
    private var pairs = 0
    private var first: Int = -1
    private var busy = false
    private var startTime = 0L
    private lateinit var cards: List<String>
    private val views = ArrayList<TextView>()
    private val open = HashSet<Int>()
    private lateinit var info: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.BG)
            setPadding(Ui.dp(this@MemoryActivity, 14), 0, Ui.dp(this@MemoryActivity, 14), 0)
        }
        Ui.insets(root)
        setContentView(root)
        menu()
    }

    private val sizes = listOf(Triple("😊 Oson", 3, 4), Triple("🤔 O'rta", 4, 4), Triple("🔥 Qiyin", 4, 5), Triple("💀 Usta", 5, 6))

    private fun menu() {
        val c = this
        root.removeAllViews(); root.gravity = Gravity.CENTER
        root.addView(Ui.text(c, "🧠 Xotira o'yini", 28f, bold = true).apply { gravity = Gravity.CENTER })
        root.addView(Ui.text(c, "Kartalarni ochib, bir xil juftlarni toping.\nQancha kam yurish — shuncha yaxshi!", 14f, Ui.TEXT2).apply {
            gravity = Gravity.CENTER; setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 24))
        })
        val p = Ui.prefs(c)
        sizes.forEachIndexed { i, (name, cols, rows) ->
            val best = p.getInt("mem_best_$i", 0)
            root.addView(Ui.button(c, "$name  ($cols×$rows)\nEng kam yurish: ${if (best == 0) "—" else best}",
                listOf(Ui.GREEN, Ui.BLUE, Ui.ORANGE, Ui.RED)[i]) { level = i; start() },
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(c, 12) })
        }
        root.addView(Ui.button(c, "← Orqaga", Ui.CARD) { finish() }, LinearLayout.LayoutParams(-1, -2))
    }

    private fun start() {
        val c = this
        val (_, cols, rows) = sizes[level]
        pairs = cols * rows / 2
        cards = (emojis.shuffled().take(pairs) * 2).shuffled()
        moves = 0; found = 0; first = -1; busy = false; open.clear(); views.clear()
        startTime = System.currentTimeMillis()
        root.removeAllViews(); root.gravity = Gravity.TOP
        info = Ui.text(c, "", 18f, bold = true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(c, 18), 0, Ui.dp(c, 14)) }
        root.addView(info, LinearLayout.LayoutParams(-1, -2))
        val grid = GridLayout(c).apply { columnCount = cols; rowCount = rows }
        val cardSize = (resources.displayMetrics.widthPixels - Ui.dp(c, 28)) / cols - Ui.dp(c, 8)
        val maxH = (resources.displayMetrics.heightPixels - Ui.dp(c, 200)) / rows - Ui.dp(c, 8)
        val size = minOf(cardSize, maxH)
        cards.forEachIndexed { i, _ ->
            val tv = Ui.text(c, "", size / resources.displayMetrics.scaledDensity * 0.45f).apply {
                gravity = Gravity.CENTER
                background = Ui.round(Ui.PURPLE, Ui.dp(c, 12))
                setOnClickListener { tap(i) }
            }
            views += tv
            grid.addView(tv, GridLayout.LayoutParams().apply {
                width = size; height = size; setMargins(Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4))
            })
        }
        root.addView(grid, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
        root.addView(Ui.button(c, "Yangidan boshlash", Ui.CARD) { start() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(c, 16) })
        updInfo()
    }

    private operator fun <T> List<T>.times(n: Int): List<T> = (1..n).flatMap { this }

    private fun updInfo() { info.text = "Yurishlar: $moves   ·   Topildi: $found/$pairs" }

    private fun flip(i: Int, show: Boolean) {
        val v = views[i]
        v.animate().scaleX(0f).setDuration(110).withEndAction {
            v.text = if (show) cards[i] else ""
            v.background = Ui.round(if (show) 0xFFF5F5FA.toInt() else Ui.PURPLE, Ui.dp(this, 12))
            v.animate().scaleX(1f).setDuration(110).start()
        }.start()
    }

    private fun tap(i: Int) {
        if (busy || i in open || i == first) return
        flip(i, true)
        if (first < 0) { first = i; return }
        moves++
        val a = first; first = -1
        if (cards[a] == cards[i]) {
            open += a; open += i; found++
            h.postDelayed({ views[a].alpha = 0.55f; views[i].alpha = 0.55f; Ui.pop(views[a]); Ui.pop(views[i]) }, 250)
            updInfo()
            if (found == pairs) h.postDelayed({ win() }, 600)
        } else {
            busy = true
            updInfo()
            h.postDelayed({ flip(a, false); flip(i, false); busy = false }, 750)
        }
    }

    private fun win() {
        val c = this
        val secs = (System.currentTimeMillis() - startTime) / 1000
        val p = Ui.prefs(c)
        val key = "mem_best_$level"
        val best = p.getInt(key, 0)
        val record = best == 0 || moves < best
        if (record) p.edit().putInt(key, moves).apply()
        root.removeAllViews(); root.gravity = Gravity.CENTER
        root.addView(Ui.text(c, if (record) "🏆 Yangi rekord!" else "🎉 Barakalla!", 28f, bold = true).apply { gravity = Gravity.CENTER })
        root.addView(Ui.text(c, "$moves ta yurish  ·  ${secs / 60}:${"%02d".format(secs % 60)}\nEng kam yurish: ${p.getInt(key, 0)}", 18f, Ui.TEXT2).apply {
            gravity = Gravity.CENTER; setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 30))
        })
        root.addView(Ui.button(c, "🔁 Yana o'ynash", Ui.GREEN) { start() }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(c, 12) })
        root.addView(Ui.button(c, "Darajani tanlash", Ui.CARD) { menu() }, LinearLayout.LayoutParams(-1, -2))
    }

    override fun onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy() }
}
