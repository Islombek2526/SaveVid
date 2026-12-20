package uz.avtodiag.obd.data

import uz.avtodiag.obd.data.db.DtcRecordEntity
import uz.avtodiag.obd.data.db.ScanDao
import uz.avtodiag.obd.data.db.ScanSessionEntity
import uz.avtodiag.obd.obd.Dtc
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HistoryRepository @Inject constructor(
    private val dao: ScanDao,
    private val vehicles: VehicleSession,
) {

    val sessions = dao.observeSessions()

    suspend fun saveScan(
        dtcs: List<Dtc>,
        vin: String?,
        protocol: String?,
        profile: String?,
        milOn: Boolean,
        scanType: String,
    ): Long = dao.insertScan(
        ScanSessionEntity(
            vehicleId = vehicles.idForSave(vin),
            timestamp = System.currentTimeMillis(),
            vin = vin,
            protocol = protocol,
            vehicleProfile = profile,
            milOn = milOn,
            scanType = scanType,
        ),
        dtcs.map { DtcRecordEntity(sessionId = 0, code = it.code, kind = it.kind.name, module = it.module, status = it.status) },
    )

    suspend fun delete(id: Long) = dao.deleteSession(id)
    suspend fun deleteAll() = dao.deleteAll()
}
