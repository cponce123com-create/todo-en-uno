package pe.todoenuno.daily

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyLogicTest {
    @Test fun separaElPrecio() {
        assertEquals(ListItem("leche", price = 4.5), Checklist.parse("leche 4.50"))
        assertEquals(ListItem("pan de molde", price = 8.9), Checklist.parse("pan de molde S/ 8,90"))
        assertEquals(ListItem("arroz", price = 5.0), Checklist.parse("arroz s/5"))
        assertEquals(ListItem("Huevos 12"), Checklist.parse("Huevos 12"))
        assertEquals(ListItem("jabón"), Checklist.parse(" jabón "))
    }
    @Test fun totalYPendientes() {
        val list = Checklist("1", "Mercado", listOf(ListItem("a", true, 2.5), ListItem("b", false, 1.0), ListItem("c")))
        assertEquals(3.5, list.total, 1e-9)
        assertEquals(2, list.left)
        assertTrue(list.asText().endsWith("Total: S/ 3.50"))
    }
    @Test fun csvNoEjecutaFormulas() {
        val csv = Expense.csv(listOf(Expense("1", 12.5, Spend.FOOD, "=SUMA(1) \"x\"", LocalDate.of(2026, 12, 29))))
        assertTrue(csv.endsWith("2026-12-29,Comida,\"'=SUMA(1) \"\"x\"\"\",12.50"))
    }
    @Test fun textoLargoSeParteSinPerderPalabras() {
        val text = "Una frase corta. ".repeat(200) + "x".repeat(1500)
        val parts = speechParts(text)
        assertTrue(parts.all { it.length <= 600 })
        assertEquals(text.filterNot { it.isWhitespace() }, parts.joinToString("").filterNot { it.isWhitespace() })
    }
    @Test fun sorteoSinRepetir() {
        val names = Luck.names("Ana\nLuis, Rosa\n\n Pedro ")
        assertEquals(listOf("Ana", "Luis", "Rosa", "Pedro"), names)
        repeat(50) { assertEquals(3, Luck.draw(names, 3).distinct().size) }
        assertEquals(4, Luck.draw(names, 10).size)
        assertTrue((1..200).map { Luck.between(6, 1) }.all { it in 1..6 })
    }
    @Test fun fechasCercanas() {
        val zone = ZoneId.of("America/Lima")
        fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
        val now = at("2026-12-29T20:00")
        assertTrue(whenText(at("2026-12-29T22:00"), now, zone).startsWith("Hoy"))
        assertTrue(whenText(at("2026-12-30T07:00"), now, zone).startsWith("Mañana"))
        assertTrue(whenText(at("2027-01-02T07:00"), now, zone).startsWith("Sábado"))
    }
}
