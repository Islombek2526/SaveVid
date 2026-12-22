package uz.savevid.app

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import java.io.File
import java.util.UUID

/**
 * Akkauntga kirish: foydalanuvchi ilova ichidagi brauzerda saytga o'zi kiradi
 * (parolni ilova ko'rmaydi). Yuklashda o'sha saytning cookie'lari vaqtinchalik
 * faylga yoziladi, yuklovchiga beriladi va darhol o'chiriladi.
 */
object Accounts {

    private data class Site(val loginUrl: String, val cookieUrls: List<String>, val domain: String)

    private val sites = mapOf(
        Security.Platform.FACEBOOK to Site(
            "https://m.facebook.com/login/",
            listOf("https://www.facebook.com/", "https://m.facebook.com/"), ".facebook.com"
        ),
        Security.Platform.INSTAGRAM to Site(
            "https://www.instagram.com/accounts/login/",
            listOf("https://www.instagram.com/"), ".instagram.com"
        ),
        Security.Platform.TIKTOK to Site(
            "https://www.tiktok.com/login",
            listOf("https://www.tiktok.com/"), ".tiktok.com"
        ),
        Security.Platform.X to Site(
            "https://x.com/i/flow/login",
            listOf("https://x.com/"), ".x.com"
        ),
        Security.Platform.VK to Site(
            "https://vk.com/",
            listOf("https://vk.com/", "https://m.vk.com/"), ".vk.com"
        ),
        Security.Platform.REDDIT to Site(
            "https://www.reddit.com/login/",
            listOf("https://www.reddit.com/"), ".reddit.com"
        ),
    )

    fun supportsLogin(p: Security.Platform) = p in sites

    fun loginUrl(p: Security.Platform): String? = sites[p]?.loginUrl

    /** Asosiy oqimda chaqiriladi. Cookie bo'lmasa null qaytaradi. */
    fun cookieHeader(p: Security.Platform): Map<String, String>? {
        val site = sites[p] ?: return null
        val cm = CookieManager.getInstance()
        val all = LinkedHashMap<String, String>()
        site.cookieUrls.forEach { url ->
            cm.getCookie(url)?.split(";")?.forEach { part ->
                val i = part.indexOf('=')
                if (i > 0) all[part.substring(0, i).trim()] = part.substring(i + 1).trim()
            }
        }
        return all.takeIf { it.isNotEmpty() }
    }

    /** Cookie'larni yuklovchi tushunadigan (Netscape) formatda vaqtinchalik faylga yozadi. */
    fun writeCookieFile(context: Context, p: Security.Platform, cookies: Map<String, String>): File {
        val domain = sites.getValue(p).domain
        val expiry = System.currentTimeMillis() / 1000 + 24 * 3600
        val text = buildString {
            append("# Netscape HTTP Cookie File\n")
            cookies.forEach { (name, value) ->
                // Tab yoki yangi qator bo'lgan qiymatlar faylni buzadi — ularni tashlab ketamiz
                if (name.any { it == '\t' || it == '\n' } || value.any { it == '\t' || it == '\n' }) return@forEach
                append("$domain\tTRUE\t/\tTRUE\t$expiry\t$name\t$value\n")
            }
        }
        val dir = File(context.cacheDir, "ck").apply { mkdirs() }
        return File(dir, UUID.randomUUID().toString() + ".txt").apply { writeText(text) }
    }

    /** Barcha akkauntlardan chiqish: cookie va sayt ma'lumotlarini o'chiradi. */
    fun logoutAll(context: Context, done: () -> Unit) {
        File(context.cacheDir, "ck").deleteRecursively()
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            done()
        }
    }
}
