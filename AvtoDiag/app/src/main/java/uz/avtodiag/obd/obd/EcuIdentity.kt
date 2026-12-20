package uz.avtodiag.obd.obd

import androidx.annotation.StringRes
import uz.avtodiag.obd.R
import uz.avtodiag.obd.modules.DiagProtocol
import uz.avtodiag.obd.modules.ModuleType

/** Natija matnida tarjima qilinadigan argument (masalan, blok nomi). */
data class ResArg(@StringRes val id: Int)

/** Blokdan o'qiladigan identifikatsiya maydonlari. */
enum class IdField(@StringRes val labelRes: Int) {
    PART_NUMBER(R.string.id_part_number),        // UDS F187
    SW_NUMBER(R.string.id_sw_number),            // UDS F188
    SW_VERSION(R.string.id_sw_version),          // UDS F189
    HW_NUMBER(R.string.id_hw_number),            // UDS F191
    SUPPLIER_SW(R.string.id_supplier_sw),        // UDS F195
    GM_SW_MODULE(R.string.id_gm_sw_module),      // GMLAN $C1
    GM_END_MODEL(R.string.id_gm_end_model),      // GMLAN $CB
}

/** Bitta blok haqidagi identifikatsiya ma'lumoti. */
data class EcuIdentity(
    /** Saqlash va solishtirish kaliti: "OBD_7E8" yoki "ABS_243". */
    val key: String,
    val type: ModuleType?,
    /** Javob manzili (masalan 7E8, 643). */
    val address: String,
    val responded: Boolean,
    val vin: String? = null,
    val calIds: List<String> = emptyList(),
    val cvns: List<String> = emptyList(),
    val ecuName: String? = null,
    val details: List<Pair<IdField, String>> = emptyList(),
    val protocol: DiagProtocol? = null,
) {
    /** Dasturiy ta'minot "izi": shu qiymat o'zgarsa — blok dasturi o'zgargan. */
    val softwareFingerprint: String
        get() = details.filter { it.first != IdField.HW_NUMBER && it.first != IdField.PART_NUMBER }
            .joinToString(";") { "${it.first.name}=${it.second}" }
}

/** Oldingi tekshiruvdagi proshivka izi. */
data class Fingerprint(val calIds: List<String>, val cvns: List<String>, val software: String)

/** Mode 09 javoblarini (to'liq ISO-TP xabar) tahlil qilish. */
object Mode09 {
    fun ascii(bytes: ByteArray): String =
        String(bytes.filter { it in 0x20..0x7E }.toByteArray(), Charsets.US_ASCII).trim()

    /** [49 02 01] + 17 bayt. */
    fun vin(msg: ByteArray): String? =
        if (msg.size >= 4 && msg.u(0) == 0x49 && msg.u(1) == 0x02) ascii(msg.copyOfRange(3, msg.size)).takeLast(17).ifEmpty { null } else null

    /** [49 04 N] + N × 16 bayt. */
    fun calIds(msg: ByteArray): List<String> {
        if (msg.size < 3 || msg.u(0) != 0x49 || msg.u(1) != 0x04) return emptyList()
        return msg.copyOfRange(3, msg.size).toList().chunked(16).map { ascii(it.toByteArray()) }.filter { it.isNotEmpty() }
    }

    /** [49 06 N] + N × 4 bayt (hex). */
    fun cvns(msg: ByteArray): List<String> {
        if (msg.size < 3 || msg.u(0) != 0x49 || msg.u(1) != 0x06) return emptyList()
        return msg.copyOfRange(3, msg.size).toList().chunked(4).filter { it.size == 4 }.map { it.toByteArray().toHex("") }
    }

    /** [49 0A 01] + 20 bayt: "ECM-EngineControl" kabi. */
    fun ecuName(msg: ByteArray): String? =
        if (msg.size >= 4 && msg.u(0) == 0x49 && msg.u(1) == 0x0A) ascii(msg.copyOfRange(3, msg.size)).replace('\u0000', ' ').trim().ifEmpty { null } else null
}

enum class IdentityVerdict { OK, ATTENTION, SUSPICIOUS, INSUFFICIENT_DATA }

data class IdentityReport(val verdict: IdentityVerdict, val referenceVin: String?, val findings: List<Finding>)

