package uz.avtodiag.obd.report

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import uz.avtodiag.obd.R
import java.io.File

object ReportSharer {
    /** PDF faylni Telegram, WhatsApp, email va h.k. orqali ulashish oynasini ochadi. */
    fun share(context: Context, file: File) =
        shareFile(context, file, "application/pdf", context.getString(R.string.report_share))

    /** Istalgan faylni (jurnal, CSV, zaxira nusxa) ulashish oynasi. Fayl cache ichida bo'lishi kerak. */
    fun shareFile(context: Context, file: File, mime: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, title))
    }
}
