package pe.todoenuno.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pe.todoenuno.alerts.Alert
import pe.todoenuno.alerts.Alerts
import pe.todoenuno.alerts.Repeat
import pe.todoenuno.documents.DocumentScan
import pe.todoenuno.documents.Photos
import pe.todoenuno.documents.Quad
import pe.todoenuno.documents.ScanLook
import pe.todoenuno.recorder.RecorderService
import pe.todoenuno.recorder.Recording

/** Comportamientos que dependen de Android de verdad: alarmas, grabación y fotos. */
@RunWith(AndroidJUnit4::class)
class RealWorldTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Before fun permissions() {
        listOfNotNull(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 })
            .forEach { instrumentation.uiAutomation.grantRuntimePermission(context.packageName, it) }
    }
    private fun waitFor(seconds: Int, condition: () -> Boolean): Boolean {
        repeat(seconds * 5) { if (condition()) return true; SystemClock.sleep(200) }
        return condition()
    }
    private fun showing(id: Int) = (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).activeNotifications.any { it.id == id }

    @Test fun timerRingsAndCanBeSilenced() {
        Alerts.save(context, Alert(Alerts.TIMER_ID, "¡Tiempo!", "Prueba", System.currentTimeMillis() + 2_000, tool = "countdown"))
        assertTrue("El temporizador no avisó", waitFor(15) { showing(Alerts.TIMER_ID) })
        Alerts.remove(context, Alerts.TIMER_ID)
        assertTrue(waitFor(5) { !showing(Alerts.TIMER_ID) })
    }
    @Test fun cancelledTimerStaysQuiet() {
        Alerts.save(context, Alert(Alerts.POMODORO_ID, "No", "No", System.currentTimeMillis() + 2_000, tool = "pomodoro"))
        Alerts.remove(context, Alerts.POMODORO_ID)
        assertFalse(waitFor(5) { showing(Alerts.POMODORO_ID) })
    }
    @Test fun repeatedReminderSchedulesNextOne() {
        val id = Alerts.newId(context)
        val first = System.currentTimeMillis() + 2_000
        Alerts.save(context, Alert(id, "Diario", "", first, repeat = Repeat.DAILY))
        assertTrue("El recordatorio no avisó", waitFor(20) { showing(id) })
        val next = Alerts.reminders(context).single { it.id == id }
        assertTrue(next.enabled)
        assertEquals(first + 86_400_000L, next.at)
        Alerts.remove(context, id)
    }
    @Test fun recorderSavesAFile() {
        val before = Recording.folder(context).listFiles().orEmpty().size
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use {
            instrumentation.runOnMainSync { RecorderService.start(context) }
            assertTrue("No empezó: ${Recording.message}", waitFor(8) { Recording.active })
            SystemClock.sleep(2500)
            instrumentation.runOnMainSync { RecorderService.stop(context) }
            assertTrue(waitFor(8) { !Recording.active })
        }
        assertEquals("No se guardó: ${Recording.message}", before + 1, Recording.folder(context).listFiles().orEmpty().size)
        Recording.folder(context).listFiles()?.maxByOrNull { it.lastModified() }?.delete()
    }
    @Test fun portraitPhotosAreStraightened() {
        val file = File(context.cacheDir, "vertical.jpg")
        val wide = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE); for (x in 0 until 200) for (y in 0 until 200) setPixel(x, y, Color.RED) }
        file.outputStream().use { wide.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file.path).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "${ExifInterface.ORIENTATION_ROTATE_90}"); saveAttributes() }
        val fixed = Photos.read(context, Uri.fromFile(file), 1000)
        assertEquals(200 to 400, fixed.width to fixed.height)
        assertTrue("Lo que estaba a la izquierda debe quedar arriba", Color.red(fixed.getPixel(100, 60)) > 200)
        assertTrue(Color.blue(fixed.getPixel(100, 340)) > 200)
    }
    @Test fun scannerFlattensAndCleansAShadedSheet() {
        val photo = Bitmap.createBitmap(1000, 1200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(photo)
        canvas.drawColor(Color.rgb(70, 50, 40))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(150f, 0f, 900f, 0f, Color.rgb(235, 230, 220), Color.rgb(140, 135, 130), android.graphics.Shader.TileMode.CLAMP)
        }
        canvas.drawPath(Path().apply { moveTo(200f, 150f); lineTo(820f, 200f); lineTo(900f, 1080f); lineTo(120f, 1020f); close() }, paint)
        canvas.drawRect(460f, 560f, 560f, 620f, Paint().apply { color = Color.rgb(30, 30, 35) })
        val flat = DocumentScan.flatten(photo, Quad(listOf(.2f to .125f, .82f to .1667f, .9f to .9f, .12f to .85f)), ScanLook.DOCUMENT)
        fun light(x: Float, y: Float) = flat.getPixel((flat.width * x).toInt(), (flat.height * y).toInt()).let { (Color.red(it) + Color.green(it) + Color.blue(it)) / 3 }
        for (x in listOf(.08f, .5f, .92f)) for (y in listOf(.08f, .92f)) assertTrue("Papel gris en $x,$y: ${light(x, y)}", light(x, y) > 235)
        assertTrue("La tinta debe seguir oscura", (30..60).any { x -> (30..70).any { y -> light(x / 100f, y / 100f) < 60 } })
    }
}
