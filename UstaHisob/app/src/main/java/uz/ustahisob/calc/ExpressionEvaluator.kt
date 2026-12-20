package uz.ustahisob.calc

/**
 * Oddiy kalkulyator uchun ifoda hisoblovchi: + − × ÷, qavslar, o'nli kasr, unar minus va foiz.
 * "200+10%" → 220, "50×10%" → 5 (oddiy kalkulyatorlardagi kabi).
 */
object ExpressionEvaluator {

    fun evaluate(expression: String): Double {
        val src = expression.replace(" ", "").replace('×', '*').replace('÷', '/').replace('−', '-').replace(',', '.')
        if (src.isEmpty()) throw CalcInputException("Ifoda bo'sh")
        val p = Parser(src)
        val v = p.parseExpr()
        if (p.pos != src.length) throw CalcInputException("Ifodada xato")
        if (v.isNaN() || v.isInfinite()) throw CalcInputException("Nolga bo'lish mumkin emas")
        return v
    }

    private class Parser(val s: String) {
        var pos = 0

        fun parseExpr(): Double {
            var left = parseTerm()
            while (pos < s.length && (s[pos] == '+' || s[pos] == '-')) {
                val op = s[pos++]
                val termStart = pos
                var right = parseTerm()
                // "a + b%" → a + a·b/100
                if (lastWasPercent && pos > termStart) right = left * right
                left = if (op == '+') left + right else left - right
            }
            return left
        }

        private var lastWasPercent = false

        fun parseTerm(): Double {
            var left = parseFactor()
            var percentOnly = lastWasPercent
            while (pos < s.length && (s[pos] == '*' || s[pos] == '/')) {
                val op = s[pos++]
                val right = parseFactor()
                left = if (op == '*') left * right else left / right
                percentOnly = false
            }
            lastWasPercent = percentOnly
            return left
        }

        fun parseFactor(): Double {
            if (pos < s.length && s[pos] == '-') { pos++; return -parseFactor() }
            if (pos < s.length && s[pos] == '+') { pos++; return parseFactor() }
            var v: Double
            if (pos < s.length && s[pos] == '(') {
                pos++
                v = parseExpr()
                if (pos >= s.length || s[pos] != ')') throw CalcInputException("Qavs yopilmagan")
                pos++
            } else {
                val start = pos
                while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
                if (start == pos) throw CalcInputException("Ifodada xato")
                v = s.substring(start, pos).toDoubleOrNull() ?: throw CalcInputException("Noto'g'ri son")
            }
            lastWasPercent = false
            if (pos < s.length && s[pos] == '%') { pos++; v /= 100.0; lastWasPercent = true }
            return v
        }
    }
}
