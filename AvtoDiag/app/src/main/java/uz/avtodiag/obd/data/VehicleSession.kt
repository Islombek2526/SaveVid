package uz.avtodiag.obd.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uz.avtodiag.obd.care.logic.CareLimits
import uz.avtodiag.obd.care.model.CarNames
import uz.avtodiag.obd.data.db.Migrations
import uz.avtodiag.obd.data.db.ServiceDao
import uz.avtodiag.obd.data.db.VehicleDao
import uz.avtodiag.obd.data.db.VehicleEntity
import uz.avtodiag.obd.data.settings.SettingsRepository
import uz.avtodiag.obd.modules.VehicleProfiles
import uz.avtodiag.obd.obd.VinDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Bu qaysi mashina?" savoli. [knownVin] — adapterdan o'qilgan VIN (bo'lsa),
 * [profileId] — yangi guruh uchun taklif qilinadigan model.
 */
data class VehicleQuestion(
    val knownVin: String?,
    val suggestedName: String,
    val candidates: List<VehicleEntity>,
    val profileId: String,
    /** Garaj bo'sh bo'lsa — "Garajimga qo'shish" sukut bo'yicha belgilangan. */
    val garageEmpty: Boolean = false,
)

/**
 * Hozir ulangan mashina. Ulanishda VIN o'qiladi: avval tekshirilgan bo'lsa — o'sha guruh avtomatik tanlanadi,
 * aks holda foydalanuvchidan so'raladi (javob berilmasa — yangi guruh yaratiladi).
 *
 * Har bir guruh o'z modelini saqlaydi: mashina tanlanganda Sozlamalardagi model shu mashinanikiga
 * almashadi — modelni har ekranda qayta tanlash shart emas.
 */
