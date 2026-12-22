package uz.savevid.app

import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL

/**
 * Facebook'ning «Ulashish» havolalari (facebook.com/share/v/…, /share/r/…)
 * yuklovchiga tanish emas. Ularni haqiqiy video havolasiga aylantiramiz.
 */
object LinkResolver {

    private val shareRegex = Regex("""^https?://(?:[\w-]+\.)?facebook\.com/share/""", RegexOption.IGNORE_CASE)
    private val ogUrlRegex = Regex(
        """<meta[^>]+property=["']og:url["'][^>]+content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val ogUrlRegexRev = Regex(
        """<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:url["']""",
        RegexOption.IGNORE_CASE
    )

    fun needsResolving(url: String) = shareRegex.containsMatchIn(url)

    /** Haqiqiy havolani qaytaradi; topilmasa — asl havolani. Fon oqimida chaqiriladi. */
    fun resolve(url: String): String {
        if (!needsResolving(url)) return url
        // Facebook havola ko'rinishini (preview) shu agent uchun login so'ramasdan beradi
        for (agent in listOf("facebookexternalhit/1.1", null)) {
            runCatching { resolveOnce(url, agent) }.getOrNull()?.let { return it }
        }
        return url
    }

    private fun resolveOnce(start: String, agent: String?): String? {
        var current = start
        repeat(5) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 15_000
                agent?.let { setRequestProperty("User-Agent", it) }
                setRequestProperty("Accept-Language", "en-US,en;q=0.8")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: return null
                    val next = URL(URL(current), loc).toString()
                    if (!isSafeFacebook(next)) return null
                    if (isVideoLink(next)) return clean(next)
                    current = next
                    return@repeat
                }
                if (code != 200) return null
                // Faqat sahifa boshini o'qiymiz (og:url meta-tegi u yerda bo'ladi)
                val head = conn.inputStream.use { stream ->
                    val buf = ByteArray(512 * 1024)
                    var total = 0
                    while (total < buf.size) {
                        val n = stream.read(buf, total, buf.size - total)
                        if (n <= 0) break
                        total += n
                    }
                    String(buf, 0, total, Charsets.UTF_8)
                }
                val og = (ogUrlRegex.find(head) ?: ogUrlRegexRev.find(head))
                    ?.groupValues?.get(1)?.replace("&amp;", "&")
                return og?.takeIf { isSafeFacebook(it) && isVideoLink(it) }?.let { clean(it) }
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    private fun isSafeFacebook(url: String): Boolean {
        val uri = Uri.parse(url)
        val host = uri.host?.lowercase() ?: return false
        return uri.scheme == "https" && (host == "facebook.com" || host.endsWith(".facebook.com"))
    }

    private fun isVideoLink(url: String): Boolean {
        val path = Uri.parse(url).path.orEmpty()
        return !path.startsWith("/share/") && !path.startsWith("/login") &&
            (path.contains("/reel/") || path.contains("/videos/") || path.contains("/watch") ||
                path.contains("/posts/") || path.contains("video.php") || path.contains("permalink.php") ||
                path.contains("story.php"))
    }

    /** Kuzatuv parametrlarini olib tashlaymiz, lekin kerakli v= / story_fbid= qoladi. */
    private fun clean(url: String): String {
        val uri = Uri.parse(url)
        val keep = setOf("v", "video_id", "story_fbid", "id")
        val b = uri.buildUpon().clearQuery()
        uri.queryParameterNames.filter { it in keep }.forEach { k ->
            uri.getQueryParameter(k)?.let { b.appendQueryParameter(k, it) }
        }
        return b.build().toString()
    }
}
