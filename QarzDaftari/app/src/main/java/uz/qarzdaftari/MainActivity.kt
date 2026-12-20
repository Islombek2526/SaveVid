package uz.qarzdaftari

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var summary: LinearLayout
    private lateinit var list: LinearLayout
    private lateinit var search: EditText
    private lateinit var tabs: List<TextView>
    private var tab = 0 // 0 = menga qarzdorlar, 1 = men qarzdorman, 2 = yopilganlar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = this
        val root = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.BG) }
        root.setOnApplyWindowInsetsListener { v, ins ->
            @Suppress("DEPRECATION") v.setPadding(0, ins.systemWindowInsetTop, 0, ins.systemWindowInsetBottom); ins
        }
        val top = LinearLayout(c).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(c, 18), Ui.dp(c, 12), Ui.dp(c, 12), Ui.dp(c, 4))
        }
        top.addView(Ui.text(c, "Qarz Daftari", 24f, Ui.PRIMARY, true), LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(Ui.text(c, "Ulashish", 14f, Ui.PRIMARY, true).apply {
            setPadding(Ui.dp(c, 10), Ui.dp(c, 8), Ui.dp(c, 10), Ui.dp(c, 8)); setOnClickListener { share() }
        })
        root.addView(top)

        summary = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), 0) }
        root.addView(summary)

        val tabBar = LinearLayout(c).apply { setPadding(Ui.dp(c, 12), Ui.dp(c, 2), Ui.dp(c, 12), Ui.dp(c, 6)) }
        tabs = listOf("Menga qarzdor", "Men qarzdorman", "Yopilgan").mapIndexed { i, s ->
            Ui.text(c, s, 13f, Color.BLACK, true).apply {
                gravity = Gravity.CENTER; setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 10))
                setOnClickListener { tab = i; render() }
            }.also { tabBar.addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(c, 5) }) }
        }
        root.addView(tabBar)

        search = Ui.field(c, "🔍 Ism bo'yicha qidirish").apply {
            background = Ui.round(Color.WHITE, Ui.dp(c, 10))
            setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 10))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) = renderList()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
            })
        }
        root.addView(search, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = Ui.dp(c, 12); rightMargin = Ui.dp(c, 12); bottomMargin = Ui.dp(c, 8)
        })

        list = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), Ui.dp(c, 12)) }
        root.addView(ScrollView(c).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))

        root.addView(Ui.button(c, "+  Yangi qarz qo'shish") {
            EditDialog.show(this, null, if (tab == 1) 1 else 0) { render() }
        }, LinearLayout.LayoutParams(-1, Ui.dp(c, 54)).apply {
            setMargins(Ui.dp(c, 12), Ui.dp(c, 4), Ui.dp(c, 12), Ui.dp(c, 12))
        })
        setContentView(root)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        Reminder.schedule(this)
    }

    override fun onResume() { super.onResume(); render() }

    private fun totals(debts: List<Debt>): String {
        val byCur = debts.groupBy { it.currency }.mapValues { e -> e.value.sumOf { it.remaining } }.filterValues { it > 0 }
        if (byCur.isEmpty()) return "0 so'm"
        return byCur.entries.sortedBy { it.key != "UZS" }.joinToString("\n") { Ui.money(it.value, it.key) }
    }

    private fun render() {
        val c = this
        tabs.forEachIndexed { i, t ->
            t.setTextColor(if (i == tab) Color.WHITE else Ui.PRIMARY)
            t.background = Ui.round(if (i == tab) Ui.PRIMARY else Color.WHITE, Ui.dp(c, 10))
        }
        val all = Db(c).all()
        val open = all.filter { !it.closed }
        summary.removeAllViews()
        val row = LinearLayout(c)
        fun box(title: String, value: String, color: Int) = Ui.card(c).apply {
            addView(Ui.text(c, title, 12f, Ui.TEXT2))
            addView(Ui.text(c, value, 17f, color, true))
        }
        row.addView(box("📥 Menga qaytarishadi", totals(open.filter { it.type == 0 }), Ui.GREEN),
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(c, 8) })
        row.addView(box("📤 Men qaytaraman", totals(open.filter { it.type == 1 }), Ui.RED),
            LinearLayout.LayoutParams(0, -2, 1f))
        summary.addView(row)
        renderList()
    }

    private fun renderList() {
        val c = this
        list.removeAllViews()
        val q = search.text.toString().trim().lowercase()
        val today = Ui.dayStart()
        val items = Db(c).all().filter {
            when (tab) { 0 -> !it.closed && it.type == 0; 1 -> !it.closed && it.type == 1; else -> it.closed }
        }.filter { q.isEmpty() || it.name.lowercase().contains(q) }
            .sortedWith(compareBy<Debt> { if (tab == 2 || it.due == 0L) Long.MAX_VALUE else it.due })

        if (items.isEmpty()) {
            list.addView(Ui.text(c, when {
                q.isNotEmpty() -> "Hech narsa topilmadi"
                tab == 2 -> "Yopilgan qarzlar yo'q"
                else -> "Ro'yxat bo'sh.\nPastdagi tugma orqali qarz qo'shing."
            }, 15f, Ui.TEXT2).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(c, 40), 0, 0) })
            return
        }
        for (d in items) {
            val card = Ui.card(c)
            val r1 = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL }
            r1.addView(Ui.text(c, d.name, 16f, Color.BLACK, true), LinearLayout.LayoutParams(0, -2, 1f))
            val color = if (d.closed) Ui.TEXT2 else if (d.type == 0) Ui.GREEN else Ui.RED
            r1.addView(Ui.text(c, Ui.money(if (d.closed) d.amount else d.remaining, d.currency), 16f, color, true))
            card.addView(r1)
            val info = StringBuilder("Sana: ${Ui.date(d.created)}")
            if (d.paid > 0 && !d.closed) info.append(" · Jami: ${Ui.money(d.amount, d.currency)}")
            card.addView(Ui.text(c, info.toString(), 13f, Ui.TEXT2))
            if (!d.closed && d.due > 0) {
                val days = ((d.due - today) / 86_400_000L).toInt()
                val (txt, col) = when {
                    days < 0 -> "⚠️ Muddati o'tgan: ${-days} kun (${Ui.date(d.due)})" to Ui.RED
                    days == 0 -> "⏰ Muddat: BUGUN" to Ui.ORANGE
                    else -> "Muddat: ${Ui.date(d.due)} ($days kun qoldi)" to Ui.TEXT2
                }
                card.addView(Ui.text(c, txt, 13f, col, days <= 0))
            }
            if (!d.closed && d.paid > 0) card.addView(Ui.bar(c, d.paid / d.amount.toFloat(), Ui.PRIMARY))
            if (d.closed) card.addView(Ui.text(c, "✅ To'liq qaytarilgan", 13f, Ui.GREEN))
            card.setOnClickListener { startActivity(Intent(c, DebtActivity::class.java).putExtra("id", d.id)) }
            list.addView(card)
        }
    }

    private fun share() {
        val open = Db(this).all().filter { !it.closed }
        val sb = StringBuilder("QARZ DAFTARI — ${Ui.date(System.currentTimeMillis())}\n")
        for ((t, title) in listOf(0 to "\n📥 Menga qaytarishlari kerak:", 1 to "\n📤 Men qaytarishim kerak:")) {
            val l = open.filter { it.type == t }
            if (l.isEmpty()) continue
            sb.append(title).append('\n')
            l.forEach {
                sb.append("• ${it.name}: ${Ui.money(it.remaining, it.currency)}")
                if (it.due > 0) sb.append(" (muddat ${Ui.date(it.due)})")
                sb.append('\n')
            }
            sb.append("Jami: ").append(totals(l).replace("\n", ", ")).append('\n')
        }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, sb.toString()), "Ulashish"))
    }
}
