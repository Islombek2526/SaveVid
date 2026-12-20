package uz.avtodiag.obd.care.logic

import uz.avtodiag.obd.care.model.ExpenseCategory
import uz.avtodiag.obd.care.model.ReminderType
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.care.model.TriggerMode
import uz.avtodiag.obd.data.db.ExpenseEntity
import uz.avtodiag.obd.data.db.NotifyStateEntity
import uz.avtodiag.obd.data.db.ReminderEntity
import uz.avtodiag.obd.data.db.VehicleEntity
import java.time.LocalDate
import java.time.MonthDay

enum class ReminderState { OVERDUE, SOON, OK }

enum class ReminderSource { REMINDER, SERVICE, EXPENSE, MILEAGE }

/**
 * Eslatmalar ekrani va bildirishnomalar uchun bitta yozuv. Uch manbadan yig'iladi: eslatmalar jadvali,
 * xizmat oraliqlari holati va takrorlanadigan xarajatlar (+ probegni yangilash eslatmasi).
 * [notifyKey] null bo'lmasa — hozir bildirishnoma yuborish kerak (shu bosqich bilan).
 */
data class ReminderItem(
    val key: String,
    val source: ReminderSource,
    val vehicleId: Long,
    val type: ReminderType,
    val reminder: ReminderEntity? = null,
    val serviceType: ServiceType? = null,
    val expense: ExpenseEntity? = null,
    val title: String? = null,
    val dueDate: LocalDate? = null,
    val dueKm: Int? = null,
    val daysLeft: Int? = null,
    val kmLeft: Int? = null,
    val state: ReminderState,
    val snoozedUntil: Long? = null,
    val enabled: Boolean = true,
    val progress: Double? = null,
    val notifyKey: String? = null,
) {
    val snoozed: Boolean get() = snoozedUntil != null
}

/** Mavsumiy shina: qishki va yozgi almashtirish sanalari (standart — 15-noyabr va 15-mart). */
data class TireSeason(val winter: MonthDay = MonthDay.of(11, 15), val summer: MonthDay = MonthDay.of(3, 15)) {
    /** [after] dan keyingi (u kun kirmaydi) eng yaqin almashtirish sanasi. */
    fun nextAfter(after: LocalDate): LocalDate {
        val candidates = listOf(after.year, after.year + 1).flatMap { y -> listOf(winter.atYear(y), summer.atYear(y)) }
        return candidates.filter { it.isAfter(after) }.min()
    }

    /** Sana qishki almashtirish sanasiga yaqinroqmi (yilni aylana deb hisoblab). */
    fun isWinter(d: LocalDate): Boolean {
        fun dist(m: MonthDay): Int {
            val diff = kotlin.math.abs(m.atYear(2001).dayOfYear - MonthDay.from(d).atYear(2001).dayOfYear)
            return minOf(diff, 365 - diff)
        }
        return dist(winter) <= dist(summer)
    }
}

object ReminderEvaluator {
    /** "Yaqin" chegarasi: 30 kun yoki (km eslatmasi bo'lmasa) 1000 km. */
    const val SOON_DAYS = 30
    const val SOON_KM = 1000
    /** Badge: muddati o'tgan va 7 kun ichidagilar. */
    const val BADGE_DAYS = 7
    /** Muddati o'tgan bo'lsa — shu kunda bir marta qayta eslatiladi. */
    const val OVERDUE_REPEAT_DAYS = 7
    /** Probeg shuncha kundan beri yangilanmagan bo'lsa — eslatma. */
    const val MILEAGE_STALE_DAYS = 7
    private const val DAY_MS = 86_400_000L

    /** Takrorlanadigan xarajat uchun standart eslatish kunlari. */
    val EXPENSE_DAYS = listOf(7, 1, 0)