@Singleton
class VehicleSession @Inject constructor(
    private val dao: VehicleDao,
    private val serviceDao: ServiceDao,
    private val settings: SettingsRepository,
) {
    private val lock = Mutex()
    private val _current = MutableStateFlow<VehicleEntity?>(null)
    val current: StateFlow<VehicleEntity?> = _current.asStateFlow()

    private val _question = MutableStateFlow<VehicleQuestion?>(null)
    val question: StateFlow<VehicleQuestion?> = _question.asStateFlow()

    val all = dao.observeAll()

    /**
     * Faol mashina: ulangan bo'lsa — joriy, aks holda garajda tanlangani, u ham bo'lmasa oxirgi ko'rilgani.
     * Har doim bazadagi yangi nusxa qaytadi (masalan, probeg yangilangandan keyin).
     */
    val active: Flow<VehicleEntity?> = combine(_current, all) { cur, list ->
        cur?.let { c -> list.firstOrNull { it.id == c.id } }
            ?: list.firstOrNull { it.inGarage && it.isActive }
            ?: list.firstOrNull()
    }

    private fun validVin(vin: String?) = vin?.takeIf { VinDecoder.isValidFormat(it) }

    private suspend fun defaultName(vin: String?): String {
        val profile = VehicleProfiles.byId(settings.current().vehicleProfileId)
        val tail = vin?.takeLast(6) ?: SimpleDateFormat("dd.MM HH:mm", Locale.US).format(Date())
        return "${profile.name.substringBefore(" (")} · $tail"
    }

    /** Mashina joriy bo'ladi; uning modeli Sozlamalarga o'tadi (modeli yo'q eski guruhga — hozirgi model yoziladi). */
    private suspend fun makeCurrentLocked(id: Long) {
        val e = dao.byId(id) ?: return
        val pid = e.profileId?.takeIf { p -> VehicleProfiles.ALL.any { it.id == p } }
        if (pid != null) {
            if (settings.current().vehicleProfileId != pid) settings.setVehicleProfile(pid)
        } else {
            dao.setProfile(id, settings.current().vehicleProfileId)
        }
        // Garajdagi mashinaga ulanildi — garajda ham u tanlanadi
        if (e.inGarage && !e.isActive) dao.setActive(id)
        _current.value = dao.byId(id)
    }

    /** Adapter ulangach chaqiriladi. */
    suspend fun onConnected(vin: String?) = lock.withLock {
        val v = validVin(vin)
        val cur = _current.value
        // Qayta ulanish (aloqa uzilib, yana tiklangan): VIN o'qilmadi yoki o'sha mashina — qayta so'ramaymiz.
        // Joriy guruhda VIN yo'q, endi esa VIN o'qildi — bu boshqa mashina bo'lishi mumkin, shuning uchun
        // VIN'ni o'zimiz biriktirmaymiz: quyida so'raladi (joriy guruh ro'yxatda birinchi turadi).
        if (cur != null && (v == null || cur.vin == v)) return@withLock
        val found = v?.let { dao.byVin(it) }
        if (found != null) {
            dao.touch(found.id, System.currentTimeMillis())
            makeCurrentLocked(found.id)
            _question.value = null
            return@withLock
        }
        _current.value = null
        // VIN bo'yicha topilmadi: VIN'i yo'q guruhlar ham nomzod (masalan, eski mashina VIN bermagan)
        val candidates = dao.all().filter { v == null || it.vin == null }
            .sortedByDescending { it.id == cur?.id }
        _question.value = VehicleQuestion(
            v, defaultName(v), candidates, settings.current().vehicleProfileId, garageEmpty = dao.garage().isEmpty(),
        )
    }

    /** Foydalanuvchi mavjud guruhni tanladi. */
    suspend fun chooseExisting(id: Long) = lock.withLock {
        val q = _question.value
        val e = dao.byId(id) ?: return@withLock
        if (e.vin == null && q?.knownVin != null && dao.byVin(q.knownVin) == null) dao.setVin(id, q.knownVin)
        dao.touch(id, System.currentTimeMillis())
        makeCurrentLocked(id)
        _question.value = null
    }

    /**
     * Yangi guruh (savol yopilganda ham shu chaqiriladi). [profileId] — tanlangan model,
     * [inGarage] — "Garajimga qo'shish" (null — garaj bo'sh bo'lsagina).
     */
    suspend fun createNew(name: String?, profileId: String? = null, inGarage: Boolean? = null) = lock.withLock {
        val q = _question.value
        createLocked(
            name?.takeIf { it.isNotBlank() } ?: q?.suggestedName ?: defaultName(q?.knownVin),
            q?.knownVin,
            profileId ?: q?.profileId,
            inGarage,
        )
        _question.value = null
    }

    private suspend fun createLocked(name: String, vin: String?, profileId: String? = null, inGarage: Boolean? = null): VehicleEntity {
        val now = System.currentTimeMillis()
        val pid = profileId ?: settings.current().vehicleProfileId
        val garage = inGarage ?: dao.garage().isEmpty()
        val bm = CarNames.brandModel(pid)
        val e = VehicleEntity(
            name = name.trim(), vin = vin, profileId = pid, createdAt = now, lastSeen = now,
            brand = bm?.first, model = bm?.second, inGarage = garage,
        )
        val id = dao.insert(e)
        serviceDao.insertIntervals(Migrations.defaultIntervals(id))
        makeCurrentLocked(id)
        return _current.value ?: e.copy(id = id)
    }

    /**
     * Tekshiruv saqlanayotganda guruh: hozirgi mashina; bo'lmasa VIN bo'yicha;
     * u ham bo'lmasa — yangi guruh (savol hali javobsiz bo'lsa, u yopiladi).
     */
    suspend fun idForSave(vin: String?): Long = lock.withLock {
        _current.value?.let { cur ->
            val v = validVin(vin)
            // Bu VIN boshqa guruhda bo'lmasa, joriy guruhga biriktiramiz (takroriy VIN'li guruhlar bo'lmasin)
            if (cur.vin == null && v != null && dao.byVin(v) == null) {
                dao.setVin(cur.id, v)
                _current.value = dao.byId(cur.id)
            }
            return@withLock cur.id
        }
        validVin(vin)?.let { v ->
            dao.byVin(v)?.let {
                makeCurrentLocked(it.id)
                _question.value = null
                return@withLock it.id
            }
        }
        val q = _question.value
        val created = createLocked(q?.suggestedName ?: defaultName(validVin(vin)), validVin(vin) ?: q?.knownVin, q?.profileId)
        _question.value = null
        created.id
    }

    fun onDisconnected() {
        _current.value = null
        _question.value = null
    }

    /** Zaxiradan tiklangandan keyin id lar boshqacha bo'lishi mumkin: keyingi saqlashda guruh VIN bo'yicha qayta topiladi. */
    fun forgetCurrent() {
        _current.value = null
    }

    /**
     * Model bir joyda tanlanadi (Sozlamalar): global qiymat va faol mashina guruhi birga yangilanadi.
     */
    suspend fun setProfile(profileId: String) = lock.withLock {
        settings.setVehicleProfile(profileId)
        val target = _current.value?.id ?: dao.all().firstOrNull()?.id ?: return@withLock
        dao.setProfile(target, profileId)
        if (_current.value?.id == target) _current.value = dao.byId(target)
    }

    /** Joriy probeg (texnik xizmat uchun): faqat oshgan bo'lsa yoziladi. */
    suspend fun updateKm(vehicleId: Long, km: Double, force: Boolean = false) = lock.withLock {
        val e = dao.byId(vehicleId) ?: return@withLock
        if (!force && e.lastKm != null && km <= e.lastKm) return@withLock
        dao.setKm(vehicleId, km, System.currentTimeMillis())
        if (_current.value?.id == vehicleId) _current.value = dao.byId(vehicleId)
    }

    /** Ulangan mashinaga probeg (panel yoki blokdan): faqat oshgan va aqlga sig'adigan bo'lsa yoziladi. */
    suspend fun recordKm(km: Double) {
        if (km !in 1.0..CareLimits.MAX_KM.toDouble()) return
        val id = _current.value?.id ?: return
        updateKm(id, km)
    }

    suspend fun rename(id: Long, name: String) {
        dao.setName(id, name.trim())
        if (_current.value?.id == id) _current.value = dao.byId(id)
    }

    suspend fun delete(id: Long) {
        dao.deleteWithSessions(id)
        if (_current.value?.id == id) _current.value = null
    }

    suspend fun moveSession(sessionId: Long, vehicleId: Long?) = dao.moveSession(sessionId, vehicleId)
}
