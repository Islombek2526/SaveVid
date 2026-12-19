package uz.savevid.app

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import java.security.MessageDigest

object Security {

    /** Asl imzo kalitining SHA-256 barmoq izi. Boshqa kalit bilan imzolangan nusxa — soxta. */
    private const val EXPECTED_CERT =
        "51d31582a9b5eaa4aa1a34cbd7addaabf970974fe8832c05a00e03e7fbcdcaf2"

    /** Ilova asl imzo bilan imzolanganmi (qayta yig'ilgan / o'zgartirilgan nusxa emasmi). */
    fun isGenuine(context: Context): Boolean = runCatching {
        val pm = context.packageManager
        val sigs: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val si = info.signingInfo ?: return false
            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
                ?: return false
        }
        sigs.any { sha256(it.toByteArray()) == EXPECTED_CERT }
    }.getOrDefault(false)

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    enum class Platform(val title: String) {
        FACEBOOK("Facebook"), INSTAGRAM("Instagram"), TIKTOK("TikTok"),
        YOUTUBE("YouTube"), OK("OK.ru"), GDRIVE("Google Drive"), VK("VK"),
        RUTUBE("Rutube"), X("X (Twitter)"), VIMEO("Vimeo"), DAILYMOTION("Dailymotion"),
        PINTEREST("Pinterest"), REDDIT("Reddit")
    }

    /** Bitta havolada bitta video bo'ladigan saytlar — pleylistni yuklamaymiz. */
    val singleVideo = setOf(
        Platform.YOUTUBE, Platform.OK, Platform.VK, Platform.RUTUBE,
        Platform.VIMEO, Platform.DAILYMOTION, Platform.GDRIVE
    )

    private val hosts = mapOf(
        Platform.FACEBOOK to listOf("facebook.com", "fb.watch", "fb.com", "fb.me"),
        Platform.INSTAGRAM to listOf("instagram.com", "instagr.am"),
        Platform.TIKTOK to listOf("tiktok.com"),
        Platform.YOUTUBE to listOf("youtube.com", "youtu.be", "youtube-nocookie.com"),
        Platform.OK to listOf("ok.ru", "odnoklassniki.ru"),
        Platform.GDRIVE to listOf("drive.google.com", "docs.google.com"),
        Platform.VK to listOf("vk.com", "vk.ru", "vkvideo.ru"),
        Platform.RUTUBE to listOf("rutube.ru"),
        Platform.X to listOf("x.com", "twitter.com"),
        Platform.VIMEO to listOf("vimeo.com"),
        Platform.DAILYMOTION to listOf("dailymotion.com", "dai.ly"),
        Platform.PINTEREST to listOf("pinterest.com", "pin.it"),
        Platform.REDDIT to listOf("reddit.com", "redd.it"),
    )

    /**
     * Havolani tekshiradi: faqat https/http, faqat ruxsat etilgan saytlar.
     * Boshqa har qanday manzil (fayl, ichki tarmoq, noma'lum sayt) rad etiladi.
     */
    fun detectPlatform(url: String): Platform? {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        if (uri.scheme?.lowercase() !in setOf("https", "http")) return null
        if (!uri.userInfo.isNullOrEmpty()) return null
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return null
        return hosts.entries.firstOrNull { (_, list) ->
            list.any { host == it || host.endsWith(".$it") }
        }?.key
    }
}
