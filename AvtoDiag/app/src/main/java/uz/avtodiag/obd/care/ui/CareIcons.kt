package uz.avtodiag.obd.care.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CarCrash
import androidx.compose.material.icons.filled.CarRepair
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DiscFull
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.LocalCarWash
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.OilBarrel
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PropaneTank
import androidx.compose.material.icons.filled.RvHookup
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.TireRepair
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.EvStation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.ExpenseCategory
import uz.avtodiag.obd.care.model.PaymentMethod
import uz.avtodiag.obd.care.model.ReminderType
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.care.model.UnifiedCategory
import uz.avtodiag.obd.ui.theme.isDark

val ServiceType.icon: ImageVector
    get() = when (this) {
        ServiceType.OIL -> Icons.Default.OilBarrel
        ServiceType.OIL_FILTER -> Icons.Default.FilterAlt
        ServiceType.AIR_FILTER -> Icons.Default.Air
        ServiceType.CABIN_FILTER -> Icons.Default.AcUnit
        ServiceType.FUEL_FILTER -> Icons.Default.Opacity
        ServiceType.BRAKE_PADS -> Icons.Default.DiscFull
        ServiceType.BRAKE_FLUID -> Icons.Default.WaterDrop
        ServiceType.COOLANT -> Icons.Default.Thermostat
        ServiceType.GEARBOX_OIL -> Icons.Default.Settings
        ServiceType.SPARK_PLUGS -> Icons.Default.ElectricBolt
        ServiceType.TIMING_BELT -> Icons.Default.Sync
        ServiceType.BATTERY -> Icons.Default.BatteryChargingFull
        ServiceType.TIRES -> Icons.Default.TireRepair
        ServiceType.ALIGNMENT -> Icons.Default.Straighten
        ServiceType.GAS_EQUIPMENT -> Icons.Default.PropaneTank
        ServiceType.OTHER -> Icons.Default.Build
    }

val ExpenseCategory.icon: ImageVector get() = UnifiedCategory.of(this).icon

val UnifiedCategory.icon: ImageVector
    get() = when (this) {
        UnifiedCategory.FUEL -> Icons.Default.LocalGasStation
        UnifiedCategory.SERVICE -> Icons.Default.Build
        UnifiedCategory.REPAIR -> Icons.Default.CarRepair
        UnifiedCategory.INSURANCE -> Icons.Default.Shield
        UnifiedCategory.INSPECTION -> Icons.Default.VerifiedUser
        UnifiedCategory.FINE -> Icons.Default.Gavel
        UnifiedCategory.WASH -> Icons.Default.LocalCarWash
        UnifiedCategory.PARKING -> Icons.Default.LocalParking
        UnifiedCategory.TOLL -> Icons.Default.Toll
        UnifiedCategory.TIRES -> Icons.Default.TireRepair
        UnifiedCategory.ACCESSORIES -> Icons.Default.Category
        UnifiedCategory.TAX -> Icons.Default.AccountBalance
        UnifiedCategory.LOAN -> Icons.Default.Savings
        UnifiedCategory.TOW -> Icons.Default.RvHookup
        UnifiedCategory.OTHER -> Icons.AutoMirrored.Filled.ReceiptLong
    }

val ReminderType.icon: ImageVector
    get() = when (this) {
        ReminderType.OSAGO -> Icons.Default.Shield
        ReminderType.KASKO -> Icons.Default.CarCrash
        ReminderType.INSPECTION -> Icons.Default.VerifiedUser
        ReminderType.LICENSE -> Icons.Default.Badge
        ReminderType.POWER_OF_ATTORNEY -> Icons.Default.Handshake
        ReminderType.TINT_PERMIT -> Icons.Default.Contrast
        ReminderType.GAS_CYLINDER -> Icons.Default.PropaneTank
        ReminderType.SERVICE -> Icons.Default.Build
        ReminderType.SEASONAL_TIRES -> Icons.Default.TireRepair
        ReminderType.BATTERY_CHECK -> Icons.Default.BatteryChargingFull
        ReminderType.TIRE_PRESSURE -> Icons.Default.Compress
        ReminderType.RECURRING_EXPENSE -> Icons.Default.EventRepeat
        ReminderType.MILEAGE_UPDATE -> Icons.Default.Speed
        ReminderType.CUSTOM -> Icons.AutoMirrored.Filled.Assignment
    }

val CarFuel.icon: ImageVector
    get() = when (this) {
        CarFuel.ELECTRIC -> Icons.Default.EvStation
        CarFuel.CNG, CarFuel.LPG -> Icons.Default.PropaneTank
        else -> Icons.Default.LocalGasStation
    }

val PaymentMethod.icon: ImageVector
    get() = when (this) {
        PaymentMethod.CASH -> Icons.Default.Payments
        PaymentMethod.CARD -> Icons.Default.CreditCard
        PaymentMethod.TRANSFER -> Icons.Default.SwapHoriz
    }

val CarIcon: ImageVector get() = Icons.Default.DirectionsCar

/**
 * Grafik ranglari (dataviz qo'llanmasidagi tekshirilgan 8 rangli tartib; ilova sirtlarida —
 * #F9F9FF / #111318 — qayta tekshirildi). Tartib rang ko'rlikka chidamlilikni ta'minlaydi: o'zgartirmang.
 * Yorug' mavzuda 4 ta rang sirtga nisbatan 3:1 dan past — shuning uchun grafik yonida doim qiymatli ro'yxat bor.
 */
object ChartColors {
    private val light = listOf(0xFF257DE0, 0xFFF47230, 0xFF00B894, 0xFFF2A600, 0xFFEE7FAC, 0xFF008A17, 0xFF6A4CE2, 0xFFEC4647)
    private val dark = listOf(0xFF338CED, 0xFFE76624, 0xFF00A888, 0xFFD28E05, 0xFFE24D8B, 0xFF0AAC23, 0xFF9887EF, 0xFFEB6263)

    /** Grafikda ko'pi bilan shuncha bo'lak; qolganlari "Boshqa"ga yig'iladi. */
    const val MAX_SLICES = 8

    @Composable
    @ReadOnlyComposable
    fun slot(i: Int): Color = Color((if (isDark()) dark else light)[i % light.size])

    /** Bitta qatorli grafik (sarf, oylik xarajat). */
    val series: Color @Composable @ReadOnlyComposable get() = slot(0)

    val grid: Color @Composable @ReadOnlyComposable get() = if (isDark()) Color(0xFF303030) else Color(0xFFE7E7E7)
    val axis: Color @Composable @ReadOnlyComposable get() = if (isDark()) Color(0xFF474747) else Color(0xFFC2C2C2)
}
