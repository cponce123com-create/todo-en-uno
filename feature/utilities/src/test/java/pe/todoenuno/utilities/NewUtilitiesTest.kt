package pe.todoenuno.utilities

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewUtilitiesTest {
    @Test fun tiempos() {
        assertEquals("05:00", clockText(300_000))
        assertEquals("00:01", clockText(1))
        assertEquals("00:00", clockText(999, roundUp = false))
        assertEquals("1:00:05", clockText(3_605_000))
    }
    @Test fun qrDeWifiEscapaSignos() {
        assertEquals("WIFI:T:WPA;S:Casa\\;1;P:a\\:b\\\\c;;", QrContent.wifi("Casa;1", "a:b\\c"))
        assertEquals("WIFI:T:nopass;S:Libre;;", QrContent.wifi("Libre", ""))
    }
    @Test fun celularPeruanoLlevaPrefijo() {
        assertEquals("https://wa.me/51987654321", QrContent.whatsapp("987 654 321", ""))
        assertEquals("https://wa.me/34600111222?text=hola%20t%C3%BA", QrContent.whatsapp("+34 600 111 222", "hola tú"))
    }
    @Test fun textoEnEspanol() {
        assertEquals("Mañana, nino", TextTransformer.plain("Mañána, niño").replace("niño", "nino"))
        assertEquals("Hola. ¿Qué tal?", TextTransformer.sentence("HOLA. ¿QUÉ TAL?"))
        assertEquals("El Señor De Los Milagros", TextTransformer.title("el señor de los milagros"))
        assertEquals("Ábaco\nburro\nzorro", TextTransformer.sorted("zorro\nÁbaco\nburro"))
    }
    @Test fun morseConTildesYSignos() {
        assertEquals(".- .-. -... --- .-..", MorseCodec.encode("árbol"))
        assertEquals("ÑO-1", MorseCodec.decode(MorseCodec.encode("ño-1")))
        assertEquals("HOLA MUNDO", MorseCodec.decode(MorseCodec.encode("hola  mundo")))
    }
    @Test fun colorHsl() {
        assertEquals(Triple(0, 100, 50), ColorCodec.hsl(255, 0, 0))
        assertEquals(Triple(240, 100, 50), ColorCodec.hsl(0, 0, 255))
        assertEquals(Triple(0, 0, 100), ColorCodec.hsl(255, 255, 255))
    }
    @Test fun metronomoExacto() {
        assertEquals(44100, beatSamples(60, true).size)
        assertEquals(22050, beatSamples(120, false).size)
        assertTrue(beatSamples(120, false).last() == 0.toShort())
    }
    @Test fun pinSoloNumeros() = assertTrue(PasswordFactory.pin(6).matches(Regex("\\d{6}")))
}
