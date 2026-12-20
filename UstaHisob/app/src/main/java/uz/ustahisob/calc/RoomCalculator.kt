package uz.ustahisob.calc

/**
 * Xona ta'miri hisoblagichi: geometriya + tanlangan pardoz turlari bo'yicha materiallar ro'yxati.
 * Pardozlar 3–4-bosqich hisoblagichlari orqali hisoblanadi, bir xil materiallar birlashtiriladi.
 */
object RoomCalculator {

    enum class OpeningType(val title: String, val defaultW: Double, val defaultH: Double) {
        DOOR("Eshik", 0.9, 2.1),
        WINDOW("Deraza", 1.5, 1.5),
        OTHER("Boshqa teshik", 1.0, 1.0),
    }

    data class Opening(val type: OpeningType, val width: Double, val height: Double, val count: Int = 1) {
        val area: Double get() = width * height * count
    }

    data class Geometry(
        val floor: Double,
        val ceiling: Double,
        val perimeter: Double,
        val wallsGross: Double,
        val openings: Double,
        val wallsNet: Double,
        val volume: Double,
        val doorsWidth: Double,
        val openingsWidth: Double,
    )

    fun geometry(length: Double, width: Double, height: Double, openings: List<Opening>): Geometry {
        requirePositive(length, "Xona uzunligi")
        requirePositive(width, "Xona eni")
        requirePositive(height, "Balandlik")
        openings.forEach {
            requirePositive(it.width, "${it.type.title} eni")
            requirePositive(it.height, "${it.type.title} balandligi")
            if (it.count <= 0) throw CalcInputException("${it.type.title} soni musbat bo'lishi kerak")
            if (it.height > height) throw CalcInputException("${it.type.title} balandligi xona balandligidan katta")
        }
        val floor = length * width
        val perimeter = 2 * (length + width)
        val gross = perimeter * height
        val op = openings.sumOf { it.area }
        if (op >= gross) throw CalcInputException("Eshik va derazalar maydoni devorlar maydonidan katta")
        return Geometry(
            floor = floor, ceiling = floor, perimeter = perimeter, wallsGross = gross, openings = op,
            wallsNet = gross - op, volume = floor * height,
            doorsWidth = openings.filter { it.type == OpeningType.DOOR }.sumOf { it.width * it.count },
            openingsWidth = openings.sumOf { it.width * it.count },
        )
    }

    enum class WallFinish(val title: String) {
        NONE("Kerak emas"),
        PAINT("Shpaklyovka + bo'yoq"),
        PLASTER_PAINT("Suvoq + shpaklyovka + bo'yoq"),
        WALLPAPER("Shpaklyovka + oboy"),
        TILE("Kafel"),
    }

    enum class FloorFinish(val title: String) {
        NONE("Kerak emas"),
        LAMINATE("Laminat"),
        TILE("Kafel / metlax"),
        SCREED("Faqat styajka"),
        SCREED_LAMINATE("Styajka + laminat"),
        SCREED_TILE("Styajka + kafel"),
    }

    enum class CeilingFinish(val title: String) {
        NONE("Kerak emas"),
        PAINT("Shpaklyovka + bo'yoq"),
        PLASTER_PAINT("Suvoq + shpaklyovka + bo'yoq"),
    }

    /** Barcha narxlar ixtiyoriy (0 — narx hisoblanmaydi). */
    data class Prices(
        val paintCan: Double = 0.0, val primerCan: Double = 0.0,
        val puttyStartBag: Double = 0.0, val puttyFinishBag: Double = 0.0, val plasterBag: Double = 0.0,
        val wallTileM2: Double = 0.0, val floorTileM2: Double = 0.0, val tileGlueBag: Double = 0.0, val groutKg: Double = 0.0,
        val laminateM2: Double = 0.0, val underlayRoll: Double = 0.0, val plinth: Double = 0.0,
        val wallpaperRoll: Double = 0.0, val wallpaperGlue: Double = 0.0,
        val cementBag: Double = 0.0, val sandM3: Double = 0.0,
    )

    data class Input(
        val name: String = "Xona",
        val length: Double,
        val width: Double,
        val height: Double,
        val openings: List<Opening> = emptyList(),
        val wall: WallFinish = WallFinish.PAINT,
        val floor: FloorFinish = FloorFinish.LAMINATE,
        val ceiling: CeilingFinish = CeilingFinish.PAINT,
        val plasterMm: Double = 15.0,
        val screedMm: Double = 50.0,
        val wallTileACm: Double = 30.0, val wallTileBCm: Double = 60.0,
        val floorTileACm: Double = 60.0, val floorTileBCm: Double = 60.0,
        val reservePercent: Double = 10.0,
        val prices: Prices = Prices(),
    )

