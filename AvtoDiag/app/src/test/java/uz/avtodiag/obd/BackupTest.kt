package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import uz.avtodiag.obd.care.data.BackupException
import uz.avtodiag.obd.care.data.BackupManifest
import uz.avtodiag.obd.care.data.BackupProblem
import uz.avtodiag.obd.care.data.BackupService
import uz.avtodiag.obd.care.data.BackupSettings
import uz.avtodiag.obd.care.data.BackupZip
import uz.avtodiag.obd.care.data.PhotoStore
import uz.avtodiag.obd.care.ui.settings.BackupAdvice
import uz.avtodiag.obd.data.db.AppDatabase
import uz.avtodiag.obd.data.db.BackupTables
import uz.avtodiag.obd.data.db.ExpenseEntity
import uz.avtodiag.obd.data.db.ScanSessionEntity
import uz.avtodiag.obd.data.db.VehicleEntity
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.MonthDay
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun car(id: Long, name: String, photo: String? = null, active: Boolean = false) = VehicleEntity(
        id = id, name = name, vin = null, profileId = "spark", createdAt = 1_700_000_000_000, lastSeen = 1_700_000_000_000,
        brand = "Chevrolet", model = name, photo = photo, isActive = active,
    )

    private val manifest = BackupManifest(app = BackupZip.APP, format = BackupZip.FORMAT, versionName = "1.2.0", dbVersion = AppDatabase.VERSION, createdAt = 1)

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            entries.forEach { (n, b) ->
                z.putNextEntry(ZipEntry(n))
                z.write(b)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun json(m: BackupManifest) = BackupZip.json.encodeToString(BackupManifest.serializer(), m).toByteArray()
    private fun json(t: BackupTables) = BackupZip.json.encodeToString(BackupTables.serializer(), t).toByteArray()

    private fun problem(bytes: ByteArray, limits: BackupZip.Limits = BackupZip.Limits()): BackupProblem {
        try {
            BackupZip.read(ByteArrayInputStream(bytes), null, limits)
        } catch (e: BackupException) {
            return e.problem
        }
        fail("BackupException kutilgan edi")
        error("unreachable")
    }

    @Test
    fun roundTripWithPhotos() {
        val photo = tmp.newFile("a1.jpg").apply { writeBytes(ByteArray(3000) { (it % 251).toByte() }) }
        val tables = BackupTables(
            vehicles = listOf(car(1, "Spark", photo = "a1.jpg", active = true), car(2, "Cobalt")),
            sessions = listOf(ScanSessionEntity(id = 5, timestamp = 10, vin = null, protocol = "CAN", vehicleProfile = "spark", milOn = true, scanType = "ENGINE", vehicleId = 1)),
            expenses = listOf(ExpenseEntity(id = 3, vehicleId = 2, category = "PARKING", amount = 15_000, date = 20_000, createdAt = 1, receipt = "missing.jpg")),
        )
        val settings = BackupSettings(theme = "DARK", notifyHour = 8, notifyMinute = 30, budgets = mapOf(1L to 1_500_000L), dtcFavorites = listOf("P0300"))
        val out = ByteArrayOutputStream()
        BackupZip.write(out, manifest, tables, settings, listOf("a1.jpg" to photo))

        val dir = File(tmp.root, "restore")
        val p = BackupZip.read(ByteArrayInputStream(out.toByteArray()), dir)
        assertEquals(manifest, p.manifest)
        assertEquals(setOf("a1.jpg"), p.photos)
        assertTrue(File(dir, "a1.jpg").readBytes().contentEquals(photo.readBytes()))
        assertEquals(tables.vehicles, p.tables.vehicles)
        assertEquals(tables.sessions, p.tables.sessions)
        // ZIP da yo'q chek rasmiga havola olib tashlanadi
        assertNull(p.tables.expenses.single().receipt)
        assertEquals(settings, p.settings)
        assertEquals(1_500_000L, p.settings?.budgets?.get(1L))
    }

    @Test
    fun inspectDoesNotWritePhotos() {
        val photo = tmp.newFile("b.jpg").apply { writeBytes(ByteArray(10)) }
        val out = ByteArrayOutputStream()
        BackupZip.write(out, manifest, BackupTables(vehicles = listOf(car(1, "Spark", "b.jpg"))), BackupSettings(), listOf("b.jpg" to photo))
        val p = BackupZip.read(ByteArrayInputStream(out.toByteArray()), null)
        assertEquals(setOf("b.jpg"), p.photos)
        assertEquals("b.jpg", p.tables.vehicles.single().photo)
    }

    @Test
    fun rejectsForeignFiles() {
        // ZIP emas (masalan, PDF)
        assertEquals(BackupProblem.NOT_BACKUP, problem("%PDF-1.7 hello".toByteArray()))
        // Bo'sh fayl
        assertEquals(BackupProblem.NOT_BACKUP, problem(ByteArray(0)))
        // ZIP, lekin manifest yo'q
        assertEquals(BackupProblem.NOT_BACKUP, problem(zipOf("data.json" to json(BackupTables()))))
        // Boshqa ilovaning manifesti
        assertEquals(BackupProblem.NOT_BACKUP, problem(zipOf("manifest.json" to json(manifest.copy(app = "Other")), "data.json" to json(BackupTables()))))
    }

    @Test
    fun rejectsNewerFormat() {
        assertEquals(BackupProblem.TOO_NEW, problem(zipOf("manifest.json" to json(manifest.copy(format = BackupZip.FORMAT + 1)), "data.json" to json(BackupTables()))))
        assertEquals(BackupProblem.TOO_NEW, problem(zipOf("manifest.json" to json(manifest.copy(dbVersion = AppDatabase.VERSION + 1)), "data.json" to json(BackupTables()))))
    }

    @Test
    fun corruptData() {
        // data.json buzilgan
        assertEquals(BackupProblem.CORRUPT, problem(zipOf("manifest.json" to json(manifest), "data.json" to "{\"vehicles\": [{\"id\": ".toByteArray())))
        // data.json umuman yo'q
        assertEquals(BackupProblem.CORRUPT, problem(zipOf("manifest.json" to json(manifest))))
        // Takroriy data.json (ikki xil talqin bo'lmasin). ZipOutputStream takroriy nom yozmaydi —
        // "data.jsoX" nomi baytlarda "data.json" ga almashtiriladi
        val dup = zipOf("manifest.json" to json(manifest), "data.json" to json(BackupTables()), "data.jsoX" to json(BackupTables(vehicles = listOf(car(9, "X")))))
        val text = String(dup, Charsets.ISO_8859_1).replace("data.jsoX", "data.json")
        assertEquals(BackupProblem.CORRUPT, problem(text.toByteArray(Charsets.ISO_8859_1)))
        // Fayl oxirigacha yuklanmagan
        val full = ByteArrayOutputStream().also {
            BackupZip.write(it, manifest, BackupTables(vehicles = (1L..300L).map { id -> car(id, "Car $id") }), BackupSettings(), emptyList())
        }.toByteArray()
        val cut = problem(full.copyOf(full.size * 2 / 3))
        assertTrue(cut.toString(), cut == BackupProblem.CORRUPT || cut == BackupProblem.NOT_BACKUP)
    }

    @Test
    fun brokenSettingsAreIgnored() {
        val p = BackupZip.read(
            ByteArrayInputStream(zipOf("manifest.json" to json(manifest), "data.json" to json(BackupTables()), "settings.json" to "nope".toByteArray())),
            null,
        )
        assertNull(p.settings)
    }

    @Test
    fun zipSlipIsBlocked() {
        val dir = File(tmp.root, "photos").apply { mkdirs() }
        val bytes = zipOf(
            "manifest.json" to json(manifest),
            "data.json" to json(BackupTables()),
            "photos/../../evil.jpg" to "x".toByteArray(),
            "photos/..\\evil2.jpg" to "x".toByteArray(),
            "photos/.hidden" to "x".toByteArray(),
            "../escape.json" to "x".toByteArray(),
            "photos/ok.jpg" to "y".toByteArray(),
        )
        val p = BackupZip.read(ByteArrayInputStream(bytes), dir)
        assertEquals(setOf("ok.jpg"), p.photos)
        assertEquals(listOf("ok.jpg"), dir.list()!!.toList())
        assertFalse(File(tmp.root, "evil.jpg").exists())
        assertFalse(File(tmp.root.parentFile, "evil.jpg").exists())
    }

    @Test
    fun sizeLimits() {
        val big = zipOf("manifest.json" to json(manifest), "data.json" to json(BackupTables(vehicles = (1L..50L).map { car(it, "Car $it") })))
        assertEquals(BackupProblem.TOO_LARGE, problem(big, BackupZip.Limits(maxJson = 200)))
        val photo = zipOf("manifest.json" to json(manifest), "data.json" to json(BackupTables()), "photos/p.jpg" to ByteArray(5000))
        assertEquals(BackupProblem.TOO_LARGE, problem(photo, BackupZip.Limits(maxPhoto = 1000)))
        val many = zipOf(*Array(20) { "x$it.txt" to ByteArray(1) })
        assertEquals(BackupProblem.TOO_LARGE, problem(many, BackupZip.Limits(maxEntries = 10)))
    }

    @Test
    fun sanitizeKeepsOneActiveCar() {
        val t = BackupZip.sanitize(
            BackupTables(vehicles = listOf(car(1, "A", photo = "../x.jpg", active = true), car(2, "B", active = true), car(3, "C"))),
            photos = setOf("../x.jpg"),
        )
        assertEquals(listOf(true, false, false), t.vehicles.map { it.isActive })
        assertNull(t.vehicles.first().photo)
    }

    @Test
    fun safePhotoNames() {
        assertTrue(PhotoStore.isSafeName("6f1c2a9e-1b2c-4d5e-8f90-123456789abc.jpg"))
        assertFalse(PhotoStore.isSafeName("../a.jpg"))
        assertFalse(PhotoStore.isSafeName("a/b.jpg"))
        assertFalse(PhotoStore.isSafeName(".hidden"))
        assertFalse(PhotoStore.isSafeName("a..b"))
        assertFalse(PhotoStore.isSafeName(""))
    }

    @Test
    fun monthDayCodes() {
        assertEquals("11-15", BackupService.monthDayCode(MonthDay.of(11, 15)))
        assertEquals(MonthDay.of(3, 1), BackupService.parseMonthDay("03-01"))
        assertEquals(MonthDay.of(2, 29), BackupService.parseMonthDay("02-29"))
        assertNull(BackupService.parseMonthDay("13-01"))
        assertNull(BackupService.parseMonthDay("bad"))
        assertNull(BackupService.parseMonthDay(null))
    }

    @Test
    fun fileName() {
        assertEquals("AvtoDiag_backup_2026-12-20.zip", BackupService.fileName(LocalDate.of(2026, 12, 20)))
    }

    @Test
    fun advice() {
        val day = 24 * 3600_000L
        val now = 100 * day
        assertFalse(BackupAdvice.needed(null, null, now))
        assertFalse(BackupAdvice.needed(now - 29 * day, null, now))
        assertTrue(BackupAdvice.needed(now - 31 * day, null, now))
        // Hali nusxa olinmagan: birinchi avtomobil qo'shilganidan beri hisoblanadi
        assertFalse(BackupAdvice.needed(null, now - 10 * day, now))
        assertTrue(BackupAdvice.needed(null, now - 40 * day, now))
        // Yangi nusxa bor — eski avtomobil sanasi ahamiyatsiz
        assertFalse(BackupAdvice.needed(now - day, now - 400 * day, now))
    }
}
