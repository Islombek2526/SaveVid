package uz.avtodiag.obd.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import androidx.datastore.preferences.core.doublePreferencesKey
import uz.avtodiag.obd.obd.FuelType
import uz.avtodiag.obd.transport.ConnectionType
import uz.avtodiag.obd.transport.WifiTransport
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

data class AppSettings(
    val connectionType: ConnectionType = ConnectionType.BLUETOOTH_CLASSIC,
    val lastDeviceAddress: String? = null,
    val lastDeviceName: String? = null,
    val wifiHost: String = WifiTransport.DEFAULT_HOST,
    val wifiPort: Int = WifiTransport.DEFAULT_PORT,
    val vehicleProfileId: String = "cobalt",
    val keepScreenOn: Boolean = true,
    val autoConnect: Boolean = false,
    val fuelType: FuelType = FuelType.PETROL,
    /** 1 litr (metan uchun 1 m³) narxi, so'm. */
    val fuelPrice: Double = 0.0,
    /** Dvigatel hajmi (L); 0 — avtomobil profilidan olinadi. */
    val displacementL: Double = 0.0,
    /** Benzin (dizel) baki hajmi, L; 0 — kiritilmagan. */
    val tankL: Double = 0.0,
    /** Gaz ballonining hajmi: propan — L, metan — m³; 0 — kiritilmagan. */
    val gasCapacity: Double = 0.0,
) {
    fun capacityFor(t: FuelType): Double = if (t == FuelType.LPG || t == FuelType.CNG) gasCapacity else tankL
}

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.dataStore

    private object Keys {
        val TYPE = stringPreferencesKey("connection_type")
        val ADDRESS = stringPreferencesKey("last_device_address")
        val NAME = stringPreferencesKey("last_device_name")
        val HOST = stringPreferencesKey("wifi_host")
        val PORT = intPreferencesKey("wifi_port")
        val PROFILE = stringPreferencesKey("vehicle_profile")
        val SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val AUTO_CONNECT = booleanPreferencesKey("auto_connect")
        val FUEL_TYPE = stringPreferencesKey("fuel_type")
        val FUEL_PRICE = doublePreferencesKey("fuel_price")
        val DISPLACEMENT = doublePreferencesKey("displacement_l")
        val TANK = doublePreferencesKey("tank_l")
        val GAS = doublePreferencesKey("gas_capacity")
    }

    val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            connectionType = p[Keys.TYPE]?.let { runCatching { ConnectionType.valueOf(it) }.getOrNull() }
                ?: ConnectionType.BLUETOOTH_CLASSIC,
            lastDeviceAddress = p[Keys.ADDRESS],
            lastDeviceName = p[Keys.NAME],
            wifiHost = p[Keys.HOST] ?: WifiTransport.DEFAULT_HOST,
            wifiPort = p[Keys.PORT] ?: WifiTransport.DEFAULT_PORT,
            vehicleProfileId = p[Keys.PROFILE] ?: "cobalt",
            keepScreenOn = p[Keys.SCREEN_ON] ?: true,
            autoConnect = p[Keys.AUTO_CONNECT] ?: false,
            fuelType = p[Keys.FUEL_TYPE]?.let { runCatching { FuelType.valueOf(it) }.getOrNull() } ?: FuelType.PETROL,
            fuelPrice = p[Keys.FUEL_PRICE] ?: 0.0,
            displacementL = p[Keys.DISPLACEMENT] ?: 0.0,
            tankL = p[Keys.TANK] ?: 0.0,
            gasCapacity = p[Keys.GAS] ?: 0.0,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setConnectionType(t: ConnectionType) = store.edit { it[Keys.TYPE] = t.name }
    suspend fun setLastDevice(address: String, name: String?) = store.edit {
        it[Keys.ADDRESS] = address
        if (name != null) it[Keys.NAME] = name else it.remove(Keys.NAME)
    }
    suspend fun setWifi(host: String, port: Int) = store.edit { it[Keys.HOST] = host; it[Keys.PORT] = port }
    suspend fun setVehicleProfile(id: String) = store.edit { it[Keys.PROFILE] = id }
    suspend fun setKeepScreenOn(v: Boolean) = store.edit { it[Keys.SCREEN_ON] = v }
    suspend fun setAutoConnect(v: Boolean) = store.edit { it[Keys.AUTO_CONNECT] = v }
    suspend fun setFuelType(t: FuelType) = store.edit { it[Keys.FUEL_TYPE] = t.name }
    suspend fun setFuelPrice(v: Double) = store.edit { it[Keys.FUEL_PRICE] = v }
    suspend fun setDisplacement(v: Double) = store.edit { it[Keys.DISPLACEMENT] = v }
    suspend fun setTank(v: Double) = store.edit { it[Keys.TANK] = v }
    suspend fun setGasCapacity(v: Double) = store.edit { it[Keys.GAS] = v }
}
