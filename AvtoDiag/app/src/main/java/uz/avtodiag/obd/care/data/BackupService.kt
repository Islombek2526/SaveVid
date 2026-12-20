package uz.avtodiag.obd.care.data

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import uz.avtodiag.obd.BuildConfig
import uz.avtodiag.obd.obd.BatteryRecord
import uz.avtodiag.obd.care.logic.TireSeason
import uz.avtodiag.obd.care.model.title
import uz.avtodiag.obd.care.notify.ReminderNotifier
import uz.avtodiag.obd.care.notify.ReminderScheduler
import uz.avtodiag.obd.data.VehicleSession
import uz.avtodiag.obd.data.db.AppDatabase
import uz.avtodiag.obd.data.db.BackupDao
import uz.avtodiag.obd.data.db.BackupTables
import uz.avtodiag.obd.data.settings.SettingsRepository
import uz.avtodiag.obd.obd.FuelType
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Zaxira faylining "pasporti": format versiyasi va qisqa mazmuni (tiklashdan oldin ko'rsatiladi). */
@Serializable
data class BackupManifest(
    val app: String = "",
    val format: Int = 0,
    val versionName: String = "",
    val versionCode: Int = 0,
    val dbVersion: Int = 0,
    val createdAt: Long = 0,
    val vehicles: Int = 0,
    val records: Int = 0,
    val photos: Int = 0,
)

/**
 * Sozlamalar nusxasi. null maydonlar tiklashda o'zgartirilmaydi.
 * Til, bildirishnoma ruxsati va adapter manzili — shu telefonga tegishli, saqlanmaydi.
 */
@Serializable
data class BackupSettings(
    val theme: String? = null,
    val notificationsOn: Boolean? = null,
    val notifyHour: Int? = null,
    val notifyMinute: Int? = null,
    /** "MM-dd". */
    val tireWinter: String? = null,
    val tireSummer: String? = null,
    val quickSetupDismissed: Boolean? = null,
    val dtcFavorites: List<String>? = null,
    val batteryTests: List<BatteryRecord>? = null,
    /** Avtomobil id → oylik byudjet (so'm). */
    val budgets: Map<Long, Long>? = null,
    val vehicleProfileId: String? = null,
    val fuelType: String? = null,
    val fuelPrice: Double? = null,
    val displacementL: Double? = null,
    val tankL: Double? = null,
    val gasCapacity: Double? = null,
    val keepScreenOn: Boolean? = null,
    val autoConnect: Boolean? = null,
)

/** Tiklashdan oldin ko'rsatiladigan qisqa ma'lumot. */
data class BackupInfo(val manifest: BackupManifest, val carNames: List<String>, val records: Int, val photos: Int)

enum class BackupProblem { NOT_BACKUP, CORRUPT, TOO_NEW, TOO_LARGE, READ_FAILED, WRITE_FAILED }

class BackupException(val problem: BackupProblem, cause: Throwable? = null) : Exception(problem.name, cause)

/**
 * Zaxira nusxa: bitta ZIP fayl —
 * manifest.json (format versiyasi), data.json (barcha jadvallar), settings.json, photos/ (avtomobil va chek rasmlari).
 *
 * Tiklash tartibi xavfsiz: fayl avval to'liq o'qilib tekshiriladi, keyin hozirgi ma'lumotlarning avtomatik nusxasi
 * olinadi, baza bitta tranzaksiyada almashtiriladi (xato bo'lsa — hech narsa o'zgarmaydi), so'ng rasmlar,
 * sozlamalar va eslatmalar jadvali yangilanadi.
 */
@Singleton
class BackupService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: BackupDao,
    private val prefs: CarePrefs,
    private val settings: SettingsRepository,
    private val photoStore: PhotoStore,
    private val export: ExportService,
    private val notifier: ReminderNotifier,
    private val vehicles: VehicleSession,
) {
    private val lock = Mutex()


    /** Yangi zaxira fayli (ulashish yoki saqlash uchun, vaqtinchalik papkada). */
    suspend fun create(): File = withContext(Dispatchers.IO) {
        lock.withLock {
            val file = File(export.exportDir(), fileName(LocalDate.now()))
            writeZip(file)
            file
        }
    }

    /** Fayl foydalanuvchiga berildi (ulashildi yoki saqlandi) — "oxirgi zaxira" sanasi. */
    suspend fun markDone() = prefs.setLastBackup(System.currentTimeMillis())

    /** Faylni o'qib tekshiradi (hech narsa o'zgarmaydi). */
    suspend fun inspect(uri: Uri): BackupInfo = withContext(Dispatchers.IO) {
        val p = openUri(uri).use { BackupZip.read(it, null) }
        BackupInfo(p.manifest, p.tables.vehicles.filter { it.inGarage }.map { it.title }, recordCount(p.tables), p.photos.size)
    }

    suspend fun restore(uri: Uri): BackupManifest = withContext(Dispatchers.IO) { restoreFrom { openUri(uri) } }

    /** Avtomatik nusxadan qaytarish. */
    suspend fun restore(file: File): BackupManifest = withContext(Dispatchers.IO) {
        restoreFrom { runCatching { file.inputStream() }.getOrElse { throw BackupException(BackupProblem.READ_FAILED, it) } }
    }

    suspend fun inspect(file: File): BackupInfo = withContext(Dispatchers.IO) {
        val p = runCatching { file.inputStream() }.getOrElse { throw BackupException(BackupProblem.READ_FAILED, it) }.use { BackupZip.read(it, null) }
        BackupInfo(p.manifest, p.tables.vehicles.filter { it.inGarage }.map { it.title }, recordCount(p.tables), p.photos.size)
    }

    /** Tiklashdan oldin olingan avtomatik nusxalar (eng yangisi birinchi). */
    fun autoCopies(): List<File> =
        autoDir().listFiles { f -> f.isFile && f.name.endsWith(".zip") }?.sortedByDescending { it.lastModified() }.orEmpty()

    // ---------------- Ichki qism ----------------

    private fun openUri(uri: Uri): InputStream =
        runCatching { context.contentResolver.openInputStream(uri) }.getOrNull() ?: throw BackupException(BackupProblem.READ_FAILED)

    private fun autoDir() = File(context.filesDir, AUTO_DIR).apply { mkdirs() }

    private suspend fun restoreFrom(open: () -> InputStream): BackupManifest = lock.withLock {
        val tmp = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            val photoDir = File(tmp, PhotoStore.DIR)
            val p = open().use { BackupZip.read(it, photoDir) }
            // Hozirgi holat saqlanib qoladi: noto'g'ri fayl tanlansa ham orqaga qaytish mumkin
            if (dao.rowCount() > 0) {
                val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))
                writeZip(File(autoDir(), "${AUTO_PREFIX}$stamp.zip"))
                autoCopies().drop(KEEP_AUTO).forEach { it.delete() }
            }
            try {
                dao.replaceAll(p.tables)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Bog'lanishlari buzilgan ma'lumot: tranzaksiya bekor qilindi, hozirgi ma'lumotlar o'z joyida
                throw BackupException(BackupProblem.CORRUPT, e)
            }
            replacePhotos(photoDir)
            p.settings?.let { applySettings(it) } ?: run {
                // Sozlamalar yo'q: avtomobil id siga bog'langan eski yozuvlar boshqa mashinaga tushib qolmasin
                prefs.replaceBudgets(emptyMap())
                prefs.setBatteryTests(emptyList())
            }
            prefs.setOnboardingDone()
            vehicles.forgetCurrent()
            notifier.cancelAll()
            val s = prefs.current()
            ReminderScheduler.schedule(context, s.notifyHour, s.notifyMinute, replace = true)
            ReminderScheduler.checkNow(context)
            p.manifest
        } finally {
            tmp.deleteRecursively()
        }
    }

    private suspend fun writeZip(target: File) {
        val tables = dao.readAll()
        val photos = (tables.vehicles.mapNotNull { it.photo } + tables.expenses.mapNotNull { it.receipt })
            .distinct()
            .filter { PhotoStore.isSafeName(it) && photoStore.file(it).isFile }
        val manifest = BackupManifest(
            app = BackupZip.APP, format = BackupZip.FORMAT, versionName = BuildConfig.VERSION_NAME, versionCode = BuildConfig.VERSION_CODE,
            dbVersion = AppDatabase.VERSION, createdAt = System.currentTimeMillis(),
            vehicles = tables.vehicles.count { it.inGarage }, records = recordCount(tables), photos = photos.size,
        )
        val part = File(target.parentFile, target.name + ".part")
        try {
            part.outputStream().buffered().use { out ->
                BackupZip.write(out, manifest, tables, snapshotSettings(), photos.map { it to photoStore.file(it) })
            }
            if (target.exists() && !target.delete()) throw IOException("delete")
            if (!part.renameTo(target)) throw IOException("rename")
        } catch (e: IOException) {
            part.delete()
            throw BackupException(BackupProblem.WRITE_FAILED, e)
        }
    }

    private fun replacePhotos(from: File) {
        val dir = photoStore.dir
        dir.listFiles()?.forEach { it.delete() }
        from.listFiles()?.forEach { f ->
            val dst = File(dir, f.name)
            if (!f.renameTo(dst)) runCatching { f.copyTo(dst, overwrite = true) }
        }
    }

    private suspend fun snapshotSettings(): BackupSettings {
        val c = prefs.current()
        val a = settings.current()
        return BackupSettings(
            theme = c.theme.name,
            notificationsOn = c.notificationsOn,
            notifyHour = c.notifyHour,
            notifyMinute = c.notifyMinute,
            tireWinter = monthDayCode(c.season.winter),
            tireSummer = monthDayCode(c.season.summer),
            quickSetupDismissed = c.quickSetupDismissed,
            dtcFavorites = c.dtcFavorites.sorted(),
            batteryTests = prefs.batteryTests.first(),
            budgets = prefs.budgets.first(),
            vehicleProfileId = a.vehicleProfileId,
            fuelType = a.fuelType.name,
            fuelPrice = a.fuelPrice,
            displacementL = a.displacementL,
            tankL = a.tankL,
            gasCapacity = a.gasCapacity,
            keepScreenOn = a.keepScreenOn,
            autoConnect = a.autoConnect,
        )
    }

    private suspend fun applySettings(s: BackupSettings) {
        s.theme?.let { t -> ThemeMode.entries.firstOrNull { it.name == t } }?.let { prefs.setTheme(it) }
        s.notificationsOn?.let { prefs.setNotifications(it) }
        if (s.notifyHour != null && s.notifyMinute != null) prefs.setNotifyTime(s.notifyHour.coerceIn(0, 23), s.notifyMinute.coerceIn(0, 59))
        val winter = parseMonthDay(s.tireWinter)
        val summer = parseMonthDay(s.tireSummer)
        if (winter != null && summer != null && winter != summer) prefs.setSeason(TireSeason(winter, summer))
        s.quickSetupDismissed?.let { prefs.setQuickSetupDismissed(it) }
        s.dtcFavorites?.let { prefs.setFavorites(it.toSet()) }
        // Testlar avtomobil id siga bog'langan — zaxiradagi ro'yxat bilan to'liq almashtiriladi
        prefs.setBatteryTests(s.batteryTests.orEmpty())
        // Byudjetlar avtomobil id siga bog'langan: eski id lar endi boshqa mashinaga tegishli bo'lishi mumkin
        prefs.replaceBudgets(s.budgets.orEmpty())
        s.vehicleProfileId?.takeIf { it.isNotBlank() }?.let { settings.setVehicleProfile(it) }
        s.fuelType?.let { f -> FuelType.entries.firstOrNull { it.name == f } }?.let { settings.setFuelType(it) }
        s.fuelPrice?.takeIf { it >= 0 }?.let { settings.setFuelPrice(it) }
        s.displacementL?.takeIf { it >= 0 }?.let { settings.setDisplacement(it) }
        s.tankL?.takeIf { it >= 0 }?.let { settings.setTank(it) }
        s.gasCapacity?.takeIf { it >= 0 }?.let { settings.setGasCapacity(it) }
        s.keepScreenOn?.let { settings.setKeepScreenOn(it) }
        s.autoConnect?.let { settings.setAutoConnect(it) }
    }

    companion object {
        const val MIME = "application/zip"
        const val KEEP_AUTO = 3
        private const val AUTO_DIR = "backups"
        private const val AUTO_PREFIX = "auto_before_restore_"

        fun fileName(date: LocalDate): String = "AvtoDiag_backup_$date.zip"

        /** Yozuvlar soni (avtomobillardan tashqari): xizmat, yoqilg'i, xarajat, eslatma va diagnostika tekshiruvlari. */
        fun recordCount(t: BackupTables): Int =
            t.serviceRecords.size + t.fuelRecords.size + t.expenses.size + t.reminders.size + t.sessions.size + t.odometer.size

        internal fun monthDayCode(m: MonthDay) = "%02d-%02d".format(m.monthValue, m.dayOfMonth)

        internal fun parseMonthDay(s: String?): MonthDay? = s?.let { runCatching { MonthDay.parse("--$it") }.getOrNull() }
    }
}

