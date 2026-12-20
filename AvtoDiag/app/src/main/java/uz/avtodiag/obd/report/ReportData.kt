package uz.avtodiag.obd.report

import uz.avtodiag.obd.obd.Dtc
import uz.avtodiag.obd.obd.Finding
import uz.avtodiag.obd.obd.NormResult
import uz.avtodiag.obd.obd.EcuIdentity
import uz.avtodiag.obd.obd.IdentityReport
import uz.avtodiag.obd.obd.MisfireResult
import uz.avtodiag.obd.obd.OdometerReport
import uz.avtodiag.obd.obd.OdometerSources
import uz.avtodiag.obd.obd.PidValue
import uz.avtodiag.obd.obd.ReadinessStatus

/** PDF hisobot uchun barcha ma'lumot. Bo'sh maydonlar hisobotda chiqarilmaydi. */
data class ReportData(
    val timestamp: Long,
    val vehicleName: String?,
    val vin: String?,
    val adapter: String?,
    val protocol: String?,
    val voltage: String?,
    val milOn: Boolean?,
    val dtcs: List<Dtc>,
    /** Dvigatel bloki xato kodlari so'roviga javob bermadi — "xato yo'q" deb yozilmaydi. */
    val engineDtcsUnknown: Boolean = false,
    /** Bu tekshiruvda xato kodlari o'qilmagan (masalan, faqat VIN/proshivka) — bo'lim chiqarilmaydi. */
    val dtcsRead: Boolean = true,
    val freezeCause: String? = null,
    val freezeFrame: List<PidValue> = emptyList(),
    val readiness: ReadinessStatus? = null,
    val odometerSources: OdometerSources? = null,
    val odometerReport: OdometerReport? = null,
    val identities: List<EcuIdentity> = emptyList(),
    val identityReport: IdentityReport? = null,
    /** Real vaqt ko'rsatkichlari va me'yorlar (umumiy tekshiruv). */
    val liveChecks: List<NormResult> = emptyList(),
    val healthFindings: List<Finding> = emptyList(),
    /** Silindrlar bo'yicha troit hisoblagichlari (Mode 06), o'qilgan bo'lsa. */
    val misfire: MisfireResult? = null,
    /** Hisobot turi sarlavhasi uchun: to'liq / dvigatel / bloklar. */
    val scanType: String = "FULL",
)
