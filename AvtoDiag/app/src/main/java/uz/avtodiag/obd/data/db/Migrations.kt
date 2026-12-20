package uz.avtodiag.obd.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import uz.avtodiag.obd.care.logic.CareLimits
import uz.avtodiag.obd.care.model.CarNames
import uz.avtodiag.obd.care.model.ServiceType

/**
 * Qo'lda yozilgan migratsiyalar. SQL alohida ro'yxatda — unit testda haqiqiy SQLite'da ishga tushirilib,
 * natija Room eksport qilgan sxema (schemas/5.json) bilan solishtiriladi.
 */
object Migrations {

    /** Yangi avtomobilga yoziladigan standart oraliqlar (garajga qo'shilganda ham shu). */
    fun defaultIntervals(vehicleId: Long): List<ServiceIntervalEntity> = ServiceType.TRACKABLE.map {
        ServiceIntervalEntity(vehicleId = vehicleId, type = it.name, intervalKm = it.defKm, intervalMonths = it.defMonths, enabled = it.hasDefault)
    }

    private fun sqlInt(v: Int?) = v?.toString() ?: "NULL"

    /** 4 → 5: garaj maydonlari, xizmat, yoqilg'i, xarajat, eslatma jadvallari. Eski ma'lumotlar o'zgarmaydi. */
    val SQL_4_5: List<String> = buildList {
        add("ALTER TABLE `scan_sessions` ADD COLUMN `note` TEXT DEFAULT NULL")
        listOf(
            "`lastKm` REAL DEFAULT NULL", "`lastKmAt` INTEGER DEFAULT NULL", "`brand` TEXT DEFAULT NULL",
            "`model` TEXT DEFAULT NULL", "`year` INTEGER DEFAULT NULL", "`plate` TEXT DEFAULT NULL",
            "`color` TEXT DEFAULT NULL", "`fuel` TEXT NOT NULL DEFAULT 'PETROL'", "`fuel2` TEXT DEFAULT NULL",
            "`purchaseDate` INTEGER DEFAULT NULL", "`photo` TEXT DEFAULT NULL", "`notes` TEXT DEFAULT NULL",
            "`inGarage` INTEGER NOT NULL DEFAULT 1", "`isActive` INTEGER NOT NULL DEFAULT 0",
        ).forEach { add("ALTER TABLE `vehicles` ADD COLUMN $it") }

        // Joriy probeg — shu VIN bo'yicha avval o'qilgan eng katta qiymat
        add(
            "UPDATE `vehicles` SET " +
                "`lastKm` = (SELECT MAX(MAX(COALESCE(o.`dashboardKm`, 0), COALESCE(o.`ecmKm`, 0))) FROM `odometer_readings` o WHERE o.`vin` = `vehicles`.`vin`), " +
                "`lastKmAt` = (SELECT MAX(o.`timestamp`) FROM `odometer_readings` o WHERE o.`vin` = `vehicles`.`vin`) " +
                "WHERE `vin` IS NOT NULL",
        )
        add("UPDATE `vehicles` SET `lastKm` = NULL, `lastKmAt` = NULL WHERE `lastKm` IS NULL OR `lastKm` <= 0 OR `lastKm` > ${CareLimits.MAX_KM}")

        val cases = CarNames.PROFILE_MODELS.entries.joinToString(" ") { "WHEN '${it.key}' THEN '${it.value}'" }
        val ids = CarNames.PROFILE_MODELS.keys.joinToString(",") { "'$it'" }
        add("UPDATE `vehicles` SET `brand` = 'Chevrolet', `model` = CASE `profileId` $cases END WHERE `profileId` IN ($ids)")
        // Oxirgi ko'rilgan mashina faol bo'ladi
        add("UPDATE `vehicles` SET `isActive` = 1 WHERE `id` = (SELECT `id` FROM `vehicles` ORDER BY `lastSeen` DESC LIMIT 1)")

        add(
            "CREATE TABLE IF NOT EXISTS `service_intervals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, " +
                "`type` TEXT NOT NULL, `intervalKm` INTEGER, `intervalMonths` INTEGER, `enabled` INTEGER NOT NULL, `baseKm` INTEGER DEFAULT NULL, " +
                "`baseDate` INTEGER DEFAULT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        add("CREATE UNIQUE INDEX IF NOT EXISTS `index_service_intervals_vehicleId_type` ON `service_intervals` (`vehicleId`, `type`)")
        add(
            "CREATE TABLE IF NOT EXISTS `service_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, " +
                "`type` TEXT NOT NULL, `customTitle` TEXT, `date` INTEGER NOT NULL, `mileage` INTEGER NOT NULL, `partsCost` INTEGER, " +
                "`laborCost` INTEGER, `totalCost` INTEGER NOT NULL, `partBrand` TEXT, `serviceCenter` TEXT, `notes` TEXT, " +
                "`createdAt` INTEGER NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        add("CREATE INDEX IF NOT EXISTS `index_service_records_vehicleId` ON `service_records` (`vehicleId`)")
        add("CREATE INDEX IF NOT EXISTS `index_service_records_vehicleId_type` ON `service_records` (`vehicleId`, `type`)")
        add(
            "CREATE TABLE IF NOT EXISTS `fuel_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, " +
                "`fuel` TEXT NOT NULL, `time` INTEGER NOT NULL, `mileage` INTEGER NOT NULL, `quantity` REAL NOT NULL, `price` REAL NOT NULL, " +
                "`total` INTEGER NOT NULL, `fullTank` INTEGER NOT NULL, `missedPrevious` INTEGER NOT NULL, `station` TEXT, `notes` TEXT, " +
                "`createdAt` INTEGER NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        add("CREATE INDEX IF NOT EXISTS `index_fuel_records_vehicleId_time` ON `fuel_records` (`vehicleId`, `time`)")
        add(
            "CREATE TABLE IF NOT EXISTS `expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, " +
                "`category` TEXT NOT NULL, `title` TEXT, `amount` INTEGER NOT NULL, `date` INTEGER NOT NULL, `mileage` INTEGER, " +
                "`payment` TEXT, `receipt` TEXT, `recurring` INTEGER NOT NULL, `recurrenceMonths` INTEGER, `notes` TEXT, " +
                "`createdAt` INTEGER NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        add("CREATE INDEX IF NOT EXISTS `index_expenses_vehicleId_date` ON `expenses` (`vehicleId`, `date`)")
        add(
            "CREATE TABLE IF NOT EXISTS `reminders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, " +
                "`type` TEXT NOT NULL, `title` TEXT, `mode` TEXT NOT NULL, `dueDate` INTEGER, `dueKm` INTEGER, `remindDays` TEXT NOT NULL, " +
                "`remindKm` INTEGER, `repeatMonths` INTEGER, `repeatKm` INTEGER, `enabled` INTEGER NOT NULL, `snoozedUntil` INTEGER, " +
                "`lastNotifiedAt` INTEGER, `lastNotifiedKey` TEXT, `serviceType` TEXT, `expenseId` INTEGER, `notes` TEXT, " +
                "`createdAt` INTEGER NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        add("CREATE INDEX IF NOT EXISTS `index_reminders_vehicleId` ON `reminders` (`vehicleId`)")
        add(
            "CREATE TABLE IF NOT EXISTS `notify_state` (`key` TEXT NOT NULL, `snoozedUntil` INTEGER, `lastNotifiedAt` INTEGER, " +
                "`lastKey` TEXT, PRIMARY KEY(`key`))",
        )
        add(
            "CREATE TABLE IF NOT EXISTS `symptom_checks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER, " +
                "`symptomId` TEXT NOT NULL, `answers` TEXT NOT NULL, `causes` TEXT NOT NULL, `note` TEXT, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        add("CREATE INDEX IF NOT EXISTS `index_symptom_checks_vehicleId` ON `symptom_checks` (`vehicleId`)")

        // Mavjud avtomobillarga standart oraliqlar
        ServiceType.TRACKABLE.forEach { t ->
            add(
                "INSERT OR IGNORE INTO `service_intervals` (`vehicleId`, `type`, `intervalKm`, `intervalMonths`, `enabled`) " +
                    "SELECT `id`, '${t.name}', ${sqlInt(t.defKm)}, ${sqlInt(t.defMonths)}, ${if (t.hasDefault) 1 else 0} FROM `vehicles`",
            )
        }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            SQL_4_5.forEach(db::execSQL)
        }
    }

    val ALL = arrayOf(MIGRATION_4_5)
}
