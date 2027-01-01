package pe.todoenuno.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.todoenuno.catalog.ToolCatalog
import pe.todoenuno.catalog.ToolCategory
import pe.todoenuno.games.Games

class ToolRoutingTest {
    @Test fun everyCatalogToolHasRoute() {
        ToolCatalog.tools.forEach { tool ->
            assertNotNull("Falta ruta: ${tool.id}", ToolRouting.domain(tool.id))
        }
        assertEquals(72, ToolCatalog.tools.size)
        assertEquals(72, ToolCatalog.tools.map { it.id }.distinct().size)
    }

    @Test fun newToolsAreRouted() {
        // Cada juego del catálogo tiene su pantalla, y cada pantalla está en el catálogo.
        assertEquals(ToolCatalog.tools.filter { it.category == ToolCategory.JUEGOS }.map { it.id to it.title }.toSet(), Games.all.map { it.id to it.title }.toSet())
        Games.all.forEach { assertEquals(ToolDomain.GAMES, ToolRouting.domain(it.id)) }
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
