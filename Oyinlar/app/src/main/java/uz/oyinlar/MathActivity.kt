package uz.oyinlar

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.random.Random

class MathActivity : Activity() {
    private lateinit var root: LinearLayout
    private val h = Handler(Looper.getMainLooper())
    private var level = 0
    private var score = 0
    private var streak = 0
    private var solved = 0
    private var endAt = 0L
    private var answer = 0
    private var running = false
    private lateinit var timeTv: TextView
    private lateinit var scoreTv: TextView
    private lateinit var qTv: TextView
    private lateinit var streakTv: TextView
    private val btns = ArrayList<Button>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.BG)
            setPadding(Ui.dp(this@MathActivity, 18), 0, Ui.dp(this@MathActivity, 18), 0)
        }
        Ui.insets(root)
        setContentView(root)
        menu()
    }

    override fun onPause() { super.onPause(); if (running) { running = false; h.removeCallbacksAndMessages(null); menu() } }

    private fun menu() {
        val c = this
        root.removeAllViews()
        root.gravity = Gravity.CENTER
        root.addView(Ui.text(c, "➕ Matematik poyga", 28f, bold = true).apply { gravity = Gravity.CENTER })
        root.addView(Ui.text(c, "60 soniya. To'g'ri javob +1 ball (ketma-ket javoblar uchun bonus).\nXato javob: −3 soniya.", 14f, Ui.TEXT2).apply {
            gravity = Gravity.CENTER; setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 24))
        })
        val p = Ui.prefs(c)
        listOf("😊 Oson  (+  −, 20 gacha)", "🤔 O'rta  (+  −  ×)", "🔥 Qiyin  (+  −  ×  ÷)").forEachIndexed { i, s ->
            root.addView(Ui.button(c, "$s\nRekord: ${p.getInt("math_best_$i", 0)}", listOf(Ui.GREEN, Ui.BLUE, Ui.RED)[i]) {
                level = i; start()
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(c, 12) })
        }
        root.addView(Ui.button(c, "← Orqaga", Ui.CARD) { finish() }, LinearLayout.LayoutParams(-1, -2))
    }

    private fun start() {
        val c = this
        score = 0; streak = 0; solved = 0
        root.removeAllViews()
        root.gravity = Gravity.TOP
        val top = LinearLayout(c).apply { setPadding(0, Ui.dp(c, 16), 0, 0) }
        timeTv = Ui.text(c, "", 22f, bold = true)
        scoreTv = Ui.text(c, "", 22f, 0xFFFFE082.toInt(), true).apply { gravity = Gravity.END }
        top.addView(timeTv, LinearLayout.LayoutParams(0, -2, 1f)); top.addView(scoreTv, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(top)
        streakTv = Ui.text(c, "", 15f, Ui.ORANGE, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(c, 30), 0, 0) }
        root.addView(streakTv, LinearLayout.LayoutParams(-1, -2))
        qTv = Ui.text(c, "", 48f, bold = true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 40)) }
        root.addView(qTv, LinearLayout.LayoutParams(-1, -2))
        val grid = GridLayout(c).apply { columnCount = 2 }
        btns.clear()
        repeat(4) {
            val b = Ui.button(c, "", Ui.CARD, 28f) {}
            b.setOnClickListener { pick(b) }
            btns += b
            grid.addView(b, GridLayout.LayoutParams(GridLayout.spec(it / 2, 1f), GridLayout.spec(it % 2, 1f)).apply {
                width = 0; height = Ui.dp(c, 90); setMargins(Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 6))
            })
        }
        root.addView(grid, LinearLayout.LayoutParams(-1, -2))
        endAt = System.currentTimeMillis() + 60_000
        running = true
        next()
        tick()
    }

    private fun tick() {
        if (!running) return
        val left = endAt - System.currentTimeMillis()
        if (left <= 0) { finishGame(); return }
        timeTv.text = "⏱ ${left / 1000 + 1}"
        timeTv.setTextColor(if (left < 10_000) Ui.RED else 0xFFFFFFFF.toInt())
        scoreTv.text = "⭐ $score"
        h.postDelayed({ tick() }, 100)
    }

    private fun next() {
        val r = Random
        var a: Int; var b: Int; val op: Char
        val ops = when (level) { 0 -> "+-"; 1 -> "+-×"; else -> "+-×÷" }
        op = ops[r.nextInt(ops.length)]
        val big = level == 0 && solved > 8 || level > 0
        when (op) {
            '+' -> { val m = if (level == 0) (if (big) 20 else 10) else if (level == 1) 50 else 100; a = r.nextInt(1, m); b = r.nextInt(1, m); answer = a + b }
            '-' -> { val m = if (level == 0) 20 else if (level == 1) 60 else 120; a = r.nextInt(2, m); b = r.nextInt(1, a); answer = a - b }
            '×' -> { val m = if (level == 1) 10 else 13; a = r.nextInt(2, m); b = r.nextInt(2, m); answer = a * b }
            else -> { b = r.nextInt(2, 11); answer = r.nextInt(2, 13); a = b * answer }
        }
        qTv.text = "$a $op $b = ?"
        val opts = mutableSetOf(answer)
        while (opts.size < 4) {
            val d = r.nextInt(1, maxOf(4, answer / 5 + 3)) * (if (r.nextBoolean()) 1 else -1)
            val v = answer + d
            if (v >= 0) opts += v
        }
        opts.shuffled().forEachIndexed { i, v -> btns[i].text = v.toString(); btns[i].background = Ui.round(Ui.CARD, Ui.dp(this, 14)) }
    }

    private fun pick(b: Button) {
        if (!running) return
        if (b.text.toString().toInt() == answer) {
            streak++; solved++
            score += 1 + streak / 5
            b.background = Ui.round(Ui.GREEN, Ui.dp(this, 14))
            Ui.pop(qTv)
            streakTv.text = if (streak >= 3) "🔥 Ketma-ket: $streak" + (if (streak >= 5) "  (+${streak / 5} bonus)" else "") else ""
            h.postDelayed({ if (running) next() }, 150)
        } else {
            streak = 0; streakTv.text = "−3 soniya"
            endAt -= 3000
            b.background = Ui.round(Ui.RED, Ui.dp(this, 14))
            Ui.shake(qTv); Ui.vibrate(this, 80)
        }
        scoreTv.text = "⭐ $score"
    }

    private fun finishGame() {
        running = false
        val c = this
        val p = Ui.prefs(c)
        val key = "math_best_$level"
        val record = score > p.getInt(key, 0)
        if (record) p.edit().putInt(key, score).apply()
        root.removeAllViews()
        root.gravity = Gravity.CENTER
        root.addView(Ui.text(c, if (record) "🏆 Yangi rekord!" else "⏰ Vaqt tugadi", 28f, bold = true).apply { gravity = Gravity.CENTER })
        root.addView(Ui.text(c, "$score", 72f, 0xFFFFE082.toInt(), true).apply { gravity = Gravity.CENTER })
        root.addView(Ui.text(c, "ball  ·  $solved ta to'g'ri javob\nRekord: ${p.getInt(key, 0)}", 16f, Ui.TEXT2).apply {
            gravity = Gravity.CENTER; setPadding(0, 0, 0, Ui.dp(c, 30))
        })
        root.addView(Ui.button(c, "🔁 Yana o'ynash", Ui.GREEN) { start() }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(c, 12) })
        root.addView(Ui.button(c, "Darajani tanlash", Ui.CARD) { menu() }, LinearLayout.LayoutParams(-1, -2))
    }

    override fun onDestroy() { running = false; h.removeCallbacksAndMessages(null); super.onDestroy() }
}
