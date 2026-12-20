package uz.avtodiag.obd.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import uz.avtodiag.obd.obd.FuelStats
import uz.avtodiag.obd.obd.FuelType
import javax.inject.Inject
import javax.inject.Singleton

private val Context.fuelStore: DataStore<Preferences> by preferencesDataStore(name = "fuel_stats")

/** Har bir yoqilg'i turi uchun: uzoq muddatli o'rtacha sarf va bakdagi hisoblangan qoldiq. */
data class FuelState(val stats: FuelStats = FuelStats(), val remaining: Double? = null)

@Singleton
class FuelStatsRepository @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.fuelStore

    private fun fuelKey(t: FuelType) = doublePreferencesKey("stat_fuel_${t.name}")
    private fun kmKey(t: FuelType) = doublePreferencesKey("stat_km_${t.name}")
    private fun remainingKey(t: FuelType) = doublePreferencesKey("remaining_${t.name}")

    fun observe(t: FuelType): Flow<FuelState> = store.data.map { p ->
        FuelState(FuelStats(p[fuelKey(t)] ?: 0.0, p[kmKey(t)] ?: 0.0), p[remainingKey(t)])
    }

    /** Haydash davomida sarflangan yoqilg'i va bosib o'tilgan masofani qo'shish. */
    suspend fun add(t: FuelType, dFuel: Double, dKm: Double) = store.edit { p ->
        val s = FuelStats(p[fuelKey(t)] ?: 0.0, p[kmKey(t)] ?: 0.0).add(dFuel, dKm)
        p[fuelKey(t)] = s.fuel
        p[kmKey(t)] = s.km
        p[remainingKey(t)]?.let { p[remainingKey(t)] = (it - dFuel).coerceAtLeast(0.0) }
    }

    /** Bak to'liq to'ldirildi. */
    suspend fun fillUp(t: FuelType, capacity: Double) = store.edit { it[remainingKey(t)] = capacity }

    /** Ma'lum miqdor quyildi (hajmdan oshmaydi). */
    suspend fun addFuel(t: FuelType, amount: Double, capacity: Double) = store.edit { p ->
        val now = (p[remainingKey(t)] ?: 0.0) + amount
        p[remainingKey(t)] = if (capacity > 0) now.coerceAtMost(capacity) else now
    }
}
