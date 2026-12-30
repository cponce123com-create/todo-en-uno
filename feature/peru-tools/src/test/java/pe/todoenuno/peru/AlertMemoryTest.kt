package pe.todoenuno.peru

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertMemoryTest {
    private fun quake(id: String) = QuakeReport(5.0, 10.0, "", "", "", null, null, eventId = id)

    @Test fun nuevoSismoSeRecuerdaAunqueLaMemoriaEsteLlena() {
        val full = (1..500).map { "viejo$it" }.toSet()
        val next = QuakeAlerts.remember(full, listOf(quake("nuevo")))
        assertTrue("nuevo" in next)
        assertEquals(500, next.size)
    }
    @Test fun tiempoTranscurrido() {
        assertEquals("hace un momento", agoText(1_000, 2_000))
        assertEquals("hace 5 min", agoText(0, 300_000))
        assertEquals("hace 3 h", agoText(0, 3 * 3_600_000L))
        assertEquals("ayer", agoText(0, 30 * 3_600_000L))
    }
}
