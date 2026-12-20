package uz.avtodiag.obd.care.ui

/** Garaj, xizmat, yoqilg'i, xarajat va eslatma ekranlari manzillari. */
object CareRoutes {
    const val GARAGE = "garage"
    const val CAR_EDIT = "car/edit?id={id}"
    const val CAR = "car/{id}"
    fun carEdit(id: Long = 0) = "car/edit?id=$id"
    fun car(id: Long) = "car/$id"

    const val SERVICE = "service"
    const val SERVICE_HISTORY = "service/history/{vehicleId}?group={group}"
    const val SERVICE_EDIT = "service/edit?vehicleId={vehicleId}&id={id}&types={types}"
    const val SERVICE_INTERVALS = "service/intervals/{vehicleId}"
    fun serviceHistory(vehicleId: Long, group: String = "") = "service/history/$vehicleId?group=$group"
    fun serviceEdit(vehicleId: Long, id: Long = 0, types: String = "") = "service/edit?vehicleId=$vehicleId&id=$id&types=$types"
    fun serviceIntervals(vehicleId: Long) = "service/intervals/$vehicleId"

    const val MONEY = "money"
    const val FUEL_EDIT = "fuel/edit?vehicleId={vehicleId}&id={id}"
    const val FUEL_HISTORY = "fuel/history/{vehicleId}"
    const val FUEL_STATS = "fuel/stats/{vehicleId}"
    const val FUEL_TRIP = "fuel/trip/{vehicleId}"
    fun fuelEdit(vehicleId: Long, id: Long = 0) = "fuel/edit?vehicleId=$vehicleId&id=$id"
    fun fuelHistory(vehicleId: Long) = "fuel/history/$vehicleId"
    fun fuelStats(vehicleId: Long) = "fuel/stats/$vehicleId"
    fun fuelTrip(vehicleId: Long) = "fuel/trip/$vehicleId"

    const val EXPENSE_EDIT = "expense/edit?vehicleId={vehicleId}&id={id}&category={category}&copyOf={copyOf}"
    const val EXPENSE_ALL = "expense/all?vehicleId={vehicleId}&category={category}&from={from}&to={to}"
    const val EXPENSE_REPORT = "expense/report?vehicleId={vehicleId}"
    fun expenseEdit(vehicleId: Long, id: Long = 0, category: String = "", copyOf: Long = 0) =
        "expense/edit?vehicleId=$vehicleId&id=$id&category=$category&copyOf=$copyOf"
    /** [range] — boshlang'ich davr (epochDay; -1 — chegara yo'q). */
    fun expenseAll(vehicleId: Long?, category: String = "", range: uz.avtodiag.obd.care.logic.DateRange? = null) =
        "expense/all?vehicleId=${vehicleId ?: 0}&category=$category" +
            "&from=${range?.from?.toEpochDay() ?: -1}&to=${range?.to?.toEpochDay() ?: -1}"
    fun expenseReport(vehicleId: Long?) = "expense/report?vehicleId=${vehicleId ?: 0}"

    const val REMINDERS = "reminders"
    const val REMINDER_EDIT = "reminder/edit?vehicleId={vehicleId}&id={id}&type={type}"
    const val REMINDER = "reminder/view/{key}"
    const val REMINDER_QUICK = "reminder/quick/{vehicleId}"
    fun reminderEdit(vehicleId: Long, id: Long = 0, type: String = "") = "reminder/edit?vehicleId=$vehicleId&id=$id&type=$type"
    /** [key] — ReminderItem.key ("rem:12", "svc:3:OIL", "exp:5", "km:3"). */
    fun reminder(key: String) = "reminder/view/" + android.net.Uri.encode(key)
    fun reminderQuick(vehicleId: Long) = "reminder/quick/$vehicleId"

    const val NOTIF_GUIDE = "notif_guide"
    const val PRIVACY = "privacy"
    const val ONBOARDING = "onboarding"
}
