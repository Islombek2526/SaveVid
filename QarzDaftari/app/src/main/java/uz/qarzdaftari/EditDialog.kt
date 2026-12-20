package uz.qarzdaftari

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.graphics.Color
import android.text.InputType
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import java.util.Calendar

object EditDialog {
    fun pickDate(a: Activity, initial: Long, onPick: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply { timeInMillis = if (initial > 0) initial else System.currentTimeMillis() }
        DatePickerDialog(a, { _, y, m, d ->
            val r = Calendar.getInstance(); r.set(y, m, d, 12, 0, 0); onPick(Ui.dayStart(r.timeInMillis))
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun radios(a: Activity, labels: List<String>, checked: Int): RadioGroup = RadioGroup(a).apply {
        orientation = RadioGroup.VERTICAL
        labels.forEachIndexed { i, s ->
            addView(RadioButton(a).apply { id = 1000 + i; text = s; setTextColor(Color.BLACK); textSize = 15f })
        }
        check(1000 + checked)
    }

    /** Yangi qarz qo'shish yoki mavjudini tahrirlash. */
    fun show(a: Activity, debt: Debt?, defaultType: Int, onSaved: (Long) -> Unit) {
        val db = Db(a)
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(a, 20), Ui.dp(a, 6), Ui.dp(a, 20), 0)
        }
        val type = radios(a, listOf("Men qarz berdim (menga qaytarishadi)", "Men qarz oldim (men qaytaraman)"),
            debt?.type ?: defaultType)
        box.addView(type)
        val name = Ui.field(a, "Ism (masalan: Akmal aka)").apply { setText(debt?.name ?: "") }
        val phone = Ui.field(a, "Telefon (ixtiyoriy)", InputType.TYPE_CLASS_PHONE).apply { setText(debt?.phone ?: "") }
        val amount = Ui.field(a, "Summa", InputType.TYPE_CLASS_NUMBER).apply {
            setText(debt?.amount?.toString() ?: "")
        }
        box.addView(name); box.addView(phone); box.addView(amount)
        val cur = radios(a, listOf("so'm", "dollar ($)"), if (debt?.currency == "USD") 1 else 0).apply {
            orientation = RadioGroup.HORIZONTAL
        }
        box.addView(cur)

        var created = debt?.created ?: Ui.dayStart()
        var due = debt?.due ?: 0L
        val createdBtn = Button(a).apply { isAllCaps = false }
        val dueBtn = Button(a).apply { isAllCaps = false }
        fun upd() {
            createdBtn.text = "Sana: ${Ui.date(created)}"
            dueBtn.text = if (due > 0) "Qaytarish muddati: ${Ui.date(due)}" else "Qaytarish muddati: belgilanmagan"
        }
        upd()
        createdBtn.setOnClickListener { pickDate(a, created) { created = it; upd() } }
        dueBtn.setOnClickListener {
            AlertDialog.Builder(a).setItems(arrayOf("Sanani tanlash", "Muddatsiz")) { _, i ->
                if (i == 0) pickDate(a, if (due > 0) due else created + 7 * 86_400_000L) { due = it; upd() }
                else { due = 0; upd() }
            }.show()
        }
        box.addView(createdBtn); box.addView(dueBtn)
        val note = Ui.field(a, "Izoh (ixtiyoriy)").apply { setText(debt?.note ?: "") }
        box.addView(note)

        val dlg = AlertDialog.Builder(a)
            .setTitle(if (debt == null) "Yangi qarz" else "Tahrirlash")
            .setView(ScrollView(a).apply { addView(box) })
            .setPositiveButton("Saqlash", null)
            .setNegativeButton("Bekor qilish", null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val n = name.text.toString().trim()
                val sum = amount.text.toString().toLongOrNull() ?: 0
                when {
                    n.isEmpty() -> Ui.toast(a, "Ismni kiriting")
                    sum <= 0 -> Ui.toast(a, "Summani kiriting")
                    else -> {
                        val id = db.save(debt?.id ?: 0, type.checkedRadioButtonId - 1000, n, phone.text.toString().trim(),
                            sum, if (cur.checkedRadioButtonId == 1001) "USD" else "UZS", created, due, note.text.toString().trim())
                        dlg.dismiss()
                        onSaved(id)
                    }
                }
            }
        }
        dlg.show()
    }
}
