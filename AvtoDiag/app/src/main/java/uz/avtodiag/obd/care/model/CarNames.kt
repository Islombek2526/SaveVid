package uz.avtodiag.obd.care.model

import uz.avtodiag.obd.data.db.VehicleEntity

/** Diagnostika model profili ↔ garajdagi marka/model. */
object CarNames {
    const val DEFAULT_BRAND = "Chevrolet"

    /** Model profilidan marka/model (diagnostika paytida yaratilgan guruhlar uchun). */
    val PROFILE_MODELS: Map<String, String> = linkedMapOf(
        "cobalt" to "Cobalt", "nexia3" to "Nexia 3", "spark" to "Spark", "gentra" to "Gentra",
        "malibu1" to "Malibu", "captiva" to "Captiva", "tracker1" to "Tracker", "orlando" to "Orlando",
        "onix" to "Onix", "tracker2" to "Tracker 2", "malibu2" to "Malibu 2", "equinox" to "Equinox",
        "damas" to "Damas",
    )

    fun brandModel(profileId: String?): Pair<String, String>? = PROFILE_MODELS[profileId]?.let { DEFAULT_BRAND to it }

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    /** Garajda kiritilgan modeldan diagnostika profili (topilmasa — null). */
    fun guessProfile(model: String?): String? {
        val m = model?.let(::norm)?.takeIf { it.isNotEmpty() } ?: return null
        return PROFILE_MODELS.entries.firstOrNull { norm(it.value) == m }?.key
    }
}

private fun String?.clean() = this?.trim()?.takeIf { it.isNotEmpty() }

/** Ko'rinadigan nom: "Marka Model", bo'lmasa guruh nomi. */
val VehicleEntity.title: String
    get() = listOfNotNull(brand.clean(), model.clean()).joinToString(" ").ifBlank { name }

/** Qisqa nom (bildirishnomalar uchun): model, bo'lmasa to'liq nom. */
val VehicleEntity.shortTitle: String
    get() = model.clean() ?: title

val VehicleEntity.carFuel: CarFuel get() = CarFuel.of(fuel)

val VehicleEntity.carFuel2: CarFuel? get() = fuel2?.let { enumOrNull<CarFuel>(it) }?.takeIf { it != carFuel }

/** Avtomobil yoqilg'ilari (asosiy + gaz uskunasi). */
val VehicleEntity.fuels: List<CarFuel> get() = listOfNotNull(carFuel, carFuel2)

val VehicleEntity.usesGas: Boolean get() = fuels.any { it.isGas }

val VehicleEntity.km: Int? get() = lastKm?.toInt()
