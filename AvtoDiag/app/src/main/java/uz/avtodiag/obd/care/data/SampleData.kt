package uz.avtodiag.obd.care.data

import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.ExpenseCategory
import uz.avtodiag.obd.care.model.PaymentMethod
import uz.avtodiag.obd.care.model.ReminderType
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.care.model.TriggerMode
import uz.avtodiag.obd.data.db.ExpenseEntity
import uz.avtodiag.obd.data.db.FuelRecordEntity
import uz.avtodiag.obd.data.db.ReminderEntity
import uz.avtodiag.obd.data.db.VehicleEntity
import java.time.LocalDate
import java.time.ZoneId
import java.util.Random
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

/**
 * Sinov uchun namuna ma'lumotlar — faqat debug yig'ilmasidagi sozlamalarda ko'rinadi.
 * Ikki avtomobil: benzin+metanli Spark (3 oyda ~20 ta quyish, xizmatlar, xarajatlar, eslatmalar)
 * va benzinli Cobalt. Qiymatlar har safar bir xil (tasodif urug'i qat'iy), ekranlarni tekshirish oson.
 * Narxlar taxminiy — faqat ko'rinishni sinash uchun.
 */
@Singleton
class SampleData @Inject constructor(
    private val garage: GarageRepository,
    private val fuel: FuelLogRepository,
    private val services: ServiceRepository,
    private val expenses: ExpenseRepository,
    private val reminders: ReminderRepository,
) {
    suspend fun add(today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()) {
        val rnd = Random(SEED)
        val startKm = 61_200
        val spark = garage.save(
            car("Chevrolet", "Spark", 2019, "01 A 123 BC", "Oq", CarFuel.PETROL, CarFuel.CNG),
            startKm,
        )
        val cobalt = garage.save(car("Chevrolet", "Cobalt", 2021, "10 B 456 CD", "Kumush", CarFuel.PETROL, null), 38_400)

        // ---- Yoqilg'i: Spark — 3 oylik benzin va metan, Cobalt — oyiga bir-ikki marta benzin ----
        val sparkFills = sparkFuel(spark, startKm, today, zone, rnd)
        sparkFills.forEach { fuel.save(it) }
        val km = sparkFills.maxOf { it.mileage }
        var ck = 38_400
        for (d in listOf(80L, 58L, 37L, 15L)) {
            ck += 420 + rnd.nextInt(60)
            fuel.save(fill(cobalt, CarFuel.PETROL, today.minusDays(d), 10, ck, round1(420 * 8.6 / 100), 11_600.0, zone))
        }

        // ---- Xizmatlar ----
        services.add(spark, visit(listOf(ServiceType.OIL, ServiceType.OIL_FILTER), today.minusDays(70), startKm + 300, 280_000, 60_000, "Ravon servis"))
        services.add(spark, visit(listOf(ServiceType.AIR_FILTER, ServiceType.CABIN_FILTER), today.minusDays(70), startKm + 300, 120_000, 0, "Ravon servis"))
        services.add(spark, visit(listOf(ServiceType.BRAKE_PADS), today.minusDays(160), startKm - 2_900, 250_000, 80_000, null))
        services.add(spark, visit(listOf(ServiceType.SPARK_PLUGS), today.minusDays(400), startKm - 14_000, 160_000, 40_000, null))
        services.add(spark, visit(listOf(ServiceType.GAS_EQUIPMENT), today.minusDays(200), startKm - 4_500, 90_000, 70_000, "Gaz ustasi"))
        services.add(cobalt, visit(listOf(ServiceType.OIL, ServiceType.OIL_FILTER), today.minusDays(120), 36_900, 420_000, 60_000, null))

        // ---- Boshqa xarajatlar (16 ta) ----
        val osagoDay = today.minusDays(150)
        listOf(
            expense(spark, ExpenseCategory.INSURANCE, "OSAGO polisi", 230_000, osagoDay, recurringMonths = 12),
            expense(spark, ExpenseCategory.WASH, "Avtoyuvish", 30_000, today.minusDays(84)),
            expense(spark, ExpenseCategory.WASH, "Avtoyuvish", 30_000, today.minusDays(55)),
            expense(spark, ExpenseCategory.WASH, "Avtoyuvish", 35_000, today.minusDays(26)),
            expense(spark, ExpenseCategory.WASH, "Avtoyuvish", 35_000, today.minusDays(4)),
            expense(spark, ExpenseCategory.PARKING, "Avtoturargoh", 5_000, today.minusDays(61)),
            expense(spark, ExpenseCategory.PARKING, "Avtoturargoh", 5_000, today.minusDays(33)),
            expense(spark, ExpenseCategory.PARKING, "Avtoturargoh", 8_000, today.minusDays(9)),
            expense(spark, ExpenseCategory.FINE, "Tezlikni oshirish", 340_000, today.minusDays(47), PaymentMethod.TRANSFER),
            expense(spark, ExpenseCategory.TAX, "Transport solig'i", 150_000, today.minusDays(75), PaymentMethod.TRANSFER),
            expense(spark, ExpenseCategory.ACCESSORIES, "Telefon ushlagich", 85_000, today.minusDays(40)),
            expense(spark, ExpenseCategory.TIRES, "Qishki shinalar (4 dona)", 1_800_000, today.minusDays(35), PaymentMethod.CARD),
            expense(spark, ExpenseCategory.REPAIR, "Old amortizatorlar", 600_000, today.minusDays(20), PaymentMethod.CARD),
            expense(spark, ExpenseCategory.INSPECTION, "Texnik ko'rik", 120_000, today.minusDays(340)),
            expense(cobalt, ExpenseCategory.INSURANCE, "OSAGO polisi", 260_000, today.minusDays(360), recurringMonths = 12),
            expense(cobalt, ExpenseCategory.WASH, "Avtoyuvish", 40_000, today.minusDays(12)),
        ).forEach { expenses.save(it) }

        // ---- Eslatmalar: biri yaqin, biri uzoq, biri probeg bo'yicha ----
        listOf(
            reminder(spark, ReminderType.INSPECTION, today.plusDays(25), null),
            reminder(spark, ReminderType.GAS_CYLINDER, today.plusDays(75), null),
            reminder(spark, ReminderType.BATTERY_CHECK, null, km + 1_500),
            reminder(cobalt, ReminderType.TINT_PERMIT, today.plusDays(5), null),
        ).forEach { reminders.save(it) }
        garage.setActive(spark)
    }

    private fun car(brand: String, model: String, year: Int, plate: String, color: String, f1: CarFuel, f2: CarFuel?) =
        VehicleEntity(
            name = "$brand $model", vin = null, profileId = null, createdAt = 0, lastSeen = 0,
            brand = brand, model = model, year = year, plate = plate, color = color, fuel = f1.name, fuel2 = f2?.name,
        )

    private fun visit(types: List<ServiceType>, date: LocalDate, km: Int, parts: Long, labor: Long, center: String?) =
        ServiceVisit(types, null, date, km, parts, labor.takeIf { it > 0 }, null, center, null)

    private fun expense(
        vehicleId: Long, c: ExpenseCategory, title: String, amount: Long, date: LocalDate,
        pay: PaymentMethod = PaymentMethod.CASH, recurringMonths: Int? = null,
    ) = ExpenseEntity(
        vehicleId = vehicleId, category = c.name, title = title, amount = amount, date = date.toEpochDay(),
        payment = pay.name, recurring = recurringMonths != null, recurrenceMonths = recurringMonths, createdAt = 0,
    )

    private fun reminder(vehicleId: Long, t: ReminderType, date: LocalDate?, km: Int?) = ReminderEntity(
        vehicleId = vehicleId, type = t.name,
        mode = (if (date != null && km != null) TriggerMode.BOTH else if (km != null) TriggerMode.MILEAGE else TriggerMode.DATE).name,
        dueDate = date?.toEpochDay(), dueKm = km, remindKm = km?.let { 300 }, createdAt = 0,
    )

    internal companion object {
        const val SEED = 20_261_220L

        /**
         * Benzin+metanli avtomobil uchun 90 kunlik quyishlar: metan ~120 km da (9–11 m³/100 km),
         * benzin ~300 km da (8–9 l/100 km); hammasi to'liq bak.
         */
        fun sparkFuel(vehicleId: Long, startKm: Int, today: LocalDate, zone: ZoneId, rnd: Random = Random(SEED)): List<FuelRecordEntity> {
            val out = mutableListOf<FuelRecordEntity>()
            val first = today.minusDays(90)
            var km = startKm
            var lastCng = km
            out += fill(vehicleId, CarFuel.CNG, first, 8, km, 11.0, 5_200.0, zone)
            km += 20
            var lastPetrol = km
            out += fill(vehicleId, CarFuel.PETROL, first.plusDays(1), 18, km, 30.0, 11_500.0, zone)
            var day = 2L
            while (true) {
                day += 6 + rnd.nextInt(2)
                if (day >= 90) break
                km += 110 + rnd.nextInt(26)
                val date = first.plusDays(day)
                if (km - lastPetrol >= 260) {
                    val litres = round1((km - lastPetrol) * (8.0 + rnd.nextDouble()) / 100.0)
                    out += fill(vehicleId, CarFuel.PETROL, date, 9, km, litres, 11_500.0 + 100 * rnd.nextInt(4), zone)
                    lastPetrol = km
                    km += 5
                }
                val m3 = round1((km - lastCng) * (9.0 + 2 * rnd.nextDouble()) / 100.0)
                out += fill(vehicleId, CarFuel.CNG, date, 19, km, m3, 5_200.0 + 100 * rnd.nextInt(3), zone)
                lastCng = km
            }
            return out
        }

        fun fill(vehicleId: Long, f: CarFuel, date: LocalDate, hour: Int, km: Int, qty: Double, price: Double, zone: ZoneId) =
            FuelRecordEntity(
                vehicleId = vehicleId, fuel = f.name, time = date.atTime(hour, 30).atZone(zone).toInstant().toEpochMilli(),
                mileage = km, quantity = qty, price = price, total = (qty * price).roundToLong(), fullTank = true,
                station = if (f == CarFuel.CNG) "Metan shoxobchasi" else "Benzin shoxobchasi", createdAt = 0,
            )


        fun round1(v: Double) = Math.round(v * 10) / 10.0
    }
}
