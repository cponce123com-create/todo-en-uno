package pe.todoenuno.app

import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pe.todoenuno.games.GameInfo
import pe.todoenuno.games.Games

/** Juega de verdad: toca la pantalla del emulador como lo haría una persona. */
@RunWith(AndroidJUnit4::class)
class GamesTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val automation = instrumentation.uiAutomation
    private val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { File(it).apply { mkdirs() } }

    @Before fun clean() {
        context.getSharedPreferences("juegos", 0).edit().clear().commit()
        // Android explica la pantalla completa la primera vez; aquí ese aviso taparía el juego.
        automation.executeShellCommand("settings put secure immersive_mode_confirmations confirmed").close()
        // Un emulador lento puede mostrar «no responde» de otra app encima.
        automation.executeShellCommand("settings put global hide_error_dialogs 1").close()
        automation.executeShellCommand("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS").close()
        SystemClock.sleep(300)
    }

    private fun shot(name: String) {
        val image = automation.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false) ?: return
        folder?.let { dir -> File(dir, "juego_$name.jpg").outputStream().use { Bitmap.createScaledBitmap(image, image.width / 2, image.height / 2, true).compress(Bitmap.CompressFormat.JPEG, 84, it) } }
    }
    private fun search(node: AccessibilityNodeInfo?, text: String): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.contentDescription?.toString() == text || node.text?.toString() == text) return node
        for (i in 0 until node.childCount) search(node.getChild(i), text)?.let { return it }
        return null
    }
    private fun find(text: String, wait: Long = 8000): Rect? {
        val limit = SystemClock.uptimeMillis() + wait
        do {
            // refresh() descarta los nodos que ya no están en pantalla.
            search(automation.rootInActiveWindow, text)?.takeIf { it.refresh() }?.let { return Rect().apply(it::getBoundsInScreen) }
            SystemClock.sleep(150)
        } while (SystemClock.uptimeMillis() < limit)
        return null
    }
    private fun need(text: String): Rect { val at = find(text); if (at == null) shot("zz_fallo_$text"); assertNotNull("No se encontró «$text»", at); return at!! }

    /** Un dedo que recorre los puntos dados, en píxeles de pantalla. */
    private fun finger(hold: Long, vararg points: Pair<Float, Float>) {
        val start = SystemClock.uptimeMillis()
        fun send(action: Int, x: Float, y: Float) = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0)
            .apply { source = InputDevice.SOURCE_TOUCHSCREEN }.also { automation.injectInputEvent(it, true); it.recycle() }
        send(MotionEvent.ACTION_DOWN, points[0].first, points[0].second)
        for (i in 1 until points.size) for (k in 1..8) {
            val (x0, y0) = points[i - 1]; val (x1, y1) = points[i]
            send(MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * k / 8, y0 + (y1 - y0) * k / 8)
            SystemClock.sleep(12)
        }
        SystemClock.sleep(hold)
        send(MotionEvent.ACTION_UP, points.last().first, points.last().second)
    }
    private fun press(at: Rect, hold: Long = 50) = finger(hold, at.exactCenterX() to at.exactCenterY())
    private fun press(text: String, hold: Long = 50) = press(need(text), hold)
    private fun back() { instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK); SystemClock.sleep(500) }

    private fun open(info: GameInfo) = ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java).apply { action = Intent.ACTION_VIEW; data = Uri.parse("todoenuno://tool/${info.id}") })

    /** Buscar un botón obliga a la app a esperar un cuadro por cada nodo; en los juegos en movimiento se toca por posición. */
    private fun playing(info: GameInfo, quick: Boolean = false, play: (width: Float, height: Float) -> Unit) {
        open(info).use { scenario ->
            need(info.title); SystemClock.sleep(700)
            shot("${info.id}_1_menu")
            lateinit var activity: MainActivity
            scenario.onActivity { activity = it }
            press("Jugar")
            if (quick) SystemClock.sleep(700) else { need("Pausa"); SystemClock.sleep(400) }
            // Sin esperar a que la app quede quieta: un juego en marcha nunca lo está.
            instrumentation.runOnMainSync {
                val decor = activity.window.decorView
                assertFalse("${info.id}: barras visibles", ViewCompat.getRootWindowInsets(decor)!!.isVisible(WindowInsetsCompat.Type.statusBars()))
                assertEquals(info.id, if (info.landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, activity.requestedOrientation)
                assertEquals("${info.id}: orientación", info.landscape, decor.width > decor.height)
            }
            val screen = Rect().also { automation.rootInActiveWindow.getBoundsInScreen(it) }
            play(screen.width().toFloat(), screen.height().toFloat())
            shot("${info.id}_2_jugando")
            // Un juego de acción puede haber terminado; si sigue, «atrás» lo pausa y no lo cierra.
            if (find("Pausa", 300) != null) {
                back()
                if (find("En pausa", 1500) != null) { press("Continuar"); need("Pausa"); back() }
            }
            SystemClock.sleep(900)
            shot("${info.id}_3_final")
            assertTrue("${info.id}: sin salida", find("Salir") != null)
            press("Salir")
            need("Inicio")
            var bars = false
            val limit = SystemClock.uptimeMillis() + 5000
            while (!bars && SystemClock.uptimeMillis() < limit) { SystemClock.sleep(200); scenario.onActivity { bars = ViewCompat.getRootWindowInsets(it.window.decorView)!!.isVisible(WindowInsetsCompat.Type.statusBars()) } }
            assertTrue("${info.id}: no volvieron las barras", bars)
        }
    }
    private fun frames(id: String) {
        val text = android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("dumpsys gfxinfo ${context.packageName}")).bufferedReader().use { it.readText() }
        folder?.let { File(it, "cuadros_$id.txt").writeText(text.lineSequence().filter { line -> line.startsWith("Total frames") || line.startsWith("Janky") || line.contains("percentile") || line.startsWith("Number") }.joinToString("\n")) }
    }
    private fun game(id: String) = Games.find(id)!!

    @Test fun snake() {
        context.getSharedPreferences("juegos", 0).edit().putInt("option_snake", 1).commit()
        playing(game("snake"), true) { w, h -> SystemClock.sleep(900); shot("snake_2_avance"); press("Arriba"); SystemClock.sleep(300); press("Derecha"); SystemClock.sleep(200); finger(60, w / 2 to h * .3f, w / 2 to h * .45f); SystemClock.sleep(600); press("Izquierda"); SystemClock.sleep(500) }
    }
    @Test fun bricks() = playing(game("breakout")) { w, h ->
        val launch = need("Lanzar la bola"); val right = need("Mover a la derecha"); val left = need("Mover a la izquierda")
        press(launch); repeat(4) { press(right, 350); press(left, 500); finger(100, w * .3f to h * .5f, w * .6f to h * .5f); press(launch) }
    }
    @Test fun ship() = playing(game("shooter"), true) { w, h -> repeat(6) { finger(300, w * .5f to h * .55f, w * .2f to h * .5f, w * .8f to h * .5f, w * .5f to h * .55f); shot("shooter_2_ola$it") }; press("Bomba"); press("Fuego", 700) }
    @Test fun race() = playing(game("race"), true) { w, h ->
        SystemClock.sleep(6000); shot("race_2_recta")
        for (i in 1..3) { finger(1500, w * .925f to h * .8f); finger(250, w * .245f to h * .855f); SystemClock.sleep(1500); shot("race_2_tramo$i") }
        frames("race")
    }
    @Test fun llama() = playing(game("llama"), true) { w, h ->
        repeat(4) { finger(180, w * .916f to h * .78f); shot("llama_2_paso$it"); SystemClock.sleep(350) }
        finger(300, w * .136f to h * .795f); frames("llama")
    }
    @Test fun hockey() = playing(game("hockey")) { w, h -> repeat(5) { finger(80, w * .5f to h * .8f, w * .35f to h * .58f, w * .6f to h * .62f, w * .5f to h * .8f) } }
    @Test fun tiles() = playing(game("2048")) { w, h -> repeat(6) { press("Izquierda"); press("Abajo"); finger(40, w * .3f to h * .4f, w * .7f to h * .4f); press("Arriba") }; SystemClock.sleep(400) }
    @Test fun fit() = playing(game("blocks")) { w, h ->
        for ((slot, x, y) in listOf(Triple(.18f, .25f, .6f), Triple(.5f, .7f, .5f), Triple(.82f, .4f, .45f))) finger(80, w * slot to h * .85f, w * x to h * y)
        SystemClock.sleep(400)
    }
    @Test fun mines() = playing(game("mines")) { w, h -> finger(40, w * .5f to h * .45f); press("Bandera"); finger(40, w * .08f to h * .12f); press("Cavar"); finger(800, w * .92f to h * .12f); SystemClock.sleep(300) }
    @Test fun sudoku() = playing(game("sudoku")) { w, h -> press("Pista (3)"); SystemClock.sleep(300); press("Notas"); finger(40, w * .5f to h * .3f); press("Pista (2)"); SystemClock.sleep(400) }
    @Test fun solitaire() = playing(game("solitaire")) { w, h -> repeat(3) { finger(40, w * .08f to h * .12f); SystemClock.sleep(250) }; for (i in 0..6) { finger(40, w * (.09f + i * .137f) to h * (.255f + i * .0145f)); SystemClock.sleep(350) }; press("Pista"); SystemClock.sleep(200) }
    @Test fun four() = playing(game("four")) { w, h -> repeat(4) { i -> finger(60, w * (.5f - i * .12f) to h * .5f); SystemClock.sleep(2300) } }

    /** Las partidas de mesa se retoman aunque se cierre la app. */
    @Test fun puzzlesResume() {
        open(game("sudoku")).use { press("Jugar"); need("Pausa"); press("Pista (3)"); SystemClock.sleep(400) }
        open(game("sudoku")).use { press("Continuar partida"); need("Pausa") }
    }

    @Test fun hubListsEveryGameAndOpensOne() {
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use {
            press("Juegos"); need("Acción"); SystemClock.sleep(600)
            shot("00_seccion")
            finger(0, 500f to 1400f, 500f to 300f); SystemClock.sleep(900)
            shot("00_seccion2")
            val name = Games.find("four")!!.let { "${it.title}: ${it.goal}" }
            var swipes = 0
            while (find(name, 400) == null && swipes++ < 6) finger(0, 500f to 1400f, 500f to 500f)
            SystemClock.sleep(900)
            press(name)
            need("Jugar")
        }
    }
}
