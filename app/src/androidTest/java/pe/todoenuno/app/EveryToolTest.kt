package pe.todoenuno.app

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking
import pe.todoenuno.alerts.Alert
import pe.todoenuno.alerts.Alerts
import pe.todoenuno.alerts.Repeat
import pe.todoenuno.catalog.ToolCatalog
import pe.todoenuno.design.Appearance
import pe.todoenuno.design.ThemeMode
import pe.todoenuno.peru.Weather

/** Abre todas las herramientas en la app real: un cierre inesperado en cualquiera hace fallar la prueba. */
@RunWith(AndroidJUnit4::class)
class EveryToolTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { File(it).apply { mkdirs() } }

    /** De noche basta una muestra: todas comparten los mismos componentes. */
    private val darkSample = setOf("calculator", "countdown", "notes", "compass", "expenses", "sos", "qr", "periodic")

    private fun shot(name: String) {
        val image = instrumentation.uiAutomation.takeScreenshot() ?: return
        folder?.let { dir ->
            val copy = image.copy(Bitmap.Config.ARGB_8888, false)
            Bitmap.createScaledBitmap(copy, copy.width / 2, copy.height / 2, true).let { small ->
                File(dir, "$name.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 82, it) }
            }
        }
    }
    private fun intent(tool: String? = null) = Intent(context, MainActivity::class.java).apply {
        if (tool != null) { action = Intent.ACTION_VIEW; data = Uri.parse("todoenuno://tool/$tool") }
    }
    private fun theme(mode: ThemeMode) = instrumentation.runOnMainSync { Appearance.choose(context, newMode = mode) }

    /** Capturas con datos, para revisar el diseño en uso real. */
    @Test fun screensWithContent() {
        grantAll()
        File(context.filesDir, "quick_notes.json").writeText("""[{"id":"1","title":"Ideas del capítulo 4","text":"Que la carta aparezca en la mudanza.","updated":1798500000000,"pinned":true,"tone":"AMBER"},{"id":"2","title":"Medidas de la sala","text":"3.40 x 4.10","updated":1798400000000,"tone":"CYAN"},{"id":"3","title":"","text":"Llamar al electricista","updated":1798300000000}]""")
        File(context.filesDir, "lists.json").writeText("""[{"id":"1","name":"Mercado","items":[{"text":"Leche","done":true,"price":4.5},{"text":"Pan","done":false,"price":2},{"text":"Arroz","done":false,"price":18.9}]},{"id":"2","name":"Viaje","items":[{"text":"DNI","done":true}]}]""")
        val day = java.time.LocalDate.now().withDayOfMonth(1)
        File(context.filesDir, "expenses.json").writeText("""[{"id":"1","amount":84.5,"kind":"FOOD","note":"Mercado","day":"$day"},{"id":"2","amount":35,"kind":"TRANSPORT","note":"Colectivo a La Merced","day":"$day"},{"id":"3","amount":60,"kind":"HOME","note":"Luz","day":"$day"}]""")
        Alerts.save(context, Alert(Alerts.newId(context), "Pagar el Internet", "", System.currentTimeMillis() + 80_000_000L, repeat = Repeat.MONTHLY))
        runCatching { runBlocking { Weather.fetch(context, Weather.search("San Ramón").first()) } }
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            theme(mode)
            ActivityScenario.launch<MainActivity>(intent()).use { SystemClock.sleep(2500); shot("con_datos_${mode.name}_inicio"); swipeUp(); shot("con_datos_${mode.name}_inicio2") }
            for (id in listOf("notes", "lists", "expenses", "reminders", "weather", "flashlight", "decide"))
                ActivityScenario.launch<MainActivity>(intent(id)).use { SystemClock.sleep(1800); shot("con_datos_${mode.name}_$id") }
        }
        theme(ThemeMode.SYSTEM)
    }
    private fun swipeUp() {
        instrumentation.uiAutomation.executeShellCommand("input swipe 500 1400 500 300 250").close()
        SystemClock.sleep(1500)
    }

    private fun grantAll() = listOfNotNull(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 })
        .forEach { instrumentation.uiAutomation.grantRuntimePermission(context.packageName, it) }

    @Test fun everyToolOpensInLightAndDark() {
        grantAll()
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            theme(mode)
            ActivityScenario.launch<MainActivity>(intent()).use { SystemClock.sleep(2500); shot("00_inicio_${mode.name}") }
            ToolCatalog.tools.filter { mode == ThemeMode.LIGHT || it.id in darkSample }.forEach { tool ->
                ActivityScenario.launch<MainActivity>(intent(tool.id)).use { scenario ->
                    SystemClock.sleep(if (tool.id in setOf("weather", "earthquakes", "currency")) 4000 else 1300)
                    assertEquals("Se cerró ${tool.id}", Lifecycle.State.RESUMED, scenario.state)
                    shot("${mode.name}_${tool.id}")
                }
            }
        }
        theme(ThemeMode.SYSTEM)
    }
}
