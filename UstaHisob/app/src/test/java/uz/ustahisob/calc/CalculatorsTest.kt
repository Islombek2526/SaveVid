package uz.ustahisob.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CalculatorsTest {

    @Test fun brick_perCubicMeter_matchesNorm() {
        // Oddiy g'isht, 10 mm chok: ~394 dona/m³ (ma'lumotnomalardagi me'yor)
        val r = BrickCalculator.calculate(BrickCalculator.Input(10.0, 3.0, reservePercent = 0.0))
        assertEquals(394.5, r.info[2].value, 0.5)
        // 10×3×0,25 = 7,5 m³ → ~2959 dona
        assertEquals(2959.0, r.materials[0].exact, 1.0)
        assertEquals(2959.0, r.materials[0].purchase, 0.0)
    }

    @Test fun brick_reserveAndPrice() {
        val r = BrickCalculator.calculate(
            BrickCalculator.Input(10.0, 3.0, openingsArea = 2.0, reservePercent = 5.0, brickPrice = 1000.0)
        )
        val b = r.materials[0]
        // 28 m² × 0,25 = 7 m³ × 394,5 = 2761,6 → +5% = 2899,7 → 2900
        assertEquals(2900.0, b.purchase, 0.0)
        assertEquals(2_900_000.0, b.totalPrice, 0.0)
    }

    @Test fun brick_openingsLargerThanWall_throws() {
        assertThrows(CalcInputException::class.java) {
            BrickCalculator.calculate(BrickCalculator.Input(2.0, 2.0, openingsArea = 5.0))
        }
    }

    @Test fun block_glue() {
        val r = BlockCalculator.calculate(BlockCalculator.Input(10.0, 3.0, reservePercent = 0.0))
        // 30 m² / (0,603 × 0,303) = 164,2
        assertEquals(164.2, r.materials[0].exact, 0.1)
        // 30 × 0,2 = 6 m³ × 25 kg = 150 kg = 6 qop
        assertEquals(6.0, r.materials[1].purchase, 0.0)
    }

    @Test fun concrete_slab() {
        val r = ConcreteCalculator.calculate(
            ConcreteCalculator.Input(ConcreteCalculator.Shape.Slab(5.0, 4.0, 0.1), reservePercent = 0.0)
        )
        assertEquals(2.0, r.materials[0].exact, 1e-9)
        // M200: 2 × 290 / 50 = 11,6 → 12 qop
        assertEquals(12.0, r.materials[1].purchase, 0.0)
    }

    @Test fun concrete_column() {
        val v = ConcreteCalculator.Shape.Column(0.3, 3.0, 4).volume()
        assertEquals(0.848, v, 0.001)
    }

    @Test fun mortar_1to4() {
        val r = MortarCalculator.calculate(MortarCalculator.Input(1.0, reservePercent = 0.0))
        // 1,3 m³ quruq: sement 0,26 m³ = 338 kg = 6,76 qop; qum 1,04 m³
        assertEquals(6.76, r.materials[0].exact, 0.01)
        assertEquals(7.0, r.materials[0].purchase, 0.0)
        assertEquals(1.04, r.materials[1].exact, 0.001)
    }

    @Test fun bulk_compacted_trucks() {
        val r = BulkCalculator.calculate(BulkCalculator.Input(100.0, 100.0, reservePercent = 0.0, truckM3 = 10.0))
        assertEquals(11.5, r.materials[0].exact, 1e-9)
        assertEquals(2.0, r.info.last().value, 0.0)
    }

    @Test fun unit_conversion() {
        val c = UnitConverter.Category.AREA.units
        assertEquals(6.0, UnitConverter.convert(600.0, c[1], c[2]), 1e-9) // 600 m² = 6 sotix
    }

    @Test fun expressions() {
        assertEquals(14.0, ExpressionEvaluator.evaluate("2+3×4"), 1e-9)
        assertEquals(20.0, ExpressionEvaluator.evaluate("(2+3)×4"), 1e-9)
        assertEquals(220.0, ExpressionEvaluator.evaluate("200+10%"), 1e-9)
        assertEquals(180.0, ExpressionEvaluator.evaluate("200−10%"), 1e-9)
        assertEquals(5.0, ExpressionEvaluator.evaluate("50×10%"), 1e-9)
        assertEquals(-1.5, ExpressionEvaluator.evaluate("-3÷2"), 1e-9)
        assertEquals(2.5, ExpressionEvaluator.evaluate("1,5+1"), 1e-9)
        assertThrows(CalcInputException::class.java) { ExpressionEvaluator.evaluate("5÷0") }
        assertThrows(CalcInputException::class.java) { ExpressionEvaluator.evaluate("(2+3") }
    }

    @Test fun formatting() {
        assertEquals("1 250 000 so'm", Fmt.som(1_250_000.0))
        assertEquals("2,5", Fmt.num(2.5))
        assertEquals(1250.5, Fmt.parse("1 250,5")!!, 1e-9)
    }
}
