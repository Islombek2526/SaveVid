package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.care.data.XCell
import uz.avtodiag.obd.obd.Answer
import uz.avtodiag.obd.obd.BatteryRecord
import uz.avtodiag.obd.obd.BatteryRules
import uz.avtodiag.obd.obd.BatteryStep
import uz.avtodiag.obd.obd.BatteryVerdict
import uz.avtodiag.obd.obd.DtcDescriptions
import uz.avtodiag.obd.obd.DtcFilter
import uz.avtodiag.obd.obd.DtcLibrary
import uz.avtodiag.obd.obd.DtcSafety
import uz.avtodiag.obd.obd.DtcSource
import uz.avtodiag.obd.obd.Likelihood
import uz.avtodiag.obd.obd.ObdPids
import uz.avtodiag.obd.obd.Symptoms
import uz.avtodiag.obd.ui.Routes
import uz.avtodiag.obd.ui.screens.LiveData
import uz.avtodiag.obd.ui.screens.LiveRow
import uz.avtodiag.obd.ui.screens.LiveSample
import uz.avtodiag.obd.ui.screens.SYSTEM_GUIDES
import java.time.ZoneOffset

class DiagExtrasTest {

    // ---------------- Belgilar bo'yicha tekshiruv ----------------

    @Test
    fun allSeventeenSymptomsArePresent() {
        val ids = Symptoms.ALL.map { it.id }
        assertEquals(17, ids.size)
        assertEquals(ids.size, ids.toSet().size)
        listOf(
            "no_crank", "crank_no_start", "cold_start", "hot_start", "rough_idle", "power_loss", "high_fuel", "smoke", "overheat",
            "check_engine", "battery_drain", "no_charge", "starter", "noise", "no_accel", "brakes", "gearbox",
        ).forEach { assertTrue(it, it in ids) }
    }

    @Test
    fun symptomDataIsConsistent() {
        val used = HashSet<String>()
        for (s in Symptoms.ALL) {
            assertTrue("${s.id}: kamida 3 savol", s.questions.size >= 3)
            assertTrue("${s.id}: kamida 4 sabab", s.causes.size >= 4)
            assertEquals("${s.id}: savol id lari takrorlanmasin", s.questions.size, s.questions.map { it.id }.toSet().size)
            assertEquals("${s.id}: sabablar takrorlanmasin", s.causes.size, s.causes.map { it.first }.toSet().size)
            val refs = s.causes.map { it.first } + s.questions.flatMap { it.yes.keys + it.no.keys }
            refs.forEach { assertTrue("${s.id}: noma'lum sabab $it", it in Symptoms.CAUSES) }
            // Savollar faqat shu belgining sabablariga ta'sir qiladi (natijada kutilmagan sabab chiqmasin)
            val own = s.causes.map { it.first }.toSet()
            s.questions.flatMap { it.yes.keys + it.no.keys }.forEach { assertTrue("${s.id}: $it boshlang'ich ro'yxatda yo'q", it in own) }
            used += refs
        }
        assertEquals("Har bir sabab kamida bitta belgida ishlatiladi", Symptoms.CAUSES.keys, used)
    }

    @Test
    fun symptomRoutesExist() {
        val routes = setOf(Routes.BATTERY, Routes.LIVE, Routes.DTC, Routes.MISFIRE, Routes.MODULES)
        Symptoms.ALL.mapNotNull { it.route }.forEach { assertTrue(it, it in routes) }
        SYSTEM_GUIDES.flatMap { it.symptoms }.forEach { assertTrue(it, Symptoms.byId(it) != null) }
        assertEquals(10, SYSTEM_GUIDES.size)
    }

    @Test
    fun rankingFollowsAnswersAndIsDeterministic() {
        val s = Symptoms.byId("no_crank")!!
        // Javobsiz: boshlang'ich tartib (akkumulyator birinchi)
        assertEquals("battery", Symptoms.rank(s, emptyMap()).first().cause.id)
        // Immobilayzer chirog'i miltillasa — u birinchi o'ringa chiqadi
        val immo = mapOf("q4" to Answer.YES, "q3" to Answer.NO)
        val r1 = Symptoms.rank(s, immo)
        assertEquals("immo", r1.first().cause.id)
        assertEquals(r1, Symptoms.rank(s, immo))
        // "Bilmayman" hech narsani o'zgartirmaydi
        val unknown = s.questions.associate { it.id to Answer.UNKNOWN }
        assertEquals(Symptoms.rank(s, emptyMap()), Symptoms.rank(s, unknown))
        // Barcha sabablar ro'yxatda qoladi, og'irlik bo'yicha kamayadi
        val scores = r1.map { it.score }
        assertEquals(scores.sortedDescending(), scores)
        assertEquals(s.causes.size, r1.size)
    }

