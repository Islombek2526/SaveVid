package uz.avtodiag.obd.care.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import uz.avtodiag.obd.care.model.CarNames
import uz.avtodiag.obd.care.model.title
import uz.avtodiag.obd.data.VehicleSession
import uz.avtodiag.obd.data.db.ExpenseDao
import uz.avtodiag.obd.data.db.Migrations
import uz.avtodiag.obd.data.db.ServiceDao
import uz.avtodiag.obd.data.db.VehicleDao
import uz.avtodiag.obd.data.db.VehicleEntity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Garaj: foydalanuvchining avtomobillari. Diagnostika guruhlari bilan bitta jadval — garajga qo'shilmagan
 * guruhlar (boshqa odamlarning tekshirilgan mashinalari) bu yerda ko'rinmaydi, lekin tarixda qoladi.
 */
@Singleton
class GarageRepository @Inject constructor(
    private val dao: VehicleDao,
    private val serviceDao: ServiceDao,
    private val expenseDao: ExpenseDao,
    private val session: VehicleSession,
    private val photos: PhotoStore,
) {
    val garage: Flow<List<VehicleEntity>> = dao.observeGarage()

    /** Faol avtomobil (garajda faqat bittasi faol). */
    val active: Flow<VehicleEntity?> = garage.map { l -> l.firstOrNull { it.isActive } ?: l.firstOrNull() }

    /** Diagnostikada tekshirilgan, garajga qo'shilmagan guruhlar. */
    val others: Flow<List<VehicleEntity>> = dao.observeAll().map { l -> l.filter { !it.inGarage } }

    fun observe(id: Long): Flow<VehicleEntity?> = dao.observeById(id)
    suspend fun byId(id: Long): VehicleEntity? = dao.byId(id)
    suspend fun garageNow(): List<VehicleEntity> = garage.first()

    /** Bu VIN boshqa avtomobilga biriktirilganmi (diagnostika VIN bo'yicha guruhlaydi — takrorlanmasin). */
    suspend fun vinTaken(vin: String, exceptId: Long): Boolean = dao.byVin(vin)?.let { it.id != exceptId } ?: false

    /**
     * Saqlash. [edit] — formadagi maydonlar; [mileage] — joriy probeg (o'zgargan bo'lsa yoziladi).
     * Birinchi qo'shilgan avtomobil faol bo'ladi; yangi avtomobilga standart xizmat oraliqlari yoziladi.
     */
    suspend fun save(edit: VehicleEntity, mileage: Int?): Long {
        val now = System.currentTimeMillis()
        val name = edit.title.take(60)
        if (edit.id == 0L) {
            val id = dao.insert(
                edit.copy(
                    name = name, createdAt = now, lastSeen = now, inGarage = true, isActive = false,
                    profileId = edit.profileId ?: CarNames.guessProfile(edit.model),
                    lastKm = mileage?.toDouble(), lastKmAt = mileage?.let { now },
                ),
            )
            serviceDao.insertIntervals(Migrations.defaultIntervals(id))
            if (dao.garage().none { it.isActive }) dao.setActive(id)
            return id
        }
        val cur = dao.byId(edit.id) ?: return edit.id
        val kmChanged = mileage != null && mileage != cur.lastKm?.toInt()
        dao.update(
            cur.copy(
                name = name, brand = edit.brand, model = edit.model, year = edit.year, plate = edit.plate,
                color = edit.color, fuel = edit.fuel, fuel2 = edit.fuel2, vin = edit.vin ?: cur.vin,
                purchaseDate = edit.purchaseDate, photo = edit.photo, notes = edit.notes,
                profileId = cur.profileId ?: CarNames.guessProfile(edit.model),
                lastKm = if (kmChanged) mileage.toDouble() else cur.lastKm,
                lastKmAt = if (kmChanged) now else cur.lastKmAt,
            ),
        )
        if (cur.photo != edit.photo) photos.delete(cur.photo)
        return edit.id
    }

    suspend fun setActive(id: Long) = dao.setActive(id)

    /** Probegni qo'lda yangilash (kamroq qiymat ham — ekranda ogohlantiriladi). */
    suspend fun setMileage(id: Long, km: Int) = session.updateKm(id, km.toDouble(), force = true)

    /** Yozuv saqlanganda: probeg faqat oshgan bo'lsa yangilanadi. */
    suspend fun raiseMileage(id: Long, km: Int?) {
        if (km != null && km > 0) session.updateKm(id, km.toDouble())
    }

    /** Avtomobil va unga tegishli hamma narsa (tekshiruvlar, xizmat, yoqilg'i, xarajat, eslatma, rasmlar). */
    suspend fun delete(id: Long) {
        val photo = dao.byId(id)?.photo
        val receipts = expenseDao.observe(id).first().mapNotNull { it.receipt }
        session.delete(id)
        photos.delete(photo)
        receipts.forEach(photos::delete)
    }

    /** Diagnostika guruhini garajga qo'shish. */
    suspend fun addToGarage(id: Long) {
        val v = dao.byId(id) ?: return
        val bm = CarNames.brandModel(v.profileId)
        dao.update(v.copy(inGarage = true, brand = v.brand ?: bm?.first, model = v.model ?: bm?.second))
        serviceDao.insertIntervals(Migrations.defaultIntervals(id))
        if (dao.garage().none { it.isActive }) dao.setActive(id)
    }

    /** Garajdan olib tashlash: ma'lumotlar o'chmaydi, diagnostika tarixida qoladi. */
    suspend fun removeFromGarage(id: Long) {
        val wasActive = dao.byId(id)?.isActive == true
        dao.setInGarage(id, false)
        if (wasActive) {
            dao.setActive(-1)
            dao.garage().firstOrNull()?.let { dao.setActive(it.id) }
        }
    }
}
