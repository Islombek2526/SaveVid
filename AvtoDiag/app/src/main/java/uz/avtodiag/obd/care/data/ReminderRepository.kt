package uz.avtodiag.obd.care.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import uz.avtodiag.obd.care.logic.ReminderEvaluator
import uz.avtodiag.obd.care.logic.ReminderItem
import uz.avtodiag.obd.care.logic.ReminderSource
import uz.avtodiag.obd.care.model.ReminderType
import uz.avtodiag.obd.care.model.TriggerMode
import uz.avtodiag.obd.care.model.km
import uz.avtodiag.obd.data.db.ExpenseDao
import uz.avtodiag.obd.data.db.NotifyStateDao
import uz.avtodiag.obd.data.db.NotifyStateEntity
import uz.avtodiag.obd.data.db.ReminderDao
import uz.avtodiag.obd.data.db.ReminderEntity
import uz.avtodiag.obd.data.db.VehicleDao
import java.time.LocalDate
import uz.avtodiag.obd.care.logic.TireSeason
import uz.avtodiag.obd.care.logic.Dates
import java.time.MonthDay
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Eslatmalar: hujjat muddatlari va boshqalar (jadvalda) + xizmat oraliqlari, takrorlanadigan xarajatlar
 * va probeg eslatmasi (dinamik — nusxa saqlanmaydi, har safar hisoblanadi).
 */
@Singleton
class ReminderRepository @Inject constructor(
    private val dao: ReminderDao,
    private val notifyDao: NotifyStateDao,
    private val vehicles: VehicleDao,
    services: ServiceRepository,
    expenses: ExpenseDao,
    private val prefs: CarePrefs,
) {
    val items: Flow<List<ReminderItem>> = combine(
        combine(dao.observeAll(), vehicles.observeGarage(), services.allStatuses) { r, v, s -> Triple(r, v, s) },
        expenses.observeRecurring(),
        notifyDao.observeAll(),
        Ticker.every(),
    ) { (r, v, s), rec, states, now ->
        ReminderEvaluator.sorted(
            ReminderEvaluator.evaluate(
                ReminderEvaluator.Input(r, v, s, rec, states.associateBy { it.key }, now, LocalDate.now()),
            ),
        )
    }.distinctUntilChanged()

    /** Pastki menyudagi son: muddati o'tgan va 7 kun ichidagilar. */
    val badge: Flow<Int> = items.map { l -> l.count(ReminderEvaluator::countsForBadge) }.distinctUntilChanged()

    /** Fon tekshiruvi uchun bir martalik hisob. */
    suspend fun evaluateNow(): List<ReminderItem> = items.first()

    fun observe(id: Long): Flow<ReminderEntity?> = dao.observeById(id)
    suspend fun byId(id: Long): ReminderEntity? = dao.byId(id)
    suspend fun count(): Int = dao.count()

    /** Saqlash. Muddat o'zgarsa — bildirishnoma bosqichi va "keyinga qoldirish" tozalanadi. */
    suspend fun save(r: ReminderEntity): Long {
        val clean = r.copy(title = r.title?.trim()?.ifEmpty { null }, notes = r.notes?.trim()?.ifEmpty { null })
        if (r.id == 0L) return dao.insert(clean.copy(createdAt = System.currentTimeMillis()))
        val old = dao.byId(r.id)
        val changed = old == null || old.dueDate != r.dueDate || old.dueKm != r.dueKm || old.mode != r.mode ||
            old.remindDays != r.remindDays || old.remindKm != r.remindKm
        dao.update(if (changed) clean.copy(lastNotifiedKey = null, lastNotifiedAt = null, snoozedUntil = null) else clean)
        return r.id
    }

    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)

    /**
     * Shina mavsumi sanalari o'zgardi: eski mavsum sanasiga qo'yilgan (qo'lda o'zgartirilmagan)
     * shina eslatmalari shu yilning yangi sanasiga ko'chadi.
     */
    suspend fun applySeason(old: TireSeason, new: TireSeason) {
        dao.all().filter { it.type == ReminderType.SEASONAL_TIRES.name }.forEach { r ->
            val due = r.dueDate?.let(Dates::ofEpochDay) ?: return@forEach
            val moved = when (MonthDay.from(due)) {
                old.winter -> new.winter.atYear(due.year)
                old.summer -> new.summer.atYear(due.year)
                else -> null
            }
            if (moved != null && moved != due) save(r.copy(dueDate = moved.toEpochDay()))
        }
    }

    /** "Bajarildi" (eslatmalar jadvalidagilar uchun): takrorlansa — keyingi muddat, aks holda o'chiriladi. */
    suspend fun done(id: Long): ReminderEntity? {
        val r = dao.byId(id) ?: return null
        val next = ReminderEvaluator.done(r, vehicles.byId(r.vehicleId)?.km, LocalDate.now(), prefs.current().season)
        dao.update(next)
        return next
    }

    suspend fun snooze(item: ReminderItem, until: Long) {
        when (item.source) {
            ReminderSource.REMINDER -> item.reminder?.let { dao.snooze(it.id, until) }
            else -> {
                val st = notifyDao.get(item.key) ?: NotifyStateEntity(item.key)
                notifyDao.upsert(st.copy(snoozedUntil = until, lastKey = null))
            }
        }
    }

    suspend fun snoozeByKey(key: String, until: Long) {
        evaluateNow().firstOrNull { it.key == key }?.let { snooze(it, until) }
    }

    suspend fun unsnooze(item: ReminderItem) {
        when (item.source) {
            ReminderSource.REMINDER -> item.reminder?.let { dao.snooze(it.id, null) }
            else -> notifyDao.get(item.key)?.let { notifyDao.upsert(it.copy(snoozedUntil = null)) }
        }
    }

    suspend fun markNotified(item: ReminderItem, level: String, at: Long) {
        when (item.source) {
            ReminderSource.REMINDER -> item.reminder?.let { dao.markNotified(it.id, at, level) }
            else -> {
                val st = notifyDao.get(item.key) ?: NotifyStateEntity(item.key)
                notifyDao.upsert(st.copy(lastKey = level, lastNotifiedAt = at))
            }
        }
    }

    /** "Tezkor sozlash": bir nechta hujjat muddati bir yo'la (har biri 30, 7 va 1 kun oldin eslatadi). */
    suspend fun quickSetup(vehicleId: Long, dates: Map<ReminderType, LocalDate>) {
        val now = System.currentTimeMillis()
        dao.insertAll(
            dates.map { (type, date) ->
                ReminderEntity(
                    vehicleId = vehicleId, type = type.name, mode = TriggerMode.DATE.name, dueDate = date.toEpochDay(),
                    remindDays = DEFAULT_DAYS, createdAt = now,
                )
            },
        )
    }

    companion object {
        const val DEFAULT_DAYS = "30,7,1"
    }
}
