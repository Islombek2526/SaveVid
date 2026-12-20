package uz.avtodiag.obd.data

import uz.avtodiag.obd.data.db.EcuFingerprintEntity
import uz.avtodiag.obd.data.db.FingerprintDao
import uz.avtodiag.obd.obd.EcuIdentity
import uz.avtodiag.obd.obd.Fingerprint
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FingerprintRepository @Inject constructor(private val dao: FingerprintDao) {

    /** Shu VIN uchun har bir blokning eng so'nggi saqlangan proshivka izi. */
    suspend fun latest(vin: String): Map<String, Fingerprint> =
        dao.forVin(vin).groupBy { it.ecuKey }.mapValues { (_, list) ->
            val e = list.first() // ro'yxat vaqt bo'yicha kamayish tartibida
            Fingerprint(e.calIds.split(';').filter { it.isNotEmpty() }, e.cvns.split(';').filter { it.isNotEmpty() }, e.software)
        }

    /** Faqat proshivka ma'lumoti bor bloklar saqlanadi. */
    suspend fun save(vin: String, ids: List<EcuIdentity>, now: Long = System.currentTimeMillis()) {
        val rows = ids.filter { it.responded && (it.calIds.isNotEmpty() || it.cvns.isNotEmpty() || it.softwareFingerprint.isNotEmpty()) }
            .map { EcuFingerprintEntity(vin = vin, timestamp = now, ecuKey = it.key, calIds = it.calIds.joinToString(";"), cvns = it.cvns.joinToString(";"), software = it.softwareFingerprint) }
        if (rows.isNotEmpty()) dao.insertAll(rows)
    }
}
