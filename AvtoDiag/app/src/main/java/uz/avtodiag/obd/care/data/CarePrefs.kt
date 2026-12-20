package uz.avtodiag.obd.care.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import uz.avtodiag.obd.care.logic.TireSeason
import uz.avtodiag.obd.obd.BatteryRecord
import uz.avtodiag.obd.obd.BatteryRules
import java.time.MonthDay
import javax.inject.Inject
import javax.inject.Singleton

val Context.careStore: DataStore<Preferences> by preferencesDataStore(name = "care_prefs")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class CareSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val notificationsOn: Boolean = true,
    val notifyHour: Int = 9,
    val notifyMinute: Int = 0,
    val season: TireSeason = TireSeason(),
    val onboardingDone: Boolean = false,
    val lastBackupAt: Long? = null,
    val quickSetupDismissed: Boolean = false,
    val notifPermissionAsked: Boolean = false,
    val dtcFavorites: Set<String> = emptySet(),
    /** Ilova tili (BCP-47, masalan "uz", "ru"); bo'sh — tizim tili. Fon xabarlari matni uchun nusxa. */
    val language: String = "",
)

/** Garaj va umumiy ilova sozlamalari (DataStore). Byudjet ham shu yerda: har bir mashina uchun bitta son. */
@Singleton
class CarePrefs @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.careStore

    private object K {
        val THEME = stringPreferencesKey("theme")
        val NOTIFY = booleanPreferencesKey("notify_on")
        val HOUR = intPreferencesKey("notify_hour")
        val MINUTE = intPreferencesKey("notify_minute")
        val WINTER = stringPreferencesKey("tire_winter")
        val SUMMER = stringPreferencesKey("tire_summer")
        val ONBOARDING = booleanPreferencesKey("onboarding_done")
        val LAST_BACKUP = longPreferencesKey("last_backup_at")
        val QUICK_SETUP = booleanPreferencesKey("quick_setup_dismissed")
        val PERMISSION_ASKED = booleanPreferencesKey("notif_permission_asked")
        val FAVORITES = stringSetPreferencesKey("dtc_favorites")
        val LANGUAGE = stringPreferencesKey("language")
        val BATTERY = stringPreferencesKey("battery_tests")
        fun budget(vehicleId: Long) = longPreferencesKey("budget_$vehicleId")
    }

    private fun monthDay(s: String?, def: MonthDay): MonthDay = runCatching {
        val (m, d) = s!!.split('-').map { it.toInt() }
        MonthDay.of(m, d)
    }.getOrDefault(def)

    private fun MonthDay.code() = "%02d-%02d".format(monthValue, dayOfMonth)

    val settings: Flow<CareSettings> = store.data.map { p ->
        val def = TireSeason()
        CareSettings(
            theme = p[K.THEME]?.let { t -> ThemeMode.entries.firstOrNull { it.name == t } } ?: ThemeMode.SYSTEM,
            notificationsOn = p[K.NOTIFY] ?: true,
            notifyHour = (p[K.HOUR] ?: 9).coerceIn(0, 23),
            notifyMinute = (p[K.MINUTE] ?: 0).coerceIn(0, 59),
            season = TireSeason(monthDay(p[K.WINTER], def.winter), monthDay(p[K.SUMMER], def.summer)),
            onboardingDone = p[K.ONBOARDING] ?: false,
            lastBackupAt = p[K.LAST_BACKUP],
            quickSetupDismissed = p[K.QUICK_SETUP] ?: false,
            notifPermissionAsked = p[K.PERMISSION_ASKED] ?: false,
            dtcFavorites = p[K.FAVORITES].orEmpty(),
            language = p[K.LANGUAGE].orEmpty(),
        )
    }

    suspend fun current(): CareSettings = settings.first()

    suspend fun setTheme(t: ThemeMode) = store.edit { it[K.THEME] = t.name }
    suspend fun setNotifications(on: Boolean) = store.edit { it[K.NOTIFY] = on }
    suspend fun setNotifyTime(h: Int, m: Int) = store.edit { it[K.HOUR] = h; it[K.MINUTE] = m }
    suspend fun setSeason(s: TireSeason) = store.edit { it[K.WINTER] = s.winter.code(); it[K.SUMMER] = s.summer.code() }
    suspend fun setOnboardingDone() = store.edit { it[K.ONBOARDING] = true }
    suspend fun setLastBackup(at: Long) = store.edit { it[K.LAST_BACKUP] = at }
    suspend fun setQuickSetupDismissed(v: Boolean = true) = store.edit { it[K.QUICK_SETUP] = v }
    suspend fun setPermissionAsked() = store.edit { it[K.PERMISSION_ASKED] = true }
    suspend fun setLanguage(tag: String) = store.edit { it[K.LANGUAGE] = tag }

    suspend fun setFavorites(codes: Set<String>) = store.edit { it[K.FAVORITES] = codes }

    suspend fun toggleFavorite(code: String) = store.edit {
        val cur = it[K.FAVORITES].orEmpty()
        it[K.FAVORITES] = if (code in cur) cur - code else cur + code
    }

    /** Akkumulyator testlari (eng yangisi birinchi). */
    val batteryTests: Flow<List<BatteryRecord>> = store.data.map { BatteryRules.decode(it[K.BATTERY]) }

    suspend fun addBatteryTest(r: BatteryRecord) = store.edit {
        it[K.BATTERY] = BatteryRules.encode((listOf(r) + BatteryRules.decode(it[K.BATTERY])).take(MAX_BATTERY_TESTS))
    }

    suspend fun deleteBatteryTest(at: Long) = store.edit {
        it[K.BATTERY] = BatteryRules.encode(BatteryRules.decode(it[K.BATTERY]).filterNot { r -> r.at == at })
    }

    suspend fun setBatteryTests(list: List<BatteryRecord>) = store.edit {
        if (list.isEmpty()) it.remove(K.BATTERY) else it[K.BATTERY] = BatteryRules.encode(list.sortedByDescending { r -> r.at }.take(MAX_BATTERY_TESTS))
    }

    fun budget(vehicleId: Long): Flow<Long?> = store.data.map { it[K.budget(vehicleId)]?.takeIf { v -> v > 0 } }

    /** Barcha mashinalar byudjeti (yig'indisi — "Barcha avtomobillar" uchun). */
    val budgets: Flow<Map<Long, Long>> = store.data.map { p ->
        p.asMap().mapNotNull { (k, v) ->
            val id = k.name.removePrefix("budget_").takeIf { k.name.startsWith("budget_") }?.toLongOrNull()
            if (id != null && v is Long && v > 0) id to v else null
        }.toMap()
    }

    suspend fun setBudget(vehicleId: Long, amount: Long?) = store.edit {
        if (amount == null || amount <= 0) it.remove(K.budget(vehicleId)) else it[K.budget(vehicleId)] = amount
    }

    /** Zaxiradan tiklashda: eski byudjetlar (boshqa mashina id lari) o'chiriladi, yangilari yoziladi. */
    suspend fun replaceBudgets(budgets: Map<Long, Long>) = store.edit { p ->
        p.asMap().keys.filter { it.name.startsWith("budget_") }.forEach { p.remove(it) }
        budgets.forEach { (id, v) -> if (v > 0) p[K.budget(id)] = v }
    }

    companion object {
        const val MAX_BATTERY_TESTS = 20
    }
}