    @Test
    fun manualGearboxAnswerDemotesAutomaticCauses() {
        val s = Symptoms.byId("gearbox")!!
        val manual = Symptoms.rank(s, mapOf("q1" to Answer.YES, "q2" to Answer.YES))
        assertEquals("clutch", manual.first().cause.id)
        assertEquals(Likelihood.LOW, manual.first { it.cause.id == "tcm" }.likelihood)
        val auto = Symptoms.rank(s, mapOf("q1" to Answer.NO, "q4" to Answer.YES))
        assertTrue(auto.indexOfFirst { it.cause.id == "tcm" } < auto.indexOfFirst { it.cause.id == "clutch" })
    }

    @Test
    fun dangersAppearWhenRelevant() {
        val overheat = Symptoms.byId("overheat")!!
        assertEquals(R.string.safety_overheat, Symptoms.dangers(overheat, emptyMap()).single().text)
        val smoke = Symptoms.byId("smoke")!!
        assertTrue(Symptoms.dangers(smoke, emptyMap()).isEmpty())
        val d = Symptoms.dangers(smoke, mapOf("q2" to Answer.YES))
        assertEquals(R.string.safety_head_gasket, d.single().text)
        assertTrue(d.single().stop)
        assertTrue(Symptoms.dangers(smoke, mapOf("q2" to Answer.NO)).isEmpty())
        assertTrue(Symptoms.dangers(Symptoms.byId("brakes")!!, emptyMap()).single().stop)
    }

    @Test
    fun answersRoundTrip() {
        val s = Symptoms.byId("rough_idle")!!
        val a = mapOf("q1" to Answer.YES, "q3" to Answer.NO, "q5" to Answer.UNKNOWN)
        val text = Symptoms.encodeAnswers(a)
        assertEquals("q1=Y;q3=N;q5=U", text)
        assertEquals(a, Symptoms.decodeAnswers(s, text))
        // Eski versiyadagi yoki buzilgan qismlar tashlab yuboriladi
        assertEquals(mapOf("q1" to Answer.YES), Symptoms.decodeAnswers(s, "q1=Y;q99=N;q2=X;garbage"))
        assertTrue(Symptoms.decodeAnswers(s, null).isEmpty())
    }

    @Test
    fun likelihoodBands() {
        assertEquals(Likelihood.HIGH, Symptoms.likelihood(7))
        assertEquals(Likelihood.MEDIUM, Symptoms.likelihood(4))
        assertEquals(Likelihood.MEDIUM, Symptoms.likelihood(6))
        assertEquals(Likelihood.LOW, Symptoms.likelihood(3))
        assertEquals(Likelihood.LOW, Symptoms.likelihood(-2))
    }

    // ---------------- Xato kodlari kutubxonasi ----------------

    @Test
    fun parsesCodes() {
        assertEquals("P0300", DtcLibrary.parseCode(" p0300 "))
        assertEquals("P0300", DtcLibrary.parseCode("P0300-1A"))
        assertEquals("U0100", DtcLibrary.parseCode("u0100"))
        assertNull(DtcLibrary.parseCode("P03"))
        assertNull(DtcLibrary.parseCode("X0300"))
        assertNull(DtcLibrary.parseCode("P4300"))
        assertNull(DtcLibrary.parseCode("kislorod"))
    }

    @Test
    fun genericAndManufacturerRanges() {
        assertTrue(DtcLibrary.isGeneric("P0420"))
        assertTrue(DtcLibrary.isGeneric("P2135"))
        assertTrue(DtcLibrary.isGeneric("P3400"))
        assertFalse(DtcLibrary.isGeneric("P1336"))
        assertFalse(DtcLibrary.isGeneric("P3000"))
        assertTrue(DtcLibrary.isGeneric("U0100"))
        assertTrue(DtcLibrary.isGeneric("U3000"))
        assertFalse(DtcLibrary.isGeneric("U1000"))
        assertFalse(DtcLibrary.isGeneric("B1325"))
        assertTrue(DtcLibrary.isGeneric("C0035"))
    }

