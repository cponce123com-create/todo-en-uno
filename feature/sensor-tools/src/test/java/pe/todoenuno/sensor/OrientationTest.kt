package pe.todoenuno.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrientationTest {
    @Test fun mirandoAlEsteElNorteQuedaALaIzquierda() {
        assertEquals(270f, dialAngle(0f, 90f), 0.001f)
        assertEquals(0f, dialAngle(90f, 90f), 0.001f)
        assertEquals(180f, dialAngle(0f, 180f), 0.001f)
    }
    @Test fun nivelSobreMesa() {
        assertEquals(0f, tilt(0f, 0f, 9.8f).first, 0.001f)
        // Borde derecho levantado: eje X apunta hacia arriba. Borde superior levantado: eje Y.
        assertTrue(tilt(1f, 0f, 9.7f).first > 5f)
        assertTrue(tilt(0f, 1f, 9.7f).second > 5f)
    }
}
