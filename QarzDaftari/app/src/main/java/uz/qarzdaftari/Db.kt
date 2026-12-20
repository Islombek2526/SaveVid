package uz.qarzdaftari

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** type: 0 = men qarz berdim (menga qaytarishadi), 1 = men qarz oldim (men qaytaraman) */
data class Debt(
    val id: Long, val type: Int, val name: String, val phone: String,
    val amount: Long, val currency: String, val created: Long, val due: Long,
    val note: String, val closed: Boolean, val paid: Long,
) {
    val remaining get() = (amount - paid).coerceAtLeast(0)
}

data class Payment(val id: Long, val debtId: Long, val amount: Long, val date: Long, val note: String)

class Db(c: Context) : SQLiteOpenHelper(c.applicationContext, "qarz.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE debts(id INTEGER PRIMARY KEY AUTOINCREMENT, type INTEGER, name TEXT,
            phone TEXT, amount INTEGER, currency TEXT, created INTEGER, due INTEGER, note TEXT, closed INTEGER DEFAULT 0)""")
        db.execSQL("""CREATE TABLE payments(id INTEGER PRIMARY KEY AUTOINCREMENT, debt_id INTEGER,
            amount INTEGER, date INTEGER, note TEXT)""")
    }

    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}

    private val sel = """SELECT d.id, d.type, d.name, d.phone, d.amount, d.currency, d.created, d.due, d.note, d.closed,
        COALESCE((SELECT SUM(p.amount) FROM payments p WHERE p.debt_id = d.id), 0) FROM debts d"""

    private fun read(c: Cursor) = Debt(
        c.getLong(0), c.getInt(1), c.getString(2) ?: "", c.getString(3) ?: "", c.getLong(4),
        c.getString(5) ?: "UZS", c.getLong(6), c.getLong(7), c.getString(8) ?: "", c.getInt(9) != 0, c.getLong(10)
    )

    fun all(): List<Debt> = readableDatabase.rawQuery("$sel ORDER BY d.created DESC, d.id DESC", null).use { c ->
        val out = ArrayList<Debt>(); while (c.moveToNext()) out += read(c); out
    }

    fun get(id: Long): Debt? = readableDatabase.rawQuery("$sel WHERE d.id = ?", arrayOf(id.toString())).use { c ->
        if (c.moveToFirst()) read(c) else null
    }

    fun save(id: Long, type: Int, name: String, phone: String, amount: Long, currency: String,
             created: Long, due: Long, note: String): Long {
        val cv = ContentValues().apply {
            put("type", type); put("name", name); put("phone", phone); put("amount", amount)
            put("currency", currency); put("created", created); put("due", due); put("note", note)
        }
        return if (id == 0L) writableDatabase.insert("debts", null, cv)
        else { writableDatabase.update("debts", cv, "id=?", arrayOf(id.toString())); refreshClosed(id); id }
    }

    fun delete(id: Long) {
        writableDatabase.delete("payments", "debt_id=?", arrayOf(id.toString()))
        writableDatabase.delete("debts", "id=?", arrayOf(id.toString()))
    }

    fun payments(debtId: Long): List<Payment> =
        readableDatabase.rawQuery("SELECT id, debt_id, amount, date, note FROM payments WHERE debt_id=? ORDER BY date DESC, id DESC",
            arrayOf(debtId.toString())).use { c ->
            val out = ArrayList<Payment>()
            while (c.moveToNext()) out += Payment(c.getLong(0), c.getLong(1), c.getLong(2), c.getLong(3), c.getString(4) ?: "")
            out
        }

    fun addPayment(debtId: Long, amount: Long, date: Long, note: String) {
        writableDatabase.insert("payments", null, ContentValues().apply {
            put("debt_id", debtId); put("amount", amount); put("date", date); put("note", note)
        })
        refreshClosed(debtId)
    }

    fun deletePayment(p: Payment) {
        writableDatabase.delete("payments", "id=?", arrayOf(p.id.toString()))
        refreshClosed(p.debtId)
    }

    fun setClosed(id: Long, closed: Boolean) {
        writableDatabase.update("debts", ContentValues().apply { put("closed", if (closed) 1 else 0) }, "id=?", arrayOf(id.toString()))
    }

    /** Qoldiq 0 bo'lsa avtomatik yopiladi, aks holda ochiq. */
    private fun refreshClosed(id: Long) {
        val d = get(id) ?: return
        setClosed(id, d.remaining <= 0)
    }
}
