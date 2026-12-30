package pe.todoenuno.documents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuadTest {
    @Test fun esquinasNormales() = assertTrue(Quad.START.usable())
    @Test fun esquinasCruzadasSeRechazan() {
        val (a, b, c, d) = Quad.START.points
        assertFalse(Quad(listOf(b, a, c, d)).usable())
        assertFalse(Quad(listOf(a, b, .3f to .2f, d)).usable())
    }
    @Test fun tamanos() {
        assertEquals("1 KB", fileSize(12))
        assertEquals("2.5 MB", fileSize(2_500_000))
    }
}
