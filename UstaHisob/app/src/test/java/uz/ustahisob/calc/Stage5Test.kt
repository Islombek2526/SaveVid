package uz.ustahisob.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.ustahisob.calc.RoomCalculator.Opening
import uz.ustahisob.calc.RoomCalculator.OpeningType

class Stage5Test {

    private val ops = listOf(Opening(OpeningType.DOOR, 0.9, 2.1), Opening(OpeningType.WINDOW, 1.5, 1.5, 2))

    @Test fun geometry() {
        val g = RoomCalculator.geometry(5.0, 4.0, 2.8, ops)
        assertEquals(20.0, g.floor, 1e-9)
        assertEquals(18.0, g.perimeter, 1e-9)
        assertEquals(50.4, g.wallsGross, 1e-9)
        assertEquals(1.89 + 4.5, g.openings, 1e-9)
        assertEquals(50.4 - 6.39, g.wallsNet, 1e-9)
        assertEquals(56.0, g.volume, 1e-9)
        assertEquals(0.9, g.doorsWidth, 1e-9)
        assertEquals(3.9, g.openingsWidth, 1e-9)
    }

    @Test fun geometry_invalid() {
        assertThrows(CalcInputException::class.java) {
            RoomCalculator.geometry(3.0, 3.0, 2.5, listOf(Opening(OpeningType.DOOR, 0.9, 3.0)))
        }
    }

    @Test fun wallpaper() {
        // 18 m / 1,06 = 17 polosa; 10,05 / 2,9 = 3 polosa/rulon → 6 rulon
        val r = WallpaperCalculator.calculate(WallpaperCalculator.Input(18.0, 2.8))
        assertEquals(17.0, r.info[0].value, 0.0)
        assertEquals(6.0, r.materials[0].purchase, 0.0)
        assertEquals(2.0, r.materials[1].purchase, 0.0)
    }

    @Test fun room_paintWallsAndCeiling_mergesPaint() {
        val r = RoomCalculator.calculate(RoomCalculator.Input(
            length = 5.0, width = 4.0, height = 2.8, openings = ops,
            wall = RoomCalculator.WallFinish.PAINT, floor = RoomCalculator.FloorFinish.NONE,
            ceiling = RoomCalculator.CeilingFinish.PAINT, reservePercent = 0.0,
        ))
        val paint = r.materials.filter { it.name.startsWith("Bo'yoq") }
        assertEquals(1, paint.size)
        // (44,01 + 20) × 0,12 × 2 = 15,3624 l → 1,53624 banka
        assertEquals(1.53624, paint[0].exact, 1e-6)
    }

    @Test fun room_laminate_plinthExcludesDoors() {
        val r = RoomCalculator.calculate(RoomCalculator.Input(
            length = 5.0, width = 4.0, height = 2.8, openings = ops,
            wall = RoomCalculator.WallFinish.NONE, floor = RoomCalculator.FloorFinish.LAMINATE,
            ceiling = RoomCalculator.CeilingFinish.NONE,
        ))
        val plinth = r.materials.first { it.name.startsWith("Plintus") }
        // (18 − 0,9) / 2,5 = 6,84
        assertEquals(6.84, plinth.exact, 1e-9)
        assertTrue(r.materials.any { it.name.startsWith("Laminat") })
    }

    @Test fun room_prices_total() {
        val r = RoomCalculator.calculate(RoomCalculator.Input(
            length = 3.0, width = 3.0, height = 2.5,
            wall = RoomCalculator.WallFinish.NONE, floor = RoomCalculator.FloorFinish.SCREED,
            ceiling = RoomCalculator.CeilingFinish.NONE, reservePercent = 0.0,
            prices = RoomCalculator.Prices(cementBag = 50_000.0, sandM3 = 100_000.0),
        ))
        // 9 m² × 50 mm = 0,45 m³, 1:3 → sement 0,45·1,3/4·1300/50 = 3,80 → 4 qop; qum 0,4388 → 0,44 m³
        assertEquals(4.0, r.materials[0].purchase, 0.0)
        assertEquals(0.44, r.materials[1].purchase, 1e-9)
        assertEquals(200_000.0 + 44_000.0, r.total, 1e-6)
    }
}
