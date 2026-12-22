package uz.savevid.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Message
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import uz.savevid.app.databinding.ActivityBrowserBinding
import java.net.URLEncoder

/**
 * Ilova ichidagi brauzer: foydalanuvchi saytning o'zidagi «Yuklab olish» tugmasini
 * bosganda faylni tizim yuklovchisi (DownloadManager) orqali galereyaga saqlaydi.
 */
class BrowserActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_START_URL = "uz.savevid.app.START_URL"
    }

    private lateinit var b: ActivityBrowserBinding
    private var pendingDownload: (() -> Unit)? = null

    private val storagePermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val action = pendingDownload
            pendingDownload = null
            if (granted) action?.invoke() else toast("Saqlash uchun ruxsat kerak")
        }

    private enum class Kind(val dir: String) {
        VIDEO(Environment.DIRECTORY_MOVIES),
        AUDIO(Environment.DIRECTORY_MUSIC),
        IMAGE(Environment.DIRECTORY_PICTURES)
    }

    private val videoExt = setOf("mp4", "m4v", "mkv", "webm", "avi", "mov", "3gp", "ts", "flv", "wmv", "mpg", "mpeg")
    private val audioExt = setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac", "wma")
    private val imageExt = setOf("jpg", "jpeg", "png", "webp", "gif", "heic")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Security.isGenuine(this)) { finish(); return }

        b = ActivityBrowserBinding.inflate(layoutInflater)
        setContentView(b.root)

        setupWebView(b.webView)

        b.backBtn.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        b.reloadBtn.setOnClickListener { b.webView.reload() }
        b.addressBar.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                openInput(b.addressBar.text.toString()); true
            } else false
        }
        b.grabFab.setOnClickListener {
            val url = b.webView.url ?: return@setOnClickListener
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_URL, url)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (b.webView.canGoBack()) b.webView.goBack() else finish()
            }
        })

        if (savedInstanceState == null) {
            val start = intent.getStringExtra(EXTRA_START_URL)
                ?.takeIf { it.startsWith("https://") } ?: "https://www.google.com/"
            b.webView.loadUrl(start)
        }
        else b.webView.restoreState(savedInstanceState)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView(web: WebView) {
        web.settings.apply {
            javaScriptEnabled = true          // saytlar ishlashi uchun kerak
            domStorageEnabled = true
            // Xavfsizlik: telefon fayllariga kirishni yopamiz
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(true)   // yangi oynalarni o'zimiz boshqaramiz
            mediaPlaybackRequiresUserGesture = true
            builtInZoomControls = true
            displayZoomControls = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) safeBrowsingEnabled = true
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false)

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                !isAllowedNavigation(request.url)

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                b.addressBar.setText(url)
                updateGrabButton(url)
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                if (!b.addressBar.hasFocus()) b.addressBar.setText(url)
                updateGrabButton(url)
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                b.pageProgress.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
                b.pageProgress.setProgressCompat(newProgress, true)
            }

            /**
             * Sayt yangi oyna ochmoqchi (masalan, «Yuklab olish» havolasi target=_blank).
             * Faqat foydalanuvchi o'zi bosgan bo'lsa ruxsat beramiz — reklama oynalari bloklanadi.
             */
            override fun onCreateWindow(
                view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message
            ): Boolean {
                if (!isUserGesture) return false
                val popup = WebView(this@BrowserActivity)
                popup.settings.javaScriptEnabled = false
                popup.setDownloadListener { url, ua, cd, mime, len ->
                    onDownloadRequested(url, ua, cd, mime, len); popup.post { popup.destroy() }
                }
                popup.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                        if (isAllowedNavigation(r.url)) b.webView.loadUrl(r.url.toString())
                        v.post { v.destroy() }
                        return true
                    }
                }
                (resultMsg.obj as WebView.WebViewTransport).webView = popup
                resultMsg.sendToTarget()
                return true
            }
        }

        web.setDownloadListener { url, userAgent, contentDisposition, mimeType, length ->
            onDownloadRequested(url, userAgent, contentDisposition, mimeType, length)
        }
    }

    /** Faqat oddiy veb-sahifalar ochiladi; boshqa ilovalarni ishga tushiradigan havolalar bloklanadi. */
    private fun isAllowedNavigation(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase()
        if (scheme == "https" || scheme == "http") return true
        if (scheme == "about" || scheme == "blob" || scheme == "data") return true
        toast("Bu havola xavfsizlik uchun bloklandi")
        return false
    }

    private fun updateGrabButton(url: String) {
        if (Security.detectPlatform(url) != null) b.grabFab.show() else b.grabFab.hide()
    }

    private fun openInput(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        val url = when {
            text.startsWith("https://", true) || text.startsWith("http://", true) -> text
            !text.contains(' ') && text.contains('.') -> "https://$text"
            else -> "https://www.google.com/search?q=" + URLEncoder.encode(text, "UTF-8")
        }
        b.webView.loadUrl(url)
        b.webView.requestFocus()
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(b.addressBar.windowToken, 0)
    }

    private fun onDownloadRequested(
        url: String, userAgent: String?, contentDisposition: String?, mimeType: String?, length: Long
    ) {
        val uri = Uri.parse(url)
        if (uri.scheme?.lowercase() != "https") {
            if (uri.scheme == "blob" || uri.scheme == "data")
                toast("Bu sayt faylni yuklab olishga ruxsat bermaydi")
            else
                toast("Faqat xavfsiz (https) havolalardan yuklash mumkin")
            return
        }

        var name = URLUtil.guessFileName(url, contentDisposition, mimeType)
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
        var ext = name.substringAfterLast('.', "").lowercase()
        // Ba'zi saytlar faylni .bin deb beradi — haqiqiy turini MIME dan aniqlaymiz
        if (ext !in videoExt + audioExt + imageExt) {
            val fromMime = mimeType?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            if (fromMime != null && fromMime in videoExt + audioExt + imageExt) {
                name = name.substringBeforeLast('.') + "." + fromMime
                ext = fromMime
            }
        }
        val kind = when {
            ext in videoExt || mimeType?.startsWith("video/") == true -> Kind.VIDEO
            ext in audioExt || mimeType?.startsWith("audio/") == true -> Kind.AUDIO
            ext in imageExt || mimeType?.startsWith("image/") == true -> Kind.IMAGE
            else -> null
        }
        if (kind == null) {
            // Xavfsizlik: APK, ZIP va boshqa fayllar yuklanmaydi
            MaterialAlertDialogBuilder(this)
                .setTitle("Fayl yuklanmadi")
                .setMessage("«$name» — bu video, audio yoki rasm emas.\n\nXavfsizlik uchun SaveVid faqat shu turdagi fayllarni yuklaydi.")
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val size = if (length > 0) "\nHajmi: %.1f MB".format(length / 1_048_576.0) else ""
        MaterialAlertDialogBuilder(this)
            .setTitle("Yuklab olinsinmi?")
            .setMessage("$name$size\n\nManba: ${uri.host}")
            .setNegativeButton("Bekor qilish", null)
            .setPositiveButton("Yuklab olish") { _, _ ->
                val action = { enqueue(url, userAgent, name, mimeType, kind) }
                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    pendingDownload = action
                    storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                } else action()
            }
            .show()
    }

    private fun enqueue(url: String, userAgent: String?, name: String, mimeType: String?, kind: Kind) {
        runCatching {
            val req = DownloadManager.Request(Uri.parse(url)).apply {
                CookieManager.getInstance().getCookie(url)?.let { addRequestHeader("Cookie", it) }
                userAgent?.let { addRequestHeader("User-Agent", it) }
                b.webView.url?.let { addRequestHeader("Referer", it) }
                if (!mimeType.isNullOrBlank() && mimeType != "application/octet-stream") setMimeType(mimeType)
                setTitle(name)
                setDescription("SaveVid")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(kind.dir, "SaveVid/$name")
                @Suppress("DEPRECATION") allowScanningByMediaScanner()
            }
            (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
        }.onSuccess {
            toast("Yuklash boshlandi — jarayonni bildirishnomada ko'rasiz")
        }.onFailure {
            toast("Yuklab bo'lmadi: ${it.message}")
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::b.isInitialized) b.webView.saveState(outState)
    }

    override fun onPause() { super.onPause(); if (::b.isInitialized) b.webView.onPause() }
    override fun onResume() { super.onResume(); if (::b.isInitialized) b.webView.onResume() }

    override fun onDestroy() {
        if (::b.isInitialized) b.webView.destroy()
        super.onDestroy()
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
}
