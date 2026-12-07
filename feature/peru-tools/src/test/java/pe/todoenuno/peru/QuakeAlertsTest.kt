package pe.todoenuno.peru

import org.junit.Assert.assertEquals
import org.junit.Test

class QuakeAlertsTest {
    @Test fun usgsDecoderKeepsPeruAndDropsFarEvents() {
        val json="""{"features":[
          {"id":"pe-1","properties":{"mag":4.7,"time":1794036436000,"place":"off Peru"},"geometry":{"coordinates":[-79.7,-3.4,38]}},
          {"id":"jp-1","properties":{"mag":5.1,"time":1794036436000,"place":"Japan"},"geometry":{"coordinates":[140,35,10]}}
        ]}"""
        val peru=QuakeAlerts.decodeUsgs(json)
        assertEquals(1,peru.size)
        assertEquals("pe-1",peru.single().eventId)
        assertEquals("USGS",peru.single().source)
    }

    @Test fun nearDuplicateReportsPreferIgp() {
        val igp=QuakeReport(4.6,20.0,"07/11/2026","02:27:16","Costa peruana",-3.4,-79.7,
            source="IGP / CENSIS",eventId="igp-1",eventTimeMillis=1_794_036_436_000L)
        val usgs=igp.copy(source="USGS",eventId="usgs-1",eventTimeMillis=1_794_036_500_000L)
        val merged=QuakeAlerts.deduplicate(listOf(usgs,igp))
        assertEquals(1,merged.size)
        assertEquals("igp-1",merged.single().eventId)
    }
}