    fun parseDays(s: String?): List<Int> =
        s.orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 0..365 }.distinct().sorted()

    data class Input(
        val reminders: List<ReminderEntity>,
        val vehicles: List<VehicleEntity>,
        /** vehicleId → yoqilgan oraliqlar holati. */
        val services: Map<Long, List<ServiceStatus>>,
        val recurring: List<ExpenseEntity>,
        val states: Map<String, NotifyStateEntity>,
        val now: Long,
        val today: LocalDate,
    )

    fun evaluate(input: Input): List<ReminderItem> {
        val byId = input.vehicles.associateBy { it.id }
        val out = mutableListOf<ReminderItem>()
        input.reminders.forEach { r ->
            val v = byId[r.vehicleId] ?: return@forEach
            out += fromReminder(r, v.lastKm?.toInt(), input.now, input.today)
        }
        input.services.forEach { (vid, list) ->
            if (byId[vid] == null) return@forEach
            // Xizmat bo'limida hammasi ko'rinadi; bu yerda — faqat yaqinlashgan va muddati o'tganlari
            list.filter { it.state == ServiceState.OVERDUE || it.state == ServiceState.SOON }
                .forEach { out += fromService(vid, it, input.states, input.now) }
        }
        activeRecurring(input.recurring).forEach { e ->
            if (byId[e.vehicleId] == null) return@forEach
            out += fromExpense(e, input.states, input.now, input.today)
        }
        input.vehicles.filter { it.inGarage }.forEach { v ->
            mileageNudge(v, input)?.let { out += it }
        }
        return out
    }

    // ---- Eslatmalar jadvali ----

    fun fromReminder(r: ReminderEntity, currentKm: Int?, now: Long, today: LocalDate): ReminderItem {
        val mode = TriggerMode.of(r.mode)
        val dueDate = if (mode.usesDate) r.dueDate?.let(Dates::ofEpochDay) else null
        val dueKm = if (mode.usesKm) r.dueKm else null
        val daysLeft = dueDate?.let { Dates.daysBetween(today, it) }
        val kmLeft = if (dueKm != null && currentKm != null) dueKm - currentKm else null
        val soonKm = r.remindKm ?: SOON_KM
        val state = when {
            (daysLeft != null && daysLeft < 0) || (kmLeft != null && kmLeft < 0) -> ReminderState.OVERDUE
            (daysLeft != null && daysLeft <= SOON_DAYS) || (kmLeft != null && kmLeft <= soonKm) -> ReminderState.SOON
            else -> ReminderState.OK
        }
        val snoozed = r.snoozedUntil?.takeIf { it > now }
        val progress = dateProgress(dueDate, r.repeatMonths, epochDayOfMillis(r.createdAt), today)
            ?: kmProgress(kmLeft, r.repeatKm ?: soonKm.coerceAtLeast(1))
        val notify = if (!r.enabled || snoozed != null) null else {
            val level = level(daysLeft, kmLeft, parseDays(r.remindDays), r.remindKm)
            dedupe(level, r.lastNotifiedKey, r.lastNotifiedAt, now)
        }
        return ReminderItem(
            key = "rem:${r.id}", source = ReminderSource.REMINDER, vehicleId = r.vehicleId, type = ReminderType.of(r.type),
            reminder = r, serviceType = r.serviceType?.let { ServiceType.of(it) }, title = r.title,
            dueDate = dueDate, dueKm = dueKm, daysLeft = daysLeft, kmLeft = kmLeft, state = state,
            snoozedUntil = snoozed, enabled = r.enabled, progress = progress, notifyKey = notify,
        )
    }

    /** Bildirishnoma bosqichi: muddati o'tgan → "od"/"okm", kunlar chegarasi → "d7", km chegarasi → "k". */
    fun level(daysLeft: Int?, kmLeft: Int?, days: List<Int>, remindKm: Int?): String? {
        if (daysLeft != null && daysLeft < 0) return "od"
        if (kmLeft != null && kmLeft < 0) return "okm"
        val d = daysLeft?.let { left -> days.firstOrNull { left <= it } }
        if (d != null) return "d$d"
        if (kmLeft != null && remindKm != null && kmLeft <= remindKm) return "k"
        return null
    }

    /** Bir xil bosqich qayta yuborilmaydi; muddati o'tganlar haftada bir marta qayta eslatiladi. */
    fun dedupe(level: String?, lastKey: String?, lastAt: Long?, now: Long): String? = when {
        level == null -> null
        level != lastKey -> level
        level.startsWith("o") && (lastAt == null || now - lastAt >= OVERDUE_REPEAT_DAYS * DAY_MS) -> level
        else -> null
    }

    private fun dateProgress(due: LocalDate?, repeatMonths: Int?, created: LocalDate, today: LocalDate): Double? {
        due ?: return null
        val start = repeatMonths?.takeIf { it > 0 }?.let { due.minusMonths(it.toLong()) } ?: created
        val total = Dates.daysBetween(start, due)
        if (total <= 0) return if (today.isBefore(due)) 0.0 else 1.0 + Dates.daysBetween(due, today) / 30.0
        return Dates.daysBetween(start, today).toDouble() / total
    }

    private fun kmProgress(kmLeft: Int?, window: Int): Double? =
        kmLeft?.let { 1.0 - it.toDouble() / window }

    // ---- Xizmat oraliqlari (dinamik) ----

    fun serviceKey(vehicleId: Long, type: ServiceType) = "svc:$vehicleId:${type.name}"

    private fun fromService(vid: Long, s: ServiceStatus, states: Map<String, NotifyStateEntity>, now: Long): ReminderItem {
        val key = serviceKey(vid, s.type)
        val st = states[key]
        val snoozed = st?.snoozedUntil?.takeIf { it > now }
        val state = when (s.state) {
            ServiceState.OVERDUE -> ReminderState.OVERDUE
            ServiceState.SOON -> ReminderState.SOON
            else -> ReminderState.OK
        }
        val level = when (state) {
            ReminderState.OVERDUE -> "od"
            ReminderState.SOON -> "soon"
            ReminderState.OK -> null
        }
        return ReminderItem(
            key = key, source = ReminderSource.SERVICE, vehicleId = vid, type = ReminderType.SERVICE,
            serviceType = s.type, dueDate = s.dueDate, dueKm = s.dueKm, daysLeft = s.daysLeft, kmLeft = s.kmLeft,
            state = state, snoozedUntil = snoozed, progress = s.used,
            notifyKey = if (snoozed != null) null else dedupe(level, st?.lastKey, st?.lastNotifiedAt, now),
        )
    }

    // ---- Takrorlanadigan xarajatlar (dinamik) ----

    fun expenseKey(id: Long) = "exp:$id"

    private fun seriesKey(e: ExpenseEntity) =
        "${e.vehicleId}|${ExpenseCategory.of(e.category).name}|${e.title.orEmpty().trim().lowercase()}"

    /** Har bir seriyadan (mashina + turkum + nom) faqat eng oxirgi to'lov: undan keyingisi kutiladi. */
    fun activeRecurring(list: List<ExpenseEntity>): List<ExpenseEntity> =
        list.filter { it.recurring && (it.recurrenceMonths ?: 0) > 0 }
            .groupBy(::seriesKey)
            .map { (_, l) -> l.maxWith(compareBy({ it.date }, { it.id })) }

    fun nextPayment(e: ExpenseEntity): LocalDate? =
        e.recurrenceMonths?.takeIf { it > 0 }?.let { Dates.ofEpochDay(e.date).plusMonths(it.toLong()) }

    private fun fromExpense(e: ExpenseEntity, states: Map<String, NotifyStateEntity>, now: Long, today: LocalDate): ReminderItem {
        val due = nextPayment(e)
        val daysLeft = due?.let { Dates.daysBetween(today, it) }
        val key = expenseKey(e.id)
        val st = states[key]
        val snoozed = st?.snoozedUntil?.takeIf { it > now }
        val state = when {
            daysLeft != null && daysLeft < 0 -> ReminderState.OVERDUE
            daysLeft != null && daysLeft <= SOON_DAYS -> ReminderState.SOON
            else -> ReminderState.OK
        }
        val level = level(daysLeft, null, EXPENSE_DAYS, null)
        return ReminderItem(
            key = key, source = ReminderSource.EXPENSE, vehicleId = e.vehicleId, type = ReminderType.RECURRING_EXPENSE,
            expense = e, title = e.title, dueDate = due, daysLeft = daysLeft, state = state, snoozedUntil = snoozed,
            progress = dateProgress(due, e.recurrenceMonths, Dates.ofEpochDay(e.date), today),
            notifyKey = if (snoozed != null) null else dedupe(level, st?.lastKey, st?.lastNotifiedAt, now),
        )
    }

    // ---- Probegni yangilash ----

    fun mileageKey(vehicleId: Long) = "km:$vehicleId"

    /**
     * Probeg bo'yicha kuzatuv bor (km oralig'i va kamida bitta yozuv yoki "oxirgi marta" probegi, yoki km bo'yicha
     * eslatma), lekin probeg 7 kundan beri yangilanmagan — eslatma. Ma'lumoti yo'q mashinalarga yuborilmaydi.
     */
    private fun mileageNudge(v: VehicleEntity, input: Input): ReminderItem? {
        val usesKm = input.services[v.id].orEmpty().any { (it.interval.intervalKm ?: 0) > 0 && it.lastKm != null } ||
            input.reminders.any { it.vehicleId == v.id && it.enabled && TriggerMode.of(it.mode).usesKm }
        if (!usesKm) return null
        val staleDays = v.lastKmAt?.let { ((input.now - it) / DAY_MS).toInt() }
        if (staleDays != null && staleDays < MILEAGE_STALE_DAYS) return null
        val key = mileageKey(v.id)
        val st = input.states[key]
        val snoozed = st?.snoozedUntil?.takeIf { it > input.now }
        val due = st?.lastNotifiedAt == null || input.now - st.lastNotifiedAt >= MILEAGE_STALE_DAYS * DAY_MS
        return ReminderItem(
            key = key, source = ReminderSource.MILEAGE, vehicleId = v.id, type = ReminderType.MILEAGE_UPDATE,
            daysLeft = staleDays?.let { -it }, state = ReminderState.SOON, snoozedUntil = snoozed,
            notifyKey = if (snoozed == null && due) "km" else null,
        )
    }

    // ---- Badge va guruhlar ----

    fun countsForBadge(i: ReminderItem): Boolean {
        if (!i.enabled || i.snoozed || i.source == ReminderSource.MILEAGE) return false
        if (i.state == ReminderState.OVERDUE) return true
        val soonKm = i.reminder?.remindKm ?: 500
        return (i.daysLeft != null && i.daysLeft <= BADGE_DAYS) || (i.kmLeft != null && i.kmLeft <= soonKm)
    }

    /** Ro'yxat tartibi: muddati o'tgan, yaqin, keyinroq; ichida eng yaqini birinchi. */
    fun sorted(items: List<ReminderItem>): List<ReminderItem> =
        items.sortedWith(
            compareBy<ReminderItem>({ !it.enabled }, { it.state.ordinal })
                .thenBy { it.daysLeft ?: Int.MAX_VALUE }
                .thenBy { it.kmLeft ?: Int.MAX_VALUE },
        )

    // ---- "Bajarildi" ----

    /**
     * Bajarilgan eslatma: takrorlanadigan bo'lsa — keyingi muddat (muddatdan oldin bajarilsa — muddatdan,
     * kechiksa — bugundan hisoblanadi), mavsumiy shina — keyingi mavsum, aks holda o'chiriladi.
     */
    fun done(r: ReminderEntity, currentKm: Int?, today: LocalDate, season: TireSeason): ReminderEntity {
        val type = ReminderType.of(r.type)
        val due = r.dueDate?.let(Dates::ofEpochDay)
        val base = if (due != null && due.isAfter(today)) due else today
        val cleared = r.copy(snoozedUntil = null, lastNotifiedKey = null, lastNotifiedAt = null)
        if (type == ReminderType.SEASONAL_TIRES) {
            return cleared.copy(dueDate = season.nextAfter(base).toEpochDay(), enabled = true)
        }
        val months = r.repeatMonths?.takeIf { it > 0 }
        val kmStep = r.repeatKm?.takeIf { it > 0 }
        if (months == null && kmStep == null) return cleared.copy(enabled = false)
        return cleared.copy(
            dueDate = if (months != null) base.plusMonths(months.toLong()).toEpochDay() else r.dueDate,
            dueKm = if (kmStep != null) maxOf(currentKm ?: 0, r.dueKm ?: 0) + kmStep else r.dueKm,
            enabled = true,
        )
    }
}

/** Yaratilgan vaqt (millisekund) — kun aniqligida (UTC; progress uchun yetarli). */
private fun epochDayOfMillis(ms: Long): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(ms, 86_400_000L))