/**
 * VIN va proshivka tahlili:
 *  - har bir blokdagi VIN asosiy VIN bilan solishtiriladi;
 *  - CALID/CVN va blok dastur raqamlari oldingi tekshiruv bilan solishtiriladi.
 */
object IdentityAnalyzer {

    private fun label(id: EcuIdentity): Any = id.type?.let { ResArg(it.nameRes) } ?: id.address

    fun analyze(ids: List<EcuIdentity>, previous: Map<String, Fingerprint>): IdentityReport {
        val f = mutableListOf<Finding>()
        val responded = ids.filter { it.responded }
        if (responded.isEmpty()) return IdentityReport(IdentityVerdict.INSUFFICIENT_DATA, null, listOf(Finding(Severity.INFO, R.string.id_f_no_data)))

        // Asosiy VIN: dvigatel blokining OBD javobi, bo'lmasa eng ko‘p uchragani
        val valid = responded.mapNotNull { it.vin }.filter { VinDecoder.isValidFormat(it) }
        val reference = responded.firstOrNull { it.type == ModuleType.ENGINE && VinDecoder.isValidFormat(it.vin) }?.vin
            ?: valid.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

        // 1) VIN solishtiruvi
        var vinChecked = 0
        for (id in responded) {
            val vin = id.vin ?: continue
            when {
                VinDecoder.isBlank(vin) -> f += Finding(Severity.WARNING, R.string.id_f_vin_blank, listOf(label(id), id.address))
                reference != null && !VinDecoder.sameVehicle(reference, vin) ->
                    f += Finding(Severity.HIGH, R.string.id_f_vin_mismatch, listOf(label(id), id.address, vin))
                reference != null -> vinChecked++
            }
        }
        if (vinChecked >= 2) f += Finding(Severity.OK, R.string.id_f_vin_match, listOf(vinChecked))
        if (reference != null && !VinDecoder.isValidFormat(reference)) f += Finding(Severity.WARNING, R.string.id_f_vin_format)

        // 2) Proshivka o'zgarishlari
        var compared = 0
        for (id in responded) {
            val prev = previous[id.key] ?: continue
            compared++
            val calChanged = id.calIds.isNotEmpty() && prev.calIds.isNotEmpty() && id.calIds != prev.calIds
            val cvnChanged = id.cvns.isNotEmpty() && prev.cvns.isNotEmpty() && id.cvns != prev.cvns
            when {
                !calChanged && cvnChanged ->
                    f += Finding(Severity.HIGH, R.string.id_f_cvn_changed, listOf(label(id), prev.cvns.joinToString(), id.cvns.joinToString()))
                calChanged ->
                    f += Finding(Severity.WARNING, R.string.id_f_calid_changed, listOf(label(id), prev.calIds.joinToString(), id.calIds.joinToString()))
                id.softwareFingerprint.isNotEmpty() && prev.software.isNotEmpty() && id.softwareFingerprint != prev.software ->
                    f += Finding(Severity.WARNING, R.string.id_f_sw_changed, listOf(label(id)))
            }
        }
        val hasFirmwareData = responded.any { it.calIds.isNotEmpty() || it.softwareFingerprint.isNotEmpty() }
        if (compared > 0 && f.none { it.textRes in FIRMWARE_FINDINGS }) f += Finding(Severity.OK, R.string.id_f_fw_unchanged, listOf(compared))
        if (compared == 0 && hasFirmwareData) f += Finding(Severity.INFO, R.string.id_f_fw_first)

        // 3) CVN yo'q, lekin CALID bor
        responded.filter { it.calIds.isNotEmpty() && (it.cvns.isEmpty() || it.cvns.all { c -> c == "00000000" }) }
            .forEach { f += Finding(Severity.INFO, R.string.id_f_cvn_missing, listOf(label(it))) }

        val verdict = when {
            f.any { it.severity == Severity.HIGH } -> IdentityVerdict.SUSPICIOUS
            f.any { it.severity == Severity.WARNING } -> IdentityVerdict.ATTENTION
            vinChecked == 0 && !hasFirmwareData -> IdentityVerdict.INSUFFICIENT_DATA
            else -> IdentityVerdict.OK
        }
        return IdentityReport(verdict, reference, f.sortedByDescending { it.severity.ordinal })
    }

    private val FIRMWARE_FINDINGS = setOf(R.string.id_f_cvn_changed, R.string.id_f_calid_changed, R.string.id_f_sw_changed)
}
