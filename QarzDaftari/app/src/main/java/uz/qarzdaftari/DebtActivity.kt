package uz.qarzdaftari

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView

class DebtActivity : Activity() {
    private lateinit var content: LinearLayout
    private val db by lazy { Db(this) }
    private var id = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        id = intent.getLongExtra("id", 0)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@DebtActivity, 12), Ui.dp(this@DebtActivity, 8), Ui.dp(this@DebtActivity, 12), Ui.dp(this@DebtActivity, 20))
        }
        val sv = ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(content) }
        sv.setOnApplyWindowInsetsListener { v, ins ->
            @Suppress("DEPRECATION") v.setPadding(0, ins.systemWindowInsetTop, 0, ins.systemWindowInsetBottom); ins
        }
        setContentView(sv)
    }

    override fun onResume() { super.onResume(); render() }

    private fun render() {
        val c = this
        val d = db.get(id) ?: run { finish(); return }
        content.removeAllViews()

        val back = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, Ui.dp(c, 8)) }
        back.addView(Ui.text(c, "←", 26f, Ui.PRIMARY, true).apply {
            setPadding(Ui.dp(c, 6), 0, Ui.dp(c, 14), 0); setOnClickListener { finish() }
        })
        back.addView(Ui.text(c, d.name, 22f, Color.BLACK, true))
        content.addView(back)

        val head = Ui.card(c)
        head.addView(Ui.text(c, if (d.type == 0) "📥 Men qarz berganman — menga qaytarishi kerak" else "📤 Men qarz olganman — men qaytarishim kerak", 13f, Ui.TEXT2))
        head.addView(Ui.text(c, if (d.closed) "✅ To'liq qaytarilgan" else "Qoldiq: ${Ui.money(d.remaining, d.currency)}",
            24f, if (d.closed) Ui.GREEN else if (d.type == 0) Ui.GREEN else Ui.RED, true).apply { setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 4)) })
        head.addView(Ui.text(c, "Jami qarz: ${Ui.money(d.amount, d.currency)}\nQaytarilgan: ${Ui.money(d.paid, d.currency)}", 14f, Color.BLACK))
        head.addView(Ui.bar(c, d.paid / d.amount.toFloat(), Ui.PRIMARY))
        val info = StringBuilder("\nBerilgan sana: ${Ui.date(d.created)}")
        info.append("\nQaytarish muddati: ").append(if (d.due > 0) Ui.date(d.due) else "belgilanmagan")
        if (d.phone.isNotEmpty()) info.append("\nTelefon: ${d.phone}")
        if (d.note.isNotEmpty()) info.append("\nIzoh: ${d.note}")
        head.addView(Ui.text(c, info.toString(), 14f, Ui.TEXT2))
        content.addView(head)

        fun btn(t: String, color: Int = Ui.PRIMARY, f: () -> Unit) =
            content.addView(Ui.button(c, t, color, f), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(c, 8) })

        if (!d.closed) {
            btn("💵 To'lov qo'shish (qisman)") { addPayment(d) }
            btn("✅ To'liq qaytarildi", Ui.GREEN) {
                confirm("Qolgan ${Ui.money(d.remaining, d.currency)} qaytarildi deb belgilansinmi?") {
                    db.addPayment(d.id, d.remaining, System.currentTimeMillis(), "To'liq yopildi"); render()
                }
            }
        }
        if (d.phone.isNotEmpty()) {
            val row = LinearLayout(c)
            row.addView(Ui.button(c, "📞 Qo'ng'iroq") {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${d.phone}")))
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(c, 8) })
            if (!d.closed && d.type == 0) row.addView(Ui.button(c, "✉️ SMS eslatma") { sms(d) }, LinearLayout.LayoutParams(0, -2, 1f))
            content.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(c, 8) })
        }

        val payments = db.payments(d.id)
        content.addView(Ui.header(c, if (payments.isEmpty()) "TO'LOVLAR: hali yo'q" else "TO'LOVLAR TARIXI (o'chirish uchun bosib turing)"))
        for (p in payments) {
            val card = Ui.card(c)
            val r = LinearLayout(c)
            r.addView(Ui.text(c, Ui.date(p.date) + if (p.note.isNotEmpty()) "  · ${p.note}" else "", 14f, Ui.TEXT2),
                LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(Ui.text(c, "+" + Ui.money(p.amount, d.currency), 15f, Ui.GREEN, true))
            card.addView(r)
            card.setOnLongClickListener {
                confirm("Bu to'lov o'chirilsinmi?") { db.deletePayment(p); render() }; true
            }
            content.addView(card)
        }

        content.addView(Ui.header(c, "BOSHQA"))
        btn("✏️ Tahrirlash", 0xFF546E7A.toInt()) { EditDialog.show(this, d, d.type) { render() } }
        if (d.closed) btn("↩️ Qayta ochish", 0xFF546E7A.toInt()) { db.setClosed(d.id, false); render() }
        btn("🗑 O'chirish", Ui.RED) { confirm("\"${d.name}\" qarzi butunlay o'chirilsinmi?") { db.delete(d.id); finish() } }
    }

    private fun addPayment(d: Debt) {
        val c = this
        val box = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(c, 20), Ui.dp(c, 6), Ui.dp(c, 20), 0) }
        val sum = Ui.field(c, "Summa (qoldiq: ${Ui.money(d.remaining, d.currency)})", InputType.TYPE_CLASS_NUMBER)
        val note = Ui.field(c, "Izoh (ixtiyoriy)")
        var date = Ui.dayStart()
        val dateBtn = Button(c).apply { isAllCaps = false; text = "Sana: ${Ui.date(date)}" }
        dateBtn.setOnClickListener { EditDialog.pickDate(c, date) { date = it; dateBtn.text = "Sana: ${Ui.date(it)}" } }
        box.addView(sum); box.addView(dateBtn); box.addView(note)
        AlertDialog.Builder(c).setTitle("To'lov qo'shish").setView(box)
            .setPositiveButton("Saqlash") { _, _ ->
                val v = sum.text.toString().toLongOrNull() ?: 0
                if (v <= 0) Ui.toast(c, "Summani kiriting")
                else {
                    if (v > d.remaining) Ui.toast(c, "Diqqat: summa qoldiqdan ko'p")
                    db.addPayment(d.id, v, date, note.text.toString().trim()); render()
                }
            }
            .setNegativeButton("Bekor qilish", null).show()
    }

    private fun sms(d: Debt) {
        val text = "Assalomu alaykum, ${d.name}! Sizda ${Ui.money(d.remaining, d.currency)} qarz qolganini eslatib o'tmoqchi edim." +
            (if (d.due > 0) " Qaytarish muddati: ${Ui.date(d.due)}." else "") + " Rahmat!"
        startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${d.phone}")).putExtra("sms_body", text))
    }

    private fun confirm(msg: String, f: () -> Unit) {
        AlertDialog.Builder(this).setMessage(msg).setPositiveButton("Ha") { _, _ -> f() }.setNegativeButton("Yo'q", null).show()
    }
}