    fun calculate(i: Input): CalcResult {
        val g = geometry(i.length, i.width, i.height, i.openings)
        val p = i.prices
        val r = i.reservePercent
        val parts = mutableListOf<CalcResult>()
        val warnings = mutableListOf<String>()

        fun paint(area: Double) = PaintCalculator.calculate(PaintCalculator.Input(area, reservePercent = r,
            canPrice = p.paintCan, primerCanPrice = p.primerCan))
        fun putty(area: Double, startMm: Double) = PlasterCalculator.putty(PlasterCalculator.PuttyInput(area, startMm, 0.5,
            reservePercent = r, startBagPrice = p.puttyStartBag, finishBagPrice = p.puttyFinishBag))
        fun plaster(area: Double, beacons: Boolean) = PlasterCalculator.plaster(PlasterCalculator.PlasterInput(area, i.plasterMm,
            reservePercent = r, bagPrice = p.plasterBag, primerCanPrice = p.primerCan,
            withBeacons = beacons, wallLength = g.perimeter, wallHeight = i.height))
        fun tile(area: Double, a: Double, b: Double, priceM2: Double) = TileCalculator.calculate(TileCalculator.Input(area, a, b,
            reservePercent = r, pricePerM2 = priceM2, glueBagPrice = p.tileGlueBag, groutKgPrice = p.groutKg))
        fun screed() = MortarCalculator.calculate(MortarCalculator.Input(
            MortarCalculator.volumeFromArea(g.floor, i.screedMm), MortarCalculator.Ratio.R1_3, r, p.cementBag, p.sandM3))
        fun laminate() = LaminateCalculator.calculate(LaminateCalculator.Input(g.floor, g.perimeter, g.doorsWidth,
            reservePercent = r, pricePerM2 = p.laminateM2, underlayRollPrice = p.underlayRoll, plinthPrice = p.plinth))

        when (i.wall) {
            WallFinish.NONE -> {}
            WallFinish.PAINT -> { parts += putty(g.wallsNet, 1.0); parts += paint(g.wallsNet) }
            WallFinish.PLASTER_PAINT -> { parts += plaster(g.wallsNet, true); parts += putty(g.wallsNet, 1.0); parts += paint(g.wallsNet) }
            WallFinish.WALLPAPER -> {
                parts += putty(g.wallsNet, 1.0)
                parts += WallpaperCalculator.calculate(WallpaperCalculator.Input(
                    (g.perimeter - g.openingsWidth).coerceAtLeast(g.perimeter * 0.5), i.height,
                    rollPrice = p.wallpaperRoll, gluePackPrice = p.wallpaperGlue))
            }
            WallFinish.TILE -> parts += tile(g.wallsNet, i.wallTileACm, i.wallTileBCm, p.wallTileM2)
        }
        when (i.floor) {
            FloorFinish.NONE -> {}
            FloorFinish.LAMINATE -> parts += laminate()
            FloorFinish.TILE -> parts += tile(g.floor, i.floorTileACm, i.floorTileBCm, p.floorTileM2)
            FloorFinish.SCREED -> parts += screed()
            FloorFinish.SCREED_LAMINATE -> { parts += screed(); parts += laminate() }
            FloorFinish.SCREED_TILE -> { parts += screed(); parts += tile(g.floor, i.floorTileACm, i.floorTileBCm, p.floorTileM2) }
        }
        when (i.ceiling) {
            CeilingFinish.NONE -> {}
            CeilingFinish.PAINT -> { parts += putty(g.ceiling, 1.0); parts += paint(g.ceiling) }
            CeilingFinish.PLASTER_PAINT -> { parts += plaster(g.ceiling, false); parts += putty(g.ceiling, 1.0); parts += paint(g.ceiling) }
        }
        if (i.wall == WallFinish.TILE && i.floor in listOf(FloorFinish.TILE, FloorFinish.SCREED_TILE) &&
            i.wallTileACm == i.floorTileACm && i.wallTileBCm == i.floorTileBCm && p.wallTileM2 == p.floorTileM2) {
            warnings += "Devor va pol plitkasi bir xil — ular bitta qatorga birlashtirildi."
        }
        warnings += "Materiallar sarfi umumiy me'yorlar bo'yicha. Aniqroq sozlash uchun alohida hisoblagichlardan foydalaning."

        val info = listOf(
            InfoLine("Pol maydoni", g.floor, "m²"),
            InfoLine("Shift maydoni", g.ceiling, "m²"),
            InfoLine("Perimetr", g.perimeter, "m"),
            InfoLine("Devorlar (umumiy)", g.wallsGross, "m²"),
            InfoLine("Eshik va derazalar", g.openings, "m²"),
            InfoLine("Devorlar (ishlanadigan)", g.wallsNet, "m²"),
            InfoLine("Xona hajmi", g.volume, "m³"),
        )
        return CalcResult("${i.name}: ${Fmt.num(i.length)}×${Fmt.num(i.width)}×${Fmt.num(i.height)} m",
            info, merge(parts.flatMap { it.materials }), warnings)
    }

    /** Nomi, birligi, narxi va zaxirasi bir xil qatorlarni bitta qatorga yig'adi (masalan, devor va shift bo'yog'i). */
    fun merge(lines: List<MaterialLine>): List<MaterialLine> =
        lines.groupBy { listOf(it.name, it.unit, it.unitPrice, it.reservePercent, it.wholeUnits) }
            .map { (_, group) -> group.first().copy(exact = group.sumOf { it.exact }) }
}
