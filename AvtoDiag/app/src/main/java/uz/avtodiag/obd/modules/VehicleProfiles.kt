package uz.avtodiag.obd.modules

import androidx.annotation.StringRes
import uz.avtodiag.obd.R

/** Blok bilan muloqot protokoli (diagnostika xizmati darajasida). */
enum class DiagProtocol {
    /** ISO 14229 — 19 02 FF (o'qish), 14 FF FF FF (o'chirish). */
    UDS,
    /** ISO 14230 KWP2000 — 18 00 FF 00 (o'qish), 14 FF 00 (o'chirish). */
    KWP2000,
    /** GM GMLAN — A9 81 12 (UUDT kadrlarida javob), 04 (o'chirish). */
    GMLAN,
}

enum class ModuleType(@StringRes val nameRes: Int) {
    ENGINE(R.string.module_engine),
    TRANSMISSION(R.string.module_transmission),
    ABS(R.string.module_abs),
    AIRBAG(R.string.module_airbag),
    BODY(R.string.module_body),
    INSTRUMENT(R.string.module_instrument),
    STEERING(R.string.module_steering),
    CLIMATE(R.string.module_climate),
    /** Sekin shinada topilgan, turi noma'lum blok. */
    OTHER(R.string.module_other),
}

/** Blok ulangan CAN shina. */
enum class CanBus {
    /** Yuqori tezlikli CAN, 500 kbit/s (6 va 14-kontaktlar) — har qanday ELM327. */
    HS,
    /** GM sekin GMLAN: bitta simli CAN (SAE J2411), 33.3 kbit/s, 1-kontakt — faqat STN chipli adapterlar (OBDLink MX+). */
    SW,
}

/**
 * Blok ta'rifi: CAN 11-bit so'rov (tx) va javob (rx) identifikatorlari.
 * @param protocols sinab ko'rish tartibi — birinchi ishlagani ishlatiladi
 */
data class EcuModule(
    val type: ModuleType,
    val txId: Int,
    val rxId: Int,
    val protocols: List<DiagProtocol>,
    val bus: CanBus = CanBus.HS,
) {
    val key: String get() = if (bus == CanBus.SW) "%s_SW_%03X".format(type.name, txId) else "%s_%03X".format(type.name, txId)
    val txHex: String get() = "%03X".format(txId)
    val rxHex: String get() = "%03X".format(rxId)
    /** GMLAN UUDT javoblari 0x5xx diapazonida keladi (masalan 0x643 -> 0x543). */
    val uudtHex: String get() = "%03X".format((rxId and 0x0FF) or 0x500)
}

data class VehicleProfile(
    val id: String,
    val name: String,
    val years: String,
    val modules: List<EcuModule>,
    /** Qo'shimcha izoh (cheklovlar). */
    @StringRes val noteRes: Int? = null,
    /** Dvigatel hajmi (L) — MAF datchigi bo'lmasa yoqilg'i sarfini hisoblash uchun. */
    val engineL: Double = 1.5,
) {
    /**
     * Kuzov bloki (BCM), asboblar paneli va magnitola sekin GMLAN (bitta simli, 33.3 kbit/s) shinasida —
     * oddiy ELM327 ularni o'qiy olmaydi. GM Global A va CAN'siz modellar.
     */
    val lowSpeedBody: Boolean
        get() = id in setOf("cobalt", "nexia3", "spark", "gentra", "malibu1", "captiva", "tracker1", "orlando", "damas")
}

/**
 * O'zbekistonda keng tarqalgan Chevrolet / UzAuto Motors modellari.
 *
 * DIQQAT: identifikatorlar GM Global A/B arxitekturasining odatiy qiymatlari.
 * Ular har bir model/yil uchun real avtomobilda tekshirilishi kerak — farq bo'lsa,
 * shu faylni tahrirlash yoki ilovadagi "Qo'lda blok" funksiyasidan foydalanish mumkin.
 */
object VehicleProfiles {

    private val GM_A = listOf(DiagProtocol.GMLAN, DiagProtocol.UDS, DiagProtocol.KWP2000)
    private val GM_B = listOf(DiagProtocol.UDS, DiagProtocol.GMLAN)

