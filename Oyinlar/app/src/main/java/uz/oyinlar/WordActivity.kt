package uz.oyinlar

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class WordActivity : Activity() {
    private lateinit var levels: List<Pair<String, List<String>>>
    private var level = 0
    private val found = LinkedHashSet<String>()
    private val revealed = HashMap<String, Int>()
    private var tiles = listOf<String>()
    private val picked = ArrayList<Int>()

    private lateinit var title: TextView
    private lateinit var hintTv: TextView
    private lateinit var slots: LinearLayout
    private lateinit var input: TextView
    private lateinit var msg: TextView
    private lateinit var tileRow: LinearLayout
    private val p by lazy { Ui.prefs(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        levels = assets.open("levels.txt").bufferedReader().readLines().filter { it.contains('|') }.map {
            val (b, w) = it.split('|'); b to w.split(',')
        }
        if (!p.contains("word_hints")) p.edit().putInt("word_hints", 3).apply()
        level = p.getInt("word_level", 0).coerceIn(0, levels.size - 1)
        p.getString("word_found", "")!!.split(',').filter { it.isNotEmpty() }.forEach { found += it }

        val c = this
        val root = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.BG)
            setPadding(Ui.dp(c, 14), 0, Ui.dp(c, 14), 0)
        }
        Ui.insets(root)
        val top = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 8)) }
        top.addView(Ui.text(c, "←", 26f, bold = true).apply { setPadding(0, 0, Ui.dp(c, 14), 0); setOnClickListener { finish() } })
        title = Ui.text(c, "", 20f, bold = true)
        top.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        hintTv = Ui.text(c, "", 16f, 0xFFFFE082.toInt(), true)
        top.addView(hintTv)
        root.addView(top)

        slots = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(c).apply { addView(slots) }, LinearLayout.LayoutParams(-1, 0, 1f))

        msg = Ui.text(c, "", 15f, Ui.TEXT2).apply { gravity = Gravity.CENTER }
        root.addView(msg, LinearLayout.LayoutParams(-1, -2))
        input = Ui.text(c, "", 30f, bold = true).apply {
            gravity = Gravity.CENTER; minHeight = Ui.dp(c, 54); letterSpacing = 0.15f
        }
        root.addView(input, LinearLayout.LayoutParams(-1, -2))
        tileRow = LinearLayout(c).apply { gravity = Gravity.CENTER }
        root.addView(tileRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(c, 12) })

        val actions = LinearLayout(c)
        fun act(s: String, color: Int, f: () -> Unit) = actions.addView(Ui.button(c, s, color, 14f, f),
            LinearLayout.LayoutParams(0, Ui.dp(c, 52), 1f).apply { setMargins(Ui.dp(c, 3), 0, Ui.dp(c, 3), 0) })
        act("🔀", Ui.CARD) { tiles = tiles.shuffled(); picked.clear(); renderInput() }
        act("⌫", Ui.CARD) { if (picked.isNotEmpty()) picked.removeAt(picked.size - 1); renderInput() }
        act("💡 Yordam", Ui.ORANGE) { hint() }
        act("✔ Tekshir", Ui.GREEN) { check() }
        root.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(c, 14) })
        setContentView(root)
        loadLevel(keepFound = true)
    }

    private fun tok(w: String): List<String> {
        val out = ArrayList<String>(); var i = 0
        while (i < w.length) {
            if ((w[i] == 'o' || w[i] == 'g') && i + 1 < w.length && w[i + 1] == '\'') { out += w.substring(i, i + 2); i += 2 }
            else { out += w[i].toString(); i++ }
        }
        return out
    }

    private val targets get() = levels[level].second

    private fun loadLevel(keepFound: Boolean) {
        if (!keepFound) found.clear()
        found.retainAll(targets.toSet())
        revealed.clear(); picked.clear()
        tiles = tok(levels[level].first).shuffled()
        save()
        render()
    }

    private fun save() {
        p.edit().putInt("word_level", level).putString("word_found", found.joinToString(",")).apply()
    }

    private fun render() {
        title.text = "Daraja ${level + 1}/${levels.size}"
        hintTv.text = "💡 ${p.getInt("word_hints", 0)}"
        val c = this
        slots.removeAllViews()
        val box = Ui.dp(c, 30)
        val sorted = targets.sortedWith(compareBy({ tok(it).size }, { it }))
        var row: LinearLayout? = null
        sorted.forEachIndexed { i, w ->
            if (i % 2 == 0) {
                row = LinearLayout(c).apply { setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 4)) }
                slots.addView(row)
            }
            val wr = LinearLayout(c).apply { gravity = Gravity.CENTER }
            val t = tok(w); val isFound = w in found; val rev = revealed[w] ?: 0
            t.forEachIndexed { j, ch ->
                val show = isFound || j < rev
                wr.addView(Ui.text(c, if (show) ch.uppercase() else "", 15f, if (isFound) Color.WHITE else 0xFFFFE082.toInt(), true).apply {
                    gravity = Gravity.CENTER
                    background = Ui.round(if (isFound) Ui.GREEN else Ui.CARD, Ui.dp(c, 6))
                }, LinearLayout.LayoutParams(box, box).apply { setMargins(Ui.dp(c, 2), 0, Ui.dp(c, 2), 0) })
            }
            row!!.addView(wr, LinearLayout.LayoutParams(0, -2, 1f))
        }
        msg.text = "Topildi: ${found.size}/${targets.size}"
        renderInput()
    }

    private fun renderInput() {
        val c = this
        input.text = picked.joinToString("") { tiles[it] }.uppercase()
        tileRow.removeAllViews()
        val size = minOf(Ui.dp(c, 50), (resources.displayMetrics.widthPixels - Ui.dp(c, 40)) / tiles.size - Ui.dp(c, 6))
        tiles.forEachIndexed { i, ch ->
            val used = i in picked
            tileRow.addView(Ui.text(c, ch.uppercase(), 22f, if (used) 0x55FFFFFF else Color.WHITE, true).apply {
                gravity = Gravity.CENTER
                background = Ui.round(if (used) Ui.CARD else Ui.PURPLE, size / 2)
                setOnClickListener { if (!used) { picked += i; renderInput() } }
            }, LinearLayout.LayoutParams(size, size).apply { setMargins(Ui.dp(c, 3), 0, Ui.dp(c, 3), 0) })
        }
    }

    private fun check() {
        val w = picked.joinToString("") { tiles[it] }
        if (w.isEmpty()) return
        picked.clear()
        when {
            w in found -> { msg.text = "\"$w\" allaqachon topilgan"; renderInput() }
            w in targets -> {
                found += w; save(); render()
                msg.text = "✅ Barakalla! \"$w\"  ·  Topildi: ${found.size}/${targets.size}"
                Ui.pop(input)
                if (found.size == targets.size) levelDone()
            }
            else -> {
                renderInput()
                msg.text = "❌ \"$w\" — bunday so'z ro'yxatda yo'q"
                Ui.shake(tileRow); Ui.vibrate(this, 60)
            }
        }
    }

    private fun hint() {
        val n = p.getInt("word_hints", 0)
        if (n <= 0) { msg.text = "Yordam qolmadi. Har bir darajani tugatsangiz +1 yordam beriladi"; return }
        val w = targets.filter { it !in found }.minByOrNull { tok(it).size - (revealed[it] ?: 0) } ?: return
        val r = (revealed[w] ?: 0) + 1
        if (r >= tok(w).size) { found += w; save() } else revealed[w] = r
        p.edit().putInt("word_hints", n - 1).apply()
        render()
        if (found.size == targets.size) levelDone()
    }

    private fun levelDone() {
        p.edit().putInt("word_hints", p.getInt("word_hints", 0) + 1).apply()
        val last = level == levels.size - 1
        AlertDialog.Builder(this)
            .setTitle("🎉 Daraja ${level + 1} tugadi!")
            .setMessage(if (last) "Siz barcha darajalarni tugatdingiz! Zo'r! O'yin boshidan boshlanadi." else "Barcha so'zlarni topdingiz. +1 💡 yordam.")
            .setCancelable(false)
            .setPositiveButton("Keyingi daraja") { _, _ ->
                level = if (last) 0 else level + 1
                loadLevel(keepFound = false)
            }
            .show()
    }
}
