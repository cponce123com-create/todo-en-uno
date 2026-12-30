package pe.todoenuno.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class ScannedTest {
    @Test fun reconoceElContenido() {
        assertEquals(Scanned.Link("https://gob.pe"), Scanned.read(" https://gob.pe "))
        assertEquals(Scanned.Wifi("Casa;1", "a:b\\c"), Scanned.read("WIFI:T:WPA;S:Casa\\;1;P:a\\:b\\\\c;;"))
        assertEquals(Scanned.Phone("105"), Scanned.read("tel:105"))
        assertEquals(Scanned.Plain("javascript:alert(1)"), Scanned.read("javascript:alert(1)"))
        assertEquals(Scanned.Plain("7750182000321"), Scanned.read("7750182000321"))
    }
}