/**
 * Zaxira faylining tuzilishi (Android'ga bog'liq emas — JVM testlarida tekshiriladi).
 * O'qishda: noma'lum fayllar e'tiborsiz qoldiriladi, papkadan tashqariga chiquvchi nomlar ("../") rad etiladi,
 * hajm cheklangan ("ZIP bomba"dan himoya), JSON buzilgan bo'lsa — [BackupProblem.CORRUPT].
 */
internal object BackupZip {
    const val APP = "AvtoDiag"
    const val FORMAT = 1
    private const val MANIFEST = "manifest.json"
    private const val DATA = "data.json"
    private const val SETTINGS = "settings.json"
    private const val PHOTOS = "photos/"

    class Limits(
        val maxEntries: Int = 10_000,
        val maxJson: Long = 64L * 1024 * 1024,
        val maxPhoto: Long = 20L * 1024 * 1024,
        val maxTotal: Long = 1024L * 1024 * 1024,
    )

    class Parsed(val manifest: BackupManifest, val tables: BackupTables, val settings: BackupSettings?, val photos: Set<String>)

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** [out] oxirida yopiladi. */
    fun write(out: OutputStream, manifest: BackupManifest, tables: BackupTables, settings: BackupSettings, photos: List<Pair<String, File>>) {
        ZipOutputStream(out).use { zip ->
            zip.text(MANIFEST, json.encodeToString(BackupManifest.serializer(), manifest))
            zip.text(DATA, json.encodeToString(BackupTables.serializer(), tables))
            zip.text(SETTINGS, json.encodeToString(BackupSettings.serializer(), settings))
            photos.forEach { (name, file) ->
                zip.putNextEntry(ZipEntry(PHOTOS + name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    private fun ZipOutputStream.text(name: String, value: String) {
        putNextEntry(ZipEntry(name))
        write(value.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    /** [photoDir] = null — faqat tekshirish (rasmlar yozilmaydi, faqat sanaladi). [input] oxirida yopiladi. */
    fun read(input: InputStream, photoDir: File?, limits: Limits = Limits()): Parsed {
        var manifest: BackupManifest? = null
        var tables: BackupTables? = null
        var settings: BackupSettings? = null
        val photos = mutableSetOf<String>()
        var total = 0L
        var entries = 0
        try {
            ZipInputStream(input.buffered()).use { zip -> while (true) {
                val e = zip.nextEntry ?: break
                if (++entries > limits.maxEntries) throw BackupException(BackupProblem.TOO_LARGE)
                if (e.isDirectory) continue
                val name = e.name
                when {
                    name == MANIFEST -> {
                        if (manifest != null) throw BackupException(BackupProblem.CORRUPT)
                        manifest = json.decodeFromString(BackupManifest.serializer(), readText(zip, limits.maxJson))
                    }
                    name == DATA -> {
                        if (tables != null) throw BackupException(BackupProblem.CORRUPT)
                        val text = readText(zip, limits.maxJson)
                        total += text.length
                        tables = json.decodeFromString(BackupTables.serializer(), text)
                    }
                    // Sozlamalar ixtiyoriy: o'qib bo'lmasa — ma'lumotlarning o'zi tiklanadi
                    name == SETTINGS -> settings = runCatching {
                        json.decodeFromString(BackupSettings.serializer(), readText(zip, limits.maxJson))
                    }.getOrNull()
                    name.startsWith(PHOTOS) -> {
                        val file = name.removePrefix(PHOTOS)
                        // Papkadan tashqariga yozuvchi ("../") yoki takroriy nomlar o'tkazib yuboriladi
                        if (!PhotoStore.isSafeName(file) || file in photos) continue
                        total += if (photoDir != null) {
                            photoDir.mkdirs()
                            File(photoDir, file).outputStream().use { copyLimited(zip, it, limits.maxPhoto) }
                        } else {
                            copyLimited(zip, Discard, limits.maxPhoto)
                        }
                        photos += file
                    }
                }
                if (total > limits.maxTotal) throw BackupException(BackupProblem.TOO_LARGE)
            } }
        } catch (e: BackupException) {
            throw e
        } catch (e: IllegalArgumentException) {
            // SerializationException ham shu tur: JSON buzilgan yoki boshqa tuzilma
            throw BackupException(BackupProblem.CORRUPT, e)
        } catch (e: ZipException) {
            throw BackupException(if (manifest == null) BackupProblem.NOT_BACKUP else BackupProblem.CORRUPT, e)
        } catch (e: EOFException) {
            throw BackupException(BackupProblem.CORRUPT, e)
        } catch (e: IOException) {
            throw BackupException(BackupProblem.READ_FAILED, e)
        }
        val m = manifest?.takeIf { it.app == APP } ?: throw BackupException(BackupProblem.NOT_BACKUP)
        if (m.format > FORMAT || m.dbVersion > AppDatabase.VERSION) throw BackupException(BackupProblem.TOO_NEW)
        val t = tables ?: throw BackupException(BackupProblem.CORRUPT)
        return Parsed(m, sanitize(t, photos), settings, photos)
    }

    /** Rasm nomlari tekshiriladi, fayli yo'q rasm havolasi olib tashlanadi; faol avtomobil bittadan ko'p bo'lmaydi. */
    fun sanitize(t: BackupTables, photos: Set<String>): BackupTables {
        fun ok(name: String?) = name?.takeIf { it in photos && PhotoStore.isSafeName(it) }
        val firstActive = t.vehicles.firstOrNull { it.isActive && it.inGarage }?.id
        return t.copy(
            vehicles = t.vehicles.map { it.copy(photo = ok(it.photo), isActive = it.id == firstActive) },
            expenses = t.expenses.map { it.copy(receipt = ok(it.receipt)) },
        )
    }

    private fun readText(input: InputStream, limit: Long): String {
        val out = ByteArrayOutputStream()
        copyLimited(input, out, limit)
        return out.toString(Charsets.UTF_8.name())
    }

    private fun copyLimited(input: InputStream, out: OutputStream, limit: Long): Long {
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) throw BackupException(BackupProblem.TOO_LARGE)
            out.write(buf, 0, n)
        }
        return total
    }

    /** Faqat hajmni sanash uchun (OutputStream.nullOutputStream Android 13 dan oldin yo'q). */
    private object Discard : OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }
}
