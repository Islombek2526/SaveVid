package uz.savevid.app

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.savevid.app.databinding.ActivityMainBinding
import java.io.File

class MainActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_URL = "uz.savevid.app.URL"
    }

    private lateinit var b: ActivityMainBinding
    private var busy = false
    private var genuine = true
    private var lastSaved: Uri? = null
    private var lastSavedIsImage = false
    private var pendingUrl: String? = null
    private var loginPlatform: Security.Platform? = null

    private val storagePermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val url = pendingUrl
            pendingUrl = null
            if (granted && url != null) startDownload(url)
            else if (!granted) toast("Galereyaga saqlash uchun ruxsat kerak")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = true

        b.pasteBtn.setOnClickListener { pasteFromClipboard() }
        b.downloadBtn.setOnClickListener { onDownloadClicked() }
        b.updateBtn.setOnClickListener { updateEngine() }
        b.openGalleryBtn.setOnClickListener { openLastSaved() }
        b.loginBtn.setOnClickListener {
            val p = loginPlatform ?: return@setOnClickListener
            val loginUrl = Accounts.loginUrl(p) ?: return@setOnClickListener
            toast("Kirgandan keyin orqaga qaytib, «Yuklab olish» ni qayta bosing")
            startActivity(
                Intent(this, BrowserActivity::class.java).putExtra(BrowserActivity.EXTRA_START_URL, loginUrl)
            )
        }
        b.logoutBtn.setOnClickListener {
            com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Akkauntlardan chiqish")
                .setMessage("Ilova brauzerida kirgan barcha saytlardan (Facebook, Instagram va h.k.) chiqasiz.")
                .setNegativeButton("Bekor qilish", null)
                .setPositiveButton("Chiqish") { _, _ ->
                    Accounts.logoutAll(this) { runOnUiThread { toast("Barcha akkauntlardan chiqildi") } }
                }
                .show()
        }
        b.browserBtn.setOnClickListener {
            if (genuine) startActivity(Intent(this, BrowserActivity::class.java))
        }

        if (!Security.isGenuine(this)) {
            genuine = false
            b.downloadBtn.isEnabled = false
            b.updateBtn.isEnabled = false
            b.browserBtn.isEnabled = false
            com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Soxta nusxa")
                .setMessage(
                    "Bu ilova o'zgartirilgan va xavfli bo'lishi mumkin. " +
                    "Uni o'chirib, SaveVid ni faqat rasmiy manbadan yuklab oling."
                )
                .setCancelable(false)
                .setPositiveButton("Yopish") { _, _ -> finish() }
                .show()
            return
        }

        handleShareIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    /** Facebook/Instagram "Ulashish" menyusidan kelgan havolani olish. */
    private fun handleShareIntent(intent: Intent?) {
        if (!genuine || intent == null) return
        val text = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> intent.getStringExtra(EXTRA_URL)    // ilova ichidagi brauzerdan
        } ?: return
        intent.removeExtra(EXTRA_URL)
        val url = extractUrl(text) ?: return
        b.urlInput.setText(url)
        onDownloadClicked()
    }

    private fun extractUrl(text: String): String? =
        Regex("""https?://\S+""").find(text)?.value?.trimEnd('.', ',', ')', '"', '\'')

    private fun pasteFromClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        val url = text?.let { extractUrl(it) }
        if (url == null) {
            toast("Buferda havola topilmadi")
        } else {
            b.urlInput.setText(url)
        }
    }

    private fun onDownloadClicked() {
        if (busy || !genuine) return
        val url = extractUrl(b.urlInput.text?.toString().orEmpty())
        if (url == null) {
            b.urlLayout.error = "To'g'ri havola kiriting (https://...)"
            return
        }
        if (Security.detectPlatform(url) == null) {
            b.urlLayout.error = "Bu sayt qo'llab-quvvatlanmaydi. Boshqa saytlar uchun «Brauzer» dan foydalaning"
            return
        }
        b.urlLayout.error = null
        hideKeyboard()

        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            pendingUrl = url
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        startDownload(url)
    }

    private fun startDownload(url: String) {
        val platform = Security.detectPlatform(url) ?: return
        setBusy(true)
        b.openGalleryBtn.visibility = View.GONE
        b.progress.isIndeterminate = true
        status("Tayyorlanmoqda…")

        lifecycleScope.launch {
            val engine = (application as App).engineReady.await()
            if (engine.isFailure) {
                status("Yuklovchini ishga tushirib bo'lmadi: ${engine.exceptionOrNull()?.message}")
                setBusy(false)
                return@launch
            }

            val workDir = File(cacheDir, "dl").apply { deleteRecursively(); mkdirs() }
            // Foydalanuvchi ilova brauzerida shu saytga kirgan bo'lsa — cookie'larini ishlatamiz
            val cookies = Accounts.cookieHeader(platform)
            var cookieFile: File? = null
            b.loginBtn.visibility = View.GONE
            try {
                status("${platform.title}: video qidirilmoqda…")
                withContext(Dispatchers.IO) {
                    val realUrl = LinkResolver.resolve(url)
                    cookieFile = cookies?.let { Accounts.writeCookieFile(this@MainActivity, platform, it) }
                    val req = YoutubeDLRequest(realUrl).apply {
                        addOption("-o", "${workDir.absolutePath}/%(extractor)s_%(id)s.%(ext)s")
                        addOption("--restrict-filenames")
                        // 1080p dan oshmaydigan eng yaxshi sifat (telefon xotirasini tejash uchun)
                        addOption(
                            "-f",
                            "bv*[height<=1080][ext=mp4]+ba[ext=m4a]/b[height<=1080][ext=mp4]/" +
                                "bv*[height<=1080]+ba/b[height<=1080]/b"
                        )
                        addOption("--merge-output-format", "mp4")
                        addOption("--no-mtime")
                        addOption("--no-part")
                        // xavfsizlik: tashqi konfiguratsiya fayllarini o'qimaslik
                        addOption("--ignore-config")
                        addOption("--no-exec")
                        // Havolada pleylist bo'lsa ham faqat shu videoni olamiz
                        if (platform in Security.singleVideo) addOption("--no-playlist")
                        cookieFile?.let { addOption("--cookies", it.absolutePath) }
                    }
                    YoutubeDL.getInstance().execute(req, "dl") { progress, eta, _ ->
                        runOnUiThread {
                            if (progress > 0f) {
                                b.progress.isIndeterminate = false
                                b.progress.setProgressCompat(progress.toInt().coerceIn(0, 100), true)
                                status("Yuklanmoqda: ${progress.toInt()}%" +
                                        if (eta > 0) "  (≈ ${eta} s qoldi)" else "")
                            }
                        }
                    }
                }

                val files = workDir.listFiles()
                    ?.filter { it.isFile && it.length() > 0 && !it.name.endsWith(".part") }
                    ?.sortedBy { it.name }
                    .orEmpty()
                if (files.isEmpty()) throw IllegalStateException("Fayl topilmadi")

                status("Galereyaga saqlanmoqda…")
                b.progress.isIndeterminate = true
                val saved = withContext(Dispatchers.IO) {
                    files.map { f -> f to GallerySaver.save(this@MainActivity, f) }
                }
                lastSaved = saved.last().second
                lastSavedIsImage = saved.last().first.extension.lowercase() in
                        setOf("jpg", "jpeg", "png", "webp", "heic")

                status(
                    if (saved.size == 1) "✅ Tayyor! Galereyaga saqlandi (Movies/SaveVid)."
                    else "✅ Tayyor! ${saved.size} ta fayl galereyaga saqlandi."
                )
                b.openGalleryBtn.visibility = View.VISIBLE
                b.urlInput.setText("")
            } catch (e: Exception) {
                status(friendlyError(url, e))
                if (needsLogin(e) && Accounts.supportsLogin(platform)) {
                    loginPlatform = platform
                    b.loginBtn.text =
                        if (cookies == null) "${platform.title} akkauntiga kirish"
                        else "${platform.title} akkauntiga qayta kirish"
                    b.loginBtn.visibility = View.VISIBLE
                    if (cookies != null) status(
                        b.statusText.text.toString() + "\n\nAkkauntingizga kirgansiz, lekin sayt baribir " +
                            "ruxsat bermadi. Akkauntingizda tug'ilgan sana to'g'ri ko'rsatilganini tekshiring."
                    )
                }
            } finally {
                withContext(Dispatchers.IO) {
                    workDir.deleteRecursively()
                    cookieFile?.delete()   // cookie fayli diskda qolmaydi
                }
                setBusy(false)
            }
        }
    }

    private fun needsLogin(e: Exception): Boolean {
        val m = e.message.orEmpty().lowercase()
        return "age-restricted" in m || "requires authentication" in m || "login required" in m ||
            "log in" in m || "--cookies" in m || "confirm your age" in m
    }

    private fun friendlyError(url: String, e: Exception): String {
        val msg = e.message.orEmpty()
        val errorLine = msg.lines().lastOrNull { it.contains("ERROR") }?.trim()
        val lower = (errorLine ?: msg).lowercase()
        val detail = errorLine ?: msg.lines().firstOrNull { it.isNotBlank() }?.take(200)
        val human = when {
            "sign in to confirm" in lower || "not a bot" in lower ->
                "❌ YouTube vaqtincha yuklashni chekladi. «Yuklovchini yangilash» ni bosing " +
                        "yoki birozdan keyin qayta urinib ko'ring."
            "age-restricted" in lower || "age restricted" in lower ||
                "confirm your age" in lower || "inappropriate for some users" in lower ->
                "❌ Sayt bu videoni faqat akkauntga kirgan foydalanuvchilarga ko'rsatadi " +
                        "(yosh tekshiruvi). Uni ilova orqali yuklab bo'lmaydi."
            "unsupported url" in lower ->
                "❌ Bu havola qo'llab-quvvatlanmaydi."
            "login required" in lower || "log in" in lower || "private video" in lower ||
                "this video is private" in lower || "--cookies" in lower || "rate-limit" in lower ->
                "❌ Video yopiq (private) yoki sayt kirishni talab qilmoqda. " +
                        "Faqat ommaviy (public) videolarni yuklash mumkin."
            "unable to resolve host" in lower || "network is unreachable" in lower ||
                "timed out" in lower || "connection reset" in lower ->
                "❌ Internet bilan muammo. Ulanishni tekshirib, qayta urinib ko'ring."
            else ->
                "❌ Yuklab bo'lmadi. «Yuklovchini yangilash» ni bosib, qayta urinib ko'ring."
        }
        // Haqiqiy sababni ham ko'rsatamiz — foydalanuvchi uni yuborib yordam so'rashi mumkin
        return if (detail.isNullOrBlank()) human else "$human\n\nTafsilot: $detail"
    }

    /** yt-dlp ni eng so'nggi versiyaga yangilaydi (saytlar o'zgarganda kerak bo'ladi). */
    private fun updateEngine() {
        if (busy || !genuine) return
        setBusy(true)
        b.progress.isIndeterminate = true
        status("Yuklovchi yangilanmoqda…")
        lifecycleScope.launch {
            (application as App).engineReady.await()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    YoutubeDL.getInstance().updateYoutubeDL(
                        this@MainActivity, YoutubeDL.UpdateChannel.STABLE
                    )
                }
            }
            result.onSuccess {
                val v = YoutubeDL.getInstance().versionName(this@MainActivity)
                status(
                    if (it == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE)
                        "Yuklovchi allaqachon eng yangi versiyada ($v)."
                    else "✅ Yuklovchi yangilandi ($v)."
                )
            }.onFailure { status("Yangilab bo'lmadi: ${it.message}") }
            setBusy(false)
        }
    }

    private fun openLastSaved() {
        val uri = lastSaved ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, if (lastSavedIsImage) "image/*" else "video/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(intent) }.onFailure { toast("Ochib bo'lmadi") }
    }

    private fun setBusy(value: Boolean) {
        busy = value
        b.downloadBtn.isEnabled = !value && genuine
        b.updateBtn.isEnabled = !value && genuine
        b.pasteBtn.isEnabled = !value
        b.progress.visibility = if (value) View.VISIBLE else View.GONE
    }

    private fun status(text: String) {
        b.statusText.text = text
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(b.urlInput.windowToken, 0)
    }
}
