package uz.ekranvaqti

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import java.security.SecureRandom
import java.security.MessageDigest
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Sozlamalar: parol (faqat xesh saqlanadi), limitlar, vaqtincha ochishlar. */
object Prefs {
    private fun sp(c: Context): SharedPreferences =
        c.getSharedPreferences("ekranvaqti", Context.MODE_PRIVATE)

    // ---------------- Parol ----------------
    fun hasPassword(c: Context) = sp(c).contains("pw_hash")

    private fun hash(pw: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pw.toCharArray(), salt, 20000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun setPassword(c: Context, pw: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        sp(c).edit()
            .putString("pw_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("pw_hash", Base64.encodeToString(hash(pw, salt), Base64.NO_WRAP))
            .putInt("pw_fails", 0)
            .putLong("pw_lock_until", 0)
            .commit()
    }

    /** Noto'g'ri urinishlar ko'paysa, kutish vaqti (ms). 0 bo'lsa kiritish mumkin. */
    fun lockoutRemaining(c: Context): Long =
        (sp(c).getLong("pw_lock_until", 0) - System.currentTimeMillis()).coerceAtLeast(0)

    fun checkPassword(c: Context, pw: String): Boolean {
        if (lockoutRemaining(c) > 0) return false
        val p = sp(c)
        val salt = Base64.decode(p.getString("pw_salt", "") ?: "", Base64.NO_WRAP)
        val stored = Base64.decode(p.getString("pw_hash", "") ?: "", Base64.NO_WRAP)
        val ok = stored.isNotEmpty() && MessageDigest.isEqual(stored, hash(pw, salt))
        if (ok) {
            p.edit().putInt("pw_fails", 0).apply()
        } else {
            val fails = p.getInt("pw_fails", 0) + 1
            val e = p.edit().putInt("pw_fails", fails)
            if (fails >= 5) {
                // 5 ta xatodan keyin: 1, 2, 4, 8 ... daqiqa (maks. 60) kutish
                val mins = minOf(60L, 1L shl minOf(fails - 5, 6))
                e.putLong("pw_lock_until", System.currentTimeMillis() + mins * 60_000)
            }
            e.apply()
        }
        return ok
    }

    // ---------------- Limitlar (daqiqada) ----------------
    fun limit(c: Context, pkg: String): Int = sp(c).getInt("limit_$pkg", 0)

    fun setLimit(c: Context, pkg: String, minutes: Int) {
        val e = sp(c).edit()
        if (minutes <= 0) e.remove("limit_$pkg") else e.putInt("limit_$pkg", minutes)
        e.apply()
    }

    fun allLimits(c: Context): Map<String, Int> =
        sp(c).all.filterKeys { it.startsWith("limit_") }
            .mapNotNull { (k, v) -> (v as? Int)?.let { k.removePrefix("limit_") to it } }
            .toMap()

    // ---------------- Parol bilan vaqtincha ochish ----------------
    fun unlockUntil(c: Context, pkg: String): Long = sp(c).getLong("unlock_$pkg", 0)
    fun setUnlockUntil(c: Context, pkg: String, t: Long) =
        sp(c).edit().putLong("unlock_$pkg", t).apply()

    // ---------------- "5 daqiqa qoldi" ogohlantirishi ----------------
    fun warnedKey(day: String, pkg: String) = "warn_${day}_$pkg"
    fun wasWarned(c: Context, day: String, pkg: String) = sp(c).getBoolean(warnedKey(day, pkg), false)
    fun setWarned(c: Context, day: String, pkg: String) {
        val p = sp(c)
        val e = p.edit()
        // eski kunlarning belgilarini tozalash
        p.all.keys.filter { it.startsWith("warn_") && !it.startsWith("warn_${day}_") }.forEach { e.remove(it) }
        e.putBoolean(warnedKey(day, pkg), true).apply()
    }
}
