package pe.todoenuno.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.todoenuno.catalog.ToolCatalog

class ToolRoutingTest {
    @Test fun everyCatalogToolHasRoute() {
        ToolCatalog.tools.forEach { tool ->
            assertNotNull("Falta ruta: ${tool.id}", ToolRouting.domain(tool.id))
        }
        assertEquals(66, ToolCatalog.tools.size)
        assertEquals(66, ToolCatalog.tools.map { it.id }.distinct().size)
    }

    @Test fun newToolsAreRouted() {
        listOf("2048","breakout","fifteen").forEach { id ->
            assertEquals(ToolDomain.GAMES,ToolRouting.domain(id))
        }
        assertEquals(ToolDomain.PERU, ToolRouting.domain("weather"))
        assertEquals(ToolDomain.PARANORMAL, ToolRouting.domain("paranormal"))
    }
    @Test fun everyToolHasItsOwnIcon() {
        ToolCatalog.tools.forEach { assertTrue("Falta icono: ${it.id}", ToolVisuals.hasIcon(it.id)) }
    }
    @Test fun invalidIdDoesNotCrashNavigation() {
        assertNull(ToolRouting.domain("fake_tool"))
    }
}