    // GM Global A (GMLAN, HS-CAN 500 kbit/s, OBD 6/14-pinlar)
    private val globalA = listOf(
        EcuModule(ModuleType.ENGINE, 0x7E0, 0x7E8, GM_A),
        EcuModule(ModuleType.TRANSMISSION, 0x7E2, 0x7EA, GM_A),
        EcuModule(ModuleType.ABS, 0x243, 0x643, GM_A),
        EcuModule(ModuleType.AIRBAG, 0x247, 0x647, GM_A),
        EcuModule(ModuleType.BODY, 0x241, 0x641, GM_A),
        EcuModule(ModuleType.INSTRUMENT, 0x24C, 0x64C, GM_A),
        EcuModule(ModuleType.STEERING, 0x242, 0x642, GM_A),
    )

    // GM Global B / VIP (UDS, 2020+)
    private val globalB = listOf(
        EcuModule(ModuleType.ENGINE, 0x7E0, 0x7E8, GM_B),
        EcuModule(ModuleType.TRANSMISSION, 0x7E2, 0x7EA, GM_B),
        EcuModule(ModuleType.ABS, 0x243, 0x643, GM_B),
        EcuModule(ModuleType.AIRBAG, 0x247, 0x647, GM_B),
        EcuModule(ModuleType.BODY, 0x241, 0x641, GM_B),
        EcuModule(ModuleType.INSTRUMENT, 0x24C, 0x64C, GM_B),
        EcuModule(ModuleType.STEERING, 0x242, 0x642, GM_B),
        EcuModule(ModuleType.CLIMATE, 0x251, 0x651, GM_B),
    )

    // Standart UDS manzillari (boshqa markalar uchun umumiy skan)
    private val genericUds = (0..7).map { i ->
        val type = when (i) { 0 -> ModuleType.ENGINE; 1 -> ModuleType.TRANSMISSION; 2 -> ModuleType.ABS
            3 -> ModuleType.AIRBAG; 4 -> ModuleType.BODY; 5 -> ModuleType.INSTRUMENT; 6 -> ModuleType.STEERING
            else -> ModuleType.CLIMATE }
        EcuModule(type, 0x7E0 + i, 0x7E8 + i, listOf(DiagProtocol.UDS, DiagProtocol.KWP2000))
    }

    val ALL: List<VehicleProfile> = listOf(
        VehicleProfile("cobalt", "Chevrolet Cobalt", "2013+", globalA, engineL = 1.5),
        VehicleProfile("nexia3", "Chevrolet Nexia 3 (Ravon R3)", "2016+", globalA, engineL = 1.5),
        VehicleProfile("spark", "Chevrolet Spark (Ravon R2)", "2010+", globalA, engineL = 1.25),
        VehicleProfile("gentra", "Chevrolet Gentra / Lacetti (Ravon R4)", "2013+", globalA, R.string.note_gentra, engineL = 1.5),
        VehicleProfile("malibu1", "Chevrolet Malibu", "2012–2018", globalA, engineL = 2.4),
        VehicleProfile("captiva", "Chevrolet Captiva", "2011–2018", globalA, engineL = 2.4),
        VehicleProfile("tracker1", "Chevrolet Tracker", "2013–2020", globalA, engineL = 1.8),
        VehicleProfile("orlando", "Chevrolet Orlando", "2012–2018", globalA, engineL = 1.8),
        VehicleProfile("onix", "Chevrolet Onix", "2023+", globalB, engineL = 1.2),
        VehicleProfile("tracker2", "Chevrolet Tracker 2", "2021+", globalB, engineL = 1.2),
        VehicleProfile("malibu2", "Chevrolet Malibu 2", "2019+", globalB, engineL = 1.5),
        VehicleProfile("equinox", "Chevrolet Equinox / Traverse / Tahoe", "2018+", globalB, engineL = 1.5),
        VehicleProfile("damas", "Chevrolet Damas / Labo", "2014+", emptyList(), R.string.note_damas, engineL = 0.8),
        VehicleProfile("generic", "Universal (UDS 7E0–7E7)", "CAN", genericUds, R.string.note_generic, engineL = 1.6),
    )

    fun byId(id: String?): VehicleProfile = ALL.firstOrNull { it.id == id } ?: ALL.first()
}
