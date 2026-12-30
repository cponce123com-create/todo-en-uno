package pe.todoenuno.location

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlacesTest {
    @Test fun coordenadasPegadas() {
        assertEquals(-12.04 to -77.03, parsePoint("-12.04, -77.03"))
        assertEquals(-12.04 to -77.03, parsePoint("(-12.04,-77.03)"))
        assertEquals(1.0 to 2.0, parsePoint(" 1 2 "))
        assertNull(parsePoint("95, 10"))
        assertNull(parsePoint("Lima"))
    }
    @Test fun diferenciasHorarias() {
        assertEquals("Misma hora", offsetText(0))
        assertEquals("+6 h", offsetText(360))
        assertEquals("−2 h", offsetText(-120))
        assertEquals("+10:30 h", offsetText(630))
    }
    @Test fun todasLasCiudadesTienenZonaValida() {
        worldCities.forEach { ZoneId.of(it.zone) }
        assertEquals(worldCities.size, worldCities.map { it.name }.distinct().size)
    }
}
