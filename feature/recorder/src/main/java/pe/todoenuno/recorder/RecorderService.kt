package pe.todoenuno.recorder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Estado de la grabación, compartido entre el servicio y la pantalla. */
object Recording {
    var active by mutableStateOf(false)
        internal set
    var paused by mutableStateOf(false)
        internal set
    var message by mutableStateOf<String?>(null)
    /** Cambia cada vez que se guarda un archivo, para refrescar la lista. */
    var saved by mutableLongStateOf(0L)
        internal set
    private var before = 0L
    private var since = 0L
    private var recorder: MediaRecorder? = null
    private var output: File? = null

    fun folder(context: Context): File = File(context.filesDir, "recordings").apply { mkdirs() }
    fun elapsed(): Long = before + if (active && !paused) SystemClock.elapsedRealtime() - since else 0L
    /** Nivel entre 0 y 1 desde la última consulta. */
    fun level(): Float = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0) / 32767f

    internal fun begin(context: Context) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
        val file = File(folder(context), "Grabacion_$stamp.m4a")
        @Suppress("DEPRECATION")
        val created = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        try {
            created.setAudioSource(MediaRecorder.AudioSource.MIC)
            created.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            created.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            created.setAudioEncodingBitRate(128000)
            created.setAudioSamplingRate(44100)
            created.setOutputFile(file.absolutePath)
            created.prepare()
            created.start()
        } catch (error: Exception) {
            created.release(); file.delete()
            throw error
        }
        recorder = created; output = file
        before = 0L; since = SystemClock.elapsedRealtime()
        paused = false; active = true; message = null
    }

    fun togglePause() {
        val current = recorder ?: return
        runCatching {
            if (paused) { current.resume(); since = SystemClock.elapsedRealtime(); paused = false }
            else { current.pause(); before += SystemClock.elapsedRealtime() - since; paused = true }
        }
    }

    internal fun finish() {
        val current = recorder ?: return
        val file = output
        recorder = null; output = null; active = false; paused = false; before = 0L
        val ok = runCatching { current.stop() }.isSuccess
        current.release()
        if (ok && file != null && file.length() > 1024L) saved++
        else { file?.delete(); message = "La grabación fue demasiado breve." }
    }
}

/** Mantiene la grabación con la pantalla apagada o usando otra aplicación. */
class RecorderService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { stopSelf(); return START_NOT_STICKY }
        try {
            ServiceCompat.startForeground(this, NOTICE, notification(),
                if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
            if (!Recording.active) Recording.begin(this)
        } catch (_: Exception) {
            Recording.message = "No se pudo usar el micrófono. Cierra otras apps que lo estén usando."
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        Recording.finish()
        super.onDestroy()
    }

    private fun notification() = run {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Grabadora", NotificationManager.IMPORTANCE_LOW))
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_grabando)
            .setContentTitle("Grabando").setContentText("Toca para volver a la grabadora")
            .setUsesChronometer(true).setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, NOTICE,
                Intent(Intent.ACTION_VIEW, Uri.parse("todoenuno://tool/recorder")).setPackage(packageName), flags))
            .addAction(0, "Detener y guardar", PendingIntent.getService(this, NOTICE,
                Intent(this, RecorderService::class.java).setAction(STOP), flags))
            .build()
    }

    companion object {
        private const val NOTICE = 9500
        private const val CHANNEL = "grabadora"
        private const val STOP = "pe.todoenuno.recorder.STOP"
        fun start(context: Context) = ContextCompat.startForegroundService(context, Intent(context, RecorderService::class.java))
        fun stop(context: Context) { context.stopService(Intent(context, RecorderService::class.java)) }
    }
}
