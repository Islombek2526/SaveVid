package uz.avtodiag.obd.ui.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import uz.avtodiag.obd.R

/** O'lchov birliklari va formatlar — tanlangan tilda (km/soat, ayl/daq, soat...). */
object Units {
    fun unit(ctx: Context, unit: String): String = when (unit) {
        "km/h" -> ctx.getString(R.string.unit_kmh)
        "rpm" -> ctx.getString(R.string.unit_rpm)
        "s" -> ctx.getString(R.string.unit_sec)
        "L/h" -> ctx.getString(R.string.unit_lph)
        "km" -> ctx.getString(R.string.fmt_km, "").trim()
        else -> unit
    }

    fun km(ctx: Context, value: Number, decimals: Int = 0): String =
        ctx.getString(R.string.fmt_km, "%,.${decimals}f".format(value.toDouble()))

    fun hours(ctx: Context, value: Double): String =
        ctx.getString(R.string.fmt_hours, "%,.0f".format(value))

    fun hoursMinutes(ctx: Context, minutes: Int): String =
        ctx.getString(R.string.fmt_hours_minutes, minutes / 60, minutes % 60)

    fun value(ctx: Context, v: Float, decimals: Int, unit: String): String =
        "%.${decimals}f %s".format(v, unit(ctx, unit))
}

@Composable
fun unitLabel(unit: String): String = Units.unit(LocalContext.current, unit)
