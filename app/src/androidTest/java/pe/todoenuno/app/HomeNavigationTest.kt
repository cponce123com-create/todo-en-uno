package pe.todoenuno.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pruebas end-to-end del inicio real con DataStore y Navigation Compose.
 * Se ejecutan en emulador; no son solo capturas estáticas.
 */
@RunWith(AndroidJUnit4::class)
class HomeNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun navigationAndFavoritesWorkInOneSession() {
        compose.onNodeWithTag("tab_all").performClick()
        compose.onNodeWithTag("tool_search").performTextInput("calculadora")
        compose.onNodeWithTag("tool_calculator").performClick()
        compose.onNodeWithContentDescription("Información").performClick()
        compose.onNodeWithText("Poner en la pantalla de inicio").assertExists()
        compose.onNodeWithContentDescription("Volver a la herramienta").performClick()
        compose.onNodeWithContentDescription("Información").assertExists()
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithTag("tab_all").assertExists()

        compose.onNodeWithTag("tab_all").performClick()
        compose.onNodeWithTag("tool_search").performTextInput("metrónomo compás")
        val add = "Añadir Metrónomo a favoritos"
        compose.onNodeWithContentDescription(add).performClick()
        compose.onNodeWithTag("tab_favorites").performClick()
        compose.waitUntil(7_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("tool_metronome"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("tool_metronome").assertExists()
        compose.onNodeWithContentDescription("Quitar Metrónomo de favoritos").performClick()
        compose.waitUntil(7_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("tool_metronome"))
                .fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithTag("tool_metronome").assertDoesNotExist()
    }

    @Test fun earthquakeReportsAreProminentFromHome() {
        compose.onNodeWithTag("priority_earthquake").performClick()
        compose.onNodeWithText("Sismos registrados en Perú").assertExists()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        android.os.SystemClock.sleep(700)
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val folder = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        val image = instrumentation.uiAutomation.takeScreenshot()?.copy(android.graphics.Bitmap.Config.ARGB_8888, false) ?: return
        java.io.File(folder).mkdirs()
        java.io.File(folder, "con_datos_$name.jpg").outputStream().use {
            android.graphics.Bitmap.createScaledBitmap(image, image.width / 2, image.height / 2, true)
                .compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, it)
        }
    }

    @Test fun catalogFavoritesAndSettingsOpen() {
        compose.onNodeWithTag("tab_all").performClick()
        shot("zz_catalogo")
        compose.onNodeWithContentDescription("Ver en lista").performClick()
        shot("zz_catalogo_lista")
        compose.onNodeWithContentDescription("Ver en cuadrícula").performClick()
        compose.onNodeWithTag("tab_favorites").performClick()
        shot("zz_favoritos")
        compose.onNodeWithTag("tab_settings").performClick()
        compose.onNodeWithText("Guardar copia").assertExists()
        shot("zz_ajustes")
    }

    @Test fun noteIsSavedWhenLeavingWithoutPressingSave() {
        val text = "Nota de prueba ${System.nanoTime()}"
        compose.onNodeWithTag("tab_all").performClick()
        compose.onNodeWithTag("tool_search").performTextInput("se guardan solas")
        compose.onNodeWithTag("tool_notes").performClick()
        compose.waitUntil(7_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Nueva nota")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Nueva nota").performClick()
        compose.onNodeWithText("Escribe aquí…").performTextInput(text)
        shot("zz_nota")
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithText(text).assertExists()
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithTag("tool_notes").performClick()
        compose.waitUntil(7_000) { compose.onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().isNotEmpty() }
    }
}
