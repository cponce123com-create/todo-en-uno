package pe.todoenuno.math

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class CalcInputTest {
    private fun type(vararg keys: String) = keys.fold("") { text, key -> CalcInput.press(text, key) }
    private fun solve(vararg keys: String) =
        ScientificExpressionEngine.evaluate(CalcInput.closed(type(*keys))).getOrThrow().display

    @Test fun operacionesBasicas() {
        assertEquals("5", solve("2", "+", "3"))
        assertEquals("14", solve("2", "+", "3", "×", "4"))
        assertEquals("0.3", solve(".", "1", "+", ".", "2"))
        assertEquals("-6", solve("2", "×", "−", "3"))
    }
    @Test fun numerosGrandesNoSeCortan() {
        assertEquals(1e24, ScientificExpressionEngine.evaluate("1000000000000×1000000000000").getOrThrow().display.toDouble(), 1e10)
    }
    @Test fun corrigeOperadoresYPuntos() {
        assertEquals("5×", type("5", "+", "×"))
        assertEquals("1.5", type("1", ".", ".", "5"))
        assertEquals("", type("×"))
        assertEquals("(2+3)", type("()", "2", "+", "3", "()"))
    }
    @Test fun borrarQuitaLaFuncionCompleta() {
        assertEquals("", type("asin", "⌫"))
        assertEquals("2+", type("2", "+", "√", "⌫"))
        assertEquals("1", type("1", "2", "⌫"))
    }
    @Test fun despuesDeIgual() {
        assertEquals("7", CalcInput.press("12", "7", justSolved = true))
        assertEquals("12+", CalcInput.press("12", "+", justSolved = true))
    }
    @Test fun formatoConMiles() {
        assertEquals("1,234,567.891+√(16)", CalcInput.pretty("1234567.891+sqrt(16)"))
    }
    @Test fun dinero() {
        assertEquals(84.7457, FinancialMath.withoutTax(100.0, 18.0).first, 0.0001)
        assertEquals(72.0, FinancialMath.discounted(100.0, 20.0, 10.0), 0.0001)
        assertEquals(2.5324, FinancialMath.monthlyRate(35.0) * 100, 0.001)
        assertEquals(1120.0, FinancialMath.savings(1000.0, 10.0, 0.0, 12), 0.0001)
        assertEquals(1100.0, FinancialMath.savings(1000.0, 0.0, 10.0, 12), 0.0001)
    }
    @Test fun fechas() {
        assertEquals(5, DateMath.weekdays(LocalDate.of(2026, 12, 25), LocalDate.of(2027, 1, 1)))
        assertEquals(1, DateMath.weekdays(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 4)))
        assertEquals(LocalDate.of(2027, 2, 28), DateMath.nextBirthday(LocalDate.of(2000, 2, 29), LocalDate.of(2026, 12, 29)))
        assertEquals(LocalDate.of(2026, 12, 29), DateMath.nextBirthday(LocalDate.of(1990, 12, 29), LocalDate.of(2026, 12, 29)))
    }
    @Test fun unidadesLocales() {
        assertEquals(46.0, UnitConverter.convert(1.0, UnitGroup.MASS, "qq", "kg"), 1e-9)
        assertEquals("0.621371", UnitConverter.show(UnitConverter.convert(1.0, UnitGroup.LENGTH, "km", "mi")))
        assertEquals("1", UnitConverter.show(UnitConverter.convert(100.0, UnitGroup.LENGTH, "cm", "m")))
    }
}
