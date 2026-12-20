package uz.ekranvaqti

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Har kunlik statistika: kun (yyyy-MM-dd), ilova, millisekund. */
class Db(c: Context) : SQLiteOpenHelper(c.applicationContext, "stats.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE usage(day TEXT NOT NULL, pkg TEXT NOT NULL, ms INTEGER NOT NULL, PRIMARY KEY(day, pkg))")
    }

    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}

    fun save(day: String, totals: Map<String, Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for ((pkg, ms) in totals) {
                if (ms < 1000) continue
                val cv = ContentValues().apply { put("day", day); put("pkg", pkg); put("ms", ms) }
                db.insertWithOnConflict("usage", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun hasDay(day: String): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM usage WHERE day=? LIMIT 1", arrayOf(day)).use { it.moveToFirst() }

    /** Kunlar ro'yxati va umumiy vaqt (yangi kunlar birinchi). */
    fun days(): List<Pair<String, Long>> =
        readableDatabase.rawQuery("SELECT day, SUM(ms) FROM usage GROUP BY day ORDER BY day DESC", null).use { c ->
            val out = ArrayList<Pair<String, Long>>()
            while (c.moveToNext()) out += c.getString(0) to c.getLong(1)
            out
        }

    fun dayApps(day: String): List<Pair<String, Long>> =
        readableDatabase.rawQuery("SELECT pkg, ms FROM usage WHERE day=? ORDER BY ms DESC", arrayOf(day)).use { c ->
            val out = ArrayList<Pair<String, Long>>()
            while (c.moveToNext()) out += c.getString(0) to c.getLong(1)
            out
        }
}
