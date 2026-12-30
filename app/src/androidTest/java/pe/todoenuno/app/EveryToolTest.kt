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
import pe.todoenuno.catalog.ToolCatalog
import pe.todoenuno.design.Appearance
import pe.todoenuno.design.ThemeMode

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

    @Test fun everyToolOpensInLightAndDark() {
        listOfNotNull(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 })
            .forEach { instrumentation.uiAutomation.grantRuntimePermission(context.packageName, it) }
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
