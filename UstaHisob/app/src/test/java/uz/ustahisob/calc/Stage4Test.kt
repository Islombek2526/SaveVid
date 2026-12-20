package uz.ustahisob.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class Stage4Test {

    @Test fun surface() {
        assertEquals(12.0, Surface.floor(4.0, 3.0), 1e-9)
        // 2·(4+3)·2,7 − 3,5 = 34,3
        assertEquals(34.3, Surface.walls(4.0, 3.0, 2.7, 3.5), 1e-9)
    }

    @Test fun tile_pieces_glue_grout() {
        val r = TileCalculator.calculate(TileCalculator.Input(10.0, 30.0, 30.0, jointMm = 2.0, reservePercent = 0.0))
        // 10 / (0,302²) = 109,6 → 110 dona
        assertEquals(110.0, r.materials[0].purchase, 0.0)
        // yelim 3,5 kg/m² × 10 = 35 kg → 1,4 → 2 qop
        assertEquals(2.0, r.materials[1].purchase, 0.0)
        // fuga: (300+300)/(300·300)·2·8·1,6 = 0,1707 kg/m² × 10 = 1,707 kg
        assertEquals(1.707, r.materials[2].exact, 0.001)
    }

    @Test fun tile_boxes_and_price() {
        val r = TileCalculator.calculate(TileCalculator.Input(10.0, 30.0, 60.0, jointMm = 0.0, reservePercent = 10.0,
            m2PerBox = 1.44, pricePerM2 = 100_000.0))
        // 10 m² + 10% = 11 m² / 1,44 = 7,64 → 8 quti × 144 000
        assertEquals(8.0, r.materials[0].purchase, 0.0)
        assertEquals(1_152_000.0, r.materials[0].totalPrice, 1e-6)
    }

    @Test fun laminate() {
        val r = LaminateCalculator.calculate(LaminateCalculator.Input(20.0, perimeter = 18.0, doorsWidth = 0.8,
            reservePercent = 5.0, m2PerPack = 2.131))
        // 21 / 2,131 = 9,85 → 10 qadoq
        assertEquals(10.0, r.materials[0].purchase, 0.0)
        // podlojka 22 / 10 → 3 rulon
        assertEquals(3.0, r.materials[1].purchase, 0.0)
        // plintus 17,2 m × 1,1 / 2,5 = 7,57 → 8
        assertEquals(8.0, r.materials[2].purchase, 0.0)
    }

    @Test fun paint() {
        val r = PaintCalculator.calculate(PaintCalculator.Input(50.0, reservePercent = 0.0))
        // 50 × 0,12 × 2 = 12 l → 2 banka (10 l)
        assertEquals(1.2, r.materials[0].exact, 1e-9)
        assertEquals(2.0, r.materials[0].purchase, 0.0)
        assertEquals(1.0, r.materials[1].purchase, 0.0)  // grunt 5 l → 1 banka
    }

    @Test fun plaster_gypsum() {
        val r = PlasterCalculator.plaster(PlasterCalculator.PlasterInput(30.0, 15.0, reservePercent = 0.0, wallLength = 10.0, wallHeight = 2.7))
        // 30 × 15 × 0,85 = 382,5 kg / 30 = 12,75 → 13 qop
        assertEquals(13.0, r.materials[0].purchase, 0.0)
        // mayak: ceil(10/1,3)+1 = 9
        assertEquals(9.0, r.materials[2].purchase, 0.0)
    }

    @Test fun plaster_cementSand_usesMortar() {
        val r = PlasterCalculator.plaster(PlasterCalculator.PlasterInput(10.0, 20.0, PlasterCalculator.PlasterType.CEMENT_SAND, reservePercent = 0.0))
        // 0,2 m³ qorishma 1:4 → sement 0,2·1,3/5·1300/50 = 1,352 qop
        assertEquals(1.352, r.materials[0].exact, 0.001)
    }

    @Test fun putty() {
        val r = PlasterCalculator.putty(PlasterCalculator.PuttyInput(40.0, 2.0, 0.5, reservePercent = 0.0))
        // start 88 kg → 3,52 → 4 qop; finish 22 kg → 1 qop
        assertEquals(4.0, r.materials[0].purchase, 0.0)
        assertEquals(1.0, r.materials[1].purchase, 0.0)
        assertThrows(CalcInputException::class.java) { PlasterCalculator.putty(PlasterCalculator.PuttyInput(10.0, 0.0, 0.0)) }
    }
}