    @Test
    fun meaningSources() {
        assertEquals(DtcSource.SAE, DtcLibrary.source("P0300"))
        assertEquals(DtcSource.MAKER_KNOWN, DtcLibrary.source("C0035"))
        assertEquals(DtcSource.MAKER_KNOWN, DtcLibrary.source("B1325"))
        assertEquals(DtcSource.MANUFACTURER, DtcLibrary.source("P1336"))
        assertFalse(DtcDescriptions.has("B0010"))
        assertEquals(DtcSource.RANGE, DtcLibrary.source("B0010"))
        // Kutubxonada yo'q umumiy kod — ma'no to'qilmaydi
        val unlisted = (0x0900..0x0999).map { "P%04X".format(it) }.first { !DtcDescriptions.has(it) }
        assertEquals(DtcSource.NOT_LISTED, DtcLibrary.source(unlisted))
    }

    @Test
    fun safetyWarnings() {
        assertEquals(DtcSafety.OVERHEAT, DtcLibrary.safety("P0217"))
        assertTrue(DtcLibrary.safety("P0217")!!.stop)
        assertEquals(DtcSafety.OIL_PRESSURE, DtcLibrary.safety("P0524"))
        assertEquals(DtcSafety.MISFIRE, DtcLibrary.safety("P0302"))
        assertEquals(DtcSafety.THROTTLE, DtcLibrary.safety("P2135"))
        assertEquals(DtcSafety.ABS, DtcLibrary.safety("C0035"))
        assertEquals(DtcSafety.SRS, DtcLibrary.safety("B0051"))
        assertEquals(DtcSafety.SRS, DtcLibrary.safety("B0051-1A"))
        assertNull(DtcLibrary.safety("P0420"))
        assertNull(DtcLibrary.safety("B1325"))
        assertNull(DtcLibrary.safety("U0100"))
    }

    @Test
    fun librarySearch() {
        val uz: (String) -> String? = { DtcDescriptions.describe(it, "uz") }
        val all = DtcLibrary.search("", DtcFilter.ALL, emptySet(), uz)
        assertEquals(DtcDescriptions.codes.size, all.size)
        assertEquals(all.sorted(), all)
        assertTrue(DtcLibrary.search("p030", DtcFilter.ALL, emptySet(), uz).all { it.startsWith("P030") })
        assertTrue("P0300" in DtcLibrary.search("P0300", DtcFilter.ALL, emptySet(), uz))
        // So'z bo'yicha: oddiy apostrof bilan yozilsa ham oʻ/ʼ li tavsif topiladi
        assertTrue(DtcLibrary.search("kislorod", DtcFilter.ALL, emptySet(), uz).isNotEmpty())
        assertTrue(DtcLibrary.search("o't oldirish", DtcFilter.ALL, emptySet(), uz).isNotEmpty())
        assertTrue(DtcLibrary.search("", DtcFilter.C, emptySet(), uz).all { it.startsWith("C") })
        // Sevimlilar: kutubxonada yo'q kod ham ko'rinadi
        val fav = DtcLibrary.search("", DtcFilter.FAVORITES, setOf("P0420", "P1336"), uz)
        assertEquals(listOf("P0420", "P1336"), fav)
        assertTrue(DtcLibrary.search("zzzz", DtcFilter.ALL, emptySet(), uz).isEmpty())
    }

    // ---------------- Akkumulyator testi ----------------

    @Test
    fun batteryVerdicts() {
        assertEquals(BatteryVerdict.GOOD, BatteryRules.verdict(BatteryStep.REST, 12.65))
        assertEquals(BatteryVerdict.FAIR, BatteryRules.verdict(BatteryStep.REST, 12.45))
        assertEquals(BatteryVerdict.LOW, BatteryRules.verdict(BatteryStep.REST, 12.1))
        assertEquals(BatteryVerdict.GOOD, BatteryRules.verdict(BatteryStep.CRANK, 10.4))
        assertEquals(BatteryVerdict.FAIR, BatteryRules.verdict(BatteryStep.CRANK, 9.8))
        assertEquals(BatteryVerdict.LOW, BatteryRules.verdict(BatteryStep.CRANK, 9.2))
        assertEquals(BatteryVerdict.GOOD, BatteryRules.verdict(BatteryStep.IDLE, 14.2))
        assertEquals(BatteryVerdict.FAIR, BatteryRules.verdict(BatteryStep.IDLE, 13.3))
        assertEquals(BatteryVerdict.LOW, BatteryRules.verdict(BatteryStep.IDLE, 12.8))
        assertEquals(BatteryVerdict.HIGH, BatteryRules.verdict(BatteryStep.IDLE, 15.1))
        assertEquals(BatteryVerdict.GOOD, BatteryRules.verdict(BatteryStep.LOAD, 13.4))
        assertEquals(BatteryVerdict.FAIR, BatteryRules.verdict(BatteryStep.LOAD, 12.8))
        assertEquals(BatteryVerdict.LOW, BatteryRules.verdict(BatteryStep.LOAD, 12.4))
        assertEquals(100, BatteryRules.restCharge(12.7))
        assertEquals(50, BatteryRules.restCharge(12.25))
        assertEquals(0, BatteryRules.restCharge(11.8))
        // Har bir bosqich va baho uchun maslahat bor
        BatteryStep.entries.forEach { st -> BatteryVerdict.entries.forEach { v -> BatteryRules.adviceRes(st, v) } }
    }

