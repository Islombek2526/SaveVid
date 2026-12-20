package uz.ustahisob.calc

/**
 * Suvoq va shpaklyovka: maydon × qalinlik × solishtirma sarf (kg/m² har 1 mm uchun).
 * Suvoqda o'rtacha qalinlik = (eng katta + eng kichik notekislik)/2 + mayak qalinligi taxminan.
 */
object PlasterCalculator {

    enum class PlasterType(val title: String, val kgPerM2PerMm: Double, val bagKg: Double) {
        GYPSUM("Gipsli suvoq (ichki)", 0.85, 30.0),
        CEMENT("Sement suvoq aralashmasi", 1.7, 25.0),
        CEMENT_SAND("Sement-qum (o'zingiz qorasiz)", 0.0, 0.0),
    }

    data class PlasterInput(
        val area: Double,
        val thicknessMm: Double = 15.0,
        val type: PlasterType = PlasterType.GYPSUM,
        val reservePercent: Double = 10.0,
        val bagPrice: Double = 0.0,
        val primerLitersPerM2: Double = 0.15,
        val primerCanLiters: Double = 10.0,
        val primerCanPrice: Double = 0.0,
        val withBeacons: Boolean = true,
        val wallLength: Double = 0.0,    // mayaklar uchun devorlar uzunligi, m
        val wallHeight: Double = 0.0,
        val beaconPrice: Double = 0.0,   // so'm / dona (3 m)
    )

    fun plaster(i: PlasterInput): CalcResult {
        requirePositive(i.area, "Maydon")
        requirePositive(i.thicknessMm, "Qalinlik")
        if (i.type == PlasterType.CEMENT_SAND) {
            // 1:4 sement-qum qorishmasi orqali
            val r = MortarCalculator.calculate(MortarCalculator.Input(i.area * i.thicknessMm / 1000.0, MortarCalculator.Ratio.R1_4, i.reservePercent))
            return r.copy(title = "Suvoq (sement-qum 1:4), ${Fmt.num(i.thicknessMm)} mm",
                info = listOf(InfoLine("Maydon", i.area, "m²")) + r.info)
        }
        val kg = i.area * i.thicknessMm * i.type.kgPerM2PerMm
        val beacons = if (i.withBeacons && i.wallLength > 0) {
            // har 1,2–1,5 m da bitta mayak, uzunligi 3 m
            val perRow = kotlin.math.ceil(i.wallLength / 1.3) + 1
            val pieces = perRow * kotlin.math.ceil((if (i.wallHeight > 0) i.wallHeight else 3.0) / 3.0)
            MaterialLine("Mayak profil (3 m)", pieces, "dona", 0.0, i.beaconPrice, wholeUnits = true)
        } else null
        return CalcResult(
            title = "Suvoq — ${i.type.title}, ${Fmt.num(i.thicknessMm)} mm",
            info = listOf(
                InfoLine("Maydon", i.area, "m²"),
                InfoLine("Sarf (1 mm qatlam)", i.type.kgPerM2PerMm, "kg/m²"),
                InfoLine("Aralashma (zaxirasiz)", kg, "kg"),
            ),
            materials = listOfNotNull(
                MaterialLine("Suvoq aralashmasi (${Fmt.num(i.type.bagKg)} kg qop)", kg / i.type.bagKg, "qop", i.reservePercent, i.bagPrice, wholeUnits = true),
                MaterialLine("Chuqur singuvchi grunt (${Fmt.num(i.primerCanLiters)} l)", i.area * i.primerLitersPerM2 / i.primerCanLiters,
                    "banka", i.reservePercent, i.primerCanPrice, wholeUnits = true),
                beacons,
            ),
            warnings = listOf("Qalinlik — o'rtacha qiymat. Devor egriligini mayak qo'yib o'lchang: 1 mm farq har 10 m² ga ~9–17 kg aralashma demak."),
        )
    }

    // ---------------------------------------------------------- Shpaklyovka

    const val PUTTY_KG_PER_M2_PER_MM = 1.1  // ko'pchilik gipsli/polimer shpaklyovkalar uchun

    data class PuttyInput(
        val area: Double,
        val startMm: Double = 2.0,       // start (boshlang'ich) qatlam; 0 — kerak emas
        val finishMm: Double = 0.5,      // finish (pardoz) qatlam; 0 — kerak emas
        val bagKg: Double = 25.0,
        val reservePercent: Double = 10.0,
        val startBagPrice: Double = 0.0,
        val finishBagPrice: Double = 0.0,
        val withMesh: Boolean = false,   // armaturlovchi to'r (serpyanka/stekloxolst)
        val meshRollM2: Double = 50.0,
        val meshRollPrice: Double = 0.0,
    )

    fun putty(i: PuttyInput): CalcResult {
        requirePositive(i.area, "Maydon")
        requireNonNegative(i.startMm, "Start qatlam")
        requireNonNegative(i.finishMm, "Finish qatlam")
        requirePositive(i.bagKg, "Qop og'irligi")
        if (i.startMm == 0.0 && i.finishMm == 0.0) throw CalcInputException("Kamida bitta qatlam qalinligini kiriting")
        val startKg = i.area * i.startMm * PUTTY_KG_PER_M2_PER_MM
        val finishKg = i.area * i.finishMm * PUTTY_KG_PER_M2_PER_MM
        return CalcResult(
            title = "Shpaklyovka hisobi",
            info = listOf(
                InfoLine("Maydon", i.area, "m²"),
                InfoLine("Start shpaklyovka", startKg, "kg"),
                InfoLine("Finish shpaklyovka", finishKg, "kg"),
            ),
            materials = buildList {
                if (startKg > 0) add(MaterialLine("Start shpaklyovka (${Fmt.num(i.bagKg)} kg)", startKg / i.bagKg, "qop", i.reservePercent, i.startBagPrice, wholeUnits = true))
                if (finishKg > 0) add(MaterialLine("Finish shpaklyovka (${Fmt.num(i.bagKg)} kg)", finishKg / i.bagKg, "qop", i.reservePercent, i.finishBagPrice, wholeUnits = true))
                if (i.withMesh) add(MaterialLine("Armaturlovchi to'r (${Fmt.num(i.meshRollM2)} m²)", i.area / i.meshRollM2, "rulon", 10.0, i.meshRollPrice, wholeUnits = true))
            },
            warnings = listOf("Sarf ~${Fmt.num(PUTTY_KG_PER_M2_PER_MM)} kg/m² har 1 mm qatlam uchun. Qopdagi ko'rsatkich boshqacha bo'lsa, unga moslang."),
        )
    }
}