    @Test
    fun parsesAdapterVoltage() {
        assertEquals(12.4, BatteryRules.parseVolts("12.4V")!!, 1e-9)
        assertEquals(12.6, BatteryRules.parseVolts(" 12,6 V")!!, 1e-9)
        assertEquals(14.25, BatteryRules.parseVolts("14.25")!!, 1e-9)
        assertNull(BatteryRules.parseVolts("?"))
        assertNull(BatteryRules.parseVolts("0.0V"))
        assertNull(BatteryRules.parseVolts(null))
    }

    @Test
    fun crankDetection() {
        assertTrue(BatteryRules.crankDetected(12.5, 10.1, false))
        assertFalse(BatteryRules.crankDetected(12.5, 12.2, false))
        assertTrue(BatteryRules.crankDetected(12.5, 12.4, true))
        assertFalse(BatteryRules.crankDetected(null, 10.0, false))
        assertFalse(BatteryRules.crankDetected(12.5, null, false))
    }

    @Test
    fun batteryRecordsRoundTrip() {
        val list = listOf(BatteryRecord(2, 1, rest = 12.6, idle = 14.1), BatteryRecord(1, null, crank = 10.2))
        assertEquals(list, BatteryRules.decode(BatteryRules.encode(list)))
        assertEquals(12.6, list[0].value(BatteryStep.REST)!!, 1e-9)
        assertNull(list[0].value(BatteryStep.LOAD))
        assertTrue(BatteryRules.decode("not json").isEmpty())
        assertTrue(BatteryRules.decode(null).isEmpty())
    }

    // ---------------- Jonli ko'rsatkichlar ----------------

    @Test
    fun liveHistoryKeepsWindow() {
        val q = ArrayDeque<LiveSample>()
        val now = 10 * 60_000L
        q.addLast(LiveSample(now - LiveData.WINDOW_MS - 1, 1f))
        q.addLast(LiveSample(now - 1_000, 2f))
        q.addLast(LiveSample(now, 3f))
        LiveData.prune(q, now)
        assertEquals(listOf(2f, 3f), q.map { it.v })
        repeat(LiveData.MAX_SAMPLES + 10) { q.addLast(LiveSample(now, 0f)) }
        LiveData.prune(q, now)
        assertEquals(LiveData.MAX_SAMPLES, q.size)
    }

    @Test
    fun liveSheetLeavesUnreadCellsEmpty() {
        val rpm = ObdPids.BY_PID.getValue(0x0C)
        val coolant = ObdPids.BY_PID.getValue(0x05)
        val speed = ObdPids.BY_PID.getValue(0x0D)
        val rows = listOf(
            LiveRow(1_000, mapOf(0x0C to 800f, 0x05 to 85f)),
            LiveRow(1_500, mapOf(0x0C to 820f)),
        )
        val sheet = LiveData.sheet(rows, listOf(rpm, coolant, speed), mapOf(0x0C to "RPM"), "Live", "Time", "Elapsed", ZoneOffset.UTC)
        // Ishlatilmagan tezlik ustuni yo'q; nomi berilmagan ustunda PID raqami
        assertEquals(listOf(XCell.Bold("Time"), XCell.Bold("Elapsed"), XCell.Bold("RPM"), XCell.Bold("05")), sheet.rows[0])
        assertEquals(XCell.Text("00:00:01.000"), sheet.rows[1][0])
        assertEquals(XCell.Dec(0.5), sheet.rows[2][1])
        assertEquals(XCell.Dec(820.0), sheet.rows[2][2])
        assertEquals(XCell.Empty, sheet.rows[2][3])
        assertEquals("AvtoDiag_live_2026-12-20_103000.xlsx", LiveData.fileName(1_797_762_600_000L, ZoneOffset.UTC))
    }
}
