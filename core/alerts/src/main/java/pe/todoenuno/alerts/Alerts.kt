package pe.todoenuno.alerts

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.AtomicFile
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * Avisos a hora exacta con AlarmManager. Sobreviven a cerrar la app, a reiniciar el teléfono
 * y a los cambios de zona horaria.
 */
object Alerts {
    const val FILE = "alerts.json"
    const val TIMER_ID = 1
    const val POMODORO_ID = 2
    private const val FIRST_REMINDER_ID = 100
    private const val EXTRA_ID = "id"
    private const val TIMER_CHANNEL = "temporizador_v1"
    private const val REMINDER_CHANNEL = "recordatorios_v1"
    private val lock = Any()

    // ---- Almacén -------------------------------------------------------------------------

    fun all(context: Context): List<Alert> = synchronized(lock) {
        val file = File(context.filesDir, FILE)
        if (!file.exists() && !File(file.path + ".bak").exists()) return@synchronized emptyList()
        runCatching {
            val array = JSONArray(AtomicFile(file).openRead().bufferedReader().use { it.readText() })
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                Alert(
                    item.getInt("id"), item.optString("title"), item.optString("text"),
                    item.getLong("first"), item.getLong("at"),
                    Repeat.entries.firstOrNull { it.name == item.optString("repeat") } ?: Repeat.NONE,
                    item.optString("tool", "reminders"), item.optBoolean("enabled", true),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun reminders(context: Context): List<Alert> = all(context).filter { it.id >= FIRST_REMINDER_ID }

    private fun write(context: Context, alerts: List<Alert>) {
        val array = JSONArray()
        alerts.forEach {
            array.put(JSONObject().put("id", it.id).put("title", it.title).put("text", it.text)
                .put("first", it.first).put("at", it.at).put("repeat", it.repeat.name)
                .put("tool", it.tool).put("enabled", it.enabled))
        }
        val atomic = AtomicFile(File(context.filesDir, FILE))
        val stream = atomic.startWrite()
        try {
            stream.write(array.toString().toByteArray())
            atomic.finishWrite(stream)
        } catch (error: Throwable) {
            atomic.failWrite(stream)
            throw error
        }
    }

    fun newId(context: Context): Int =
        (all(context).maxOfOrNull { it.id } ?: 0).coerceAtLeast(FIRST_REMINDER_ID - 1) + 1

    /** Guarda (o reemplaza) el aviso y lo programa. */
    fun save(context: Context, alert: Alert) {
        val at = alert.repeat.next(alert.first, System.currentTimeMillis()) ?: alert.first
        val ready = alert.copy(at = at)
        synchronized(lock) { write(context, all(context).filterNot { it.id == alert.id } + ready) }
        unschedule(context, alert.id)
        if (ready.enabled && at > System.currentTimeMillis()) schedule(context, ready)
    }

    fun remove(context: Context, id: Int) {
        synchronized(lock) { write(context, all(context).filterNot { it.id == id }) }
        unschedule(context, id)
        silence(context, id)
    }

    fun silence(context: Context, id: Int) = manager(context).cancel(id)

    /** Vuelve a programar todo: tras reiniciar, cambiar la hora o restaurar una copia. */
    fun restore(context: Context) {
        val now = System.currentTimeMillis()
        val pending = mutableListOf<Alert>()
        synchronized(lock) {
            write(context, all(context).map { old ->
                if (!old.enabled) return@map old
                val missed = old.at <= now
                if (missed) pending += old
                val next = old.repeat.next(old.first, now)
                if (next == null) old.copy(enabled = false) else old.copy(at = next)
            })
        }
        all(context).filter { it.enabled }.forEach { schedule(context, it) }
        pending.forEach { show(context, it, late = true) }
    }

    /** Permite solicitar el acceso especial y volver a programar los avisos pendientes. */
    fun canScheduleExactly(context: Context): Boolean = Build.VERSION.SDK_INT < 31 ||
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    fun exactAlarmSettings(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))

    fun reschedulePending(context: Context) {
        val now = System.currentTimeMillis()
        all(context).filter { it.enabled && it.at > now }.forEach { schedule(context, it) }
    }

    // ---- Alarmas -------------------------------------------------------------------------

    private fun intent(context: Context, id: Int): PendingIntent = PendingIntent.getBroadcast(
        context, id, Intent(context, AlertReceiver::class.java).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun schedule(context: Context, alert: Alert) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val operation = intent(context, alert.id)
        val exact = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        try {
            when {
                !exact -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alert.at, operation)
                alert.id < FIRST_REMINDER_ID ->
                    alarms.setAlarmClock(AlarmManager.AlarmClockInfo(alert.at, open(context, alert)), operation)
                else -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alert.at, operation)
            }
        } catch (_: SecurityException) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alert.at, operation)
        }
    }

    private fun unschedule(context: Context, id: Int) =
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(intent(context, id))

    internal fun fire(context: Context, id: Int) {
        val alert = all(context).firstOrNull { it.id == id && it.enabled } ?: return
        val next = alert.repeat.next(alert.first, System.currentTimeMillis())
        val updated = if (next == null) alert.copy(enabled = false) else alert.copy(at = next)
        synchronized(lock) { write(context, all(context).map { if (it.id == id) updated else it }) }
        if (next != null) schedule(context, updated)
        show(context, alert)
    }

    internal fun idOf(intent: Intent): Int = intent.getIntExtra(EXTRA_ID, 0)

    // ---- Notificaciones ------------------------------------------------------------------

    fun canNotify(context: Context): Boolean = (Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED) && manager(context).areNotificationsEnabled()

    private fun manager(context: Context) =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun open(context: Context, alert: Alert): PendingIntent = PendingIntent.getActivity(
        context, alert.id,
        Intent(Intent.ACTION_VIEW, Uri.parse("todoenuno://tool/${alert.tool}")).setPackage(context.packageName),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun channels(context: Context) {
        val timer = NotificationChannel(TIMER_CHANNEL, "Temporizador y Pomodoro", NotificationManager.IMPORTANCE_HIGH)
        timer.setSound(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        timer.enableVibration(true)
        timer.vibrationPattern = longArrayOf(0, 500, 300, 500, 300, 500)
        val reminder = NotificationChannel(REMINDER_CHANNEL, "Recordatorios", NotificationManager.IMPORTANCE_HIGH)
        reminder.enableVibration(true)
        manager(context).createNotificationChannels(listOf(timer, reminder))
    }

    private fun show(context: Context, alert: Alert, late: Boolean = false) {
        if (!canNotify(context)) return
        channels(context)
        val timer = alert.id < FIRST_REMINDER_ID
        val notification = NotificationCompat.Builder(context, if (timer) TIMER_CHANNEL else REMINDER_CHANNEL)
            .setSmallIcon(R.drawable.ic_aviso)
            .setContentTitle(alert.title)
            .setContentText(if (late) "Pendiente: ${alert.text}".trim().removeSuffix(":") else alert.text)
            .setCategory(if (timer) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open(context, alert))
            .setAutoCancel(true)
            // Nadie quiere una alarma infinita si dejó el teléfono en casa.
            .setTimeoutAfter(if (timer) 60_000L else 0L)
            .build()
        if (timer && !late) notification.flags = notification.flags or Notification.FLAG_INSISTENT
        manager(context).notify(alert.id, notification)
    }
}

class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Alerts.fire(context, Alerts.idOf(intent))
}

class RestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> if (Alerts.canScheduleExactly(context)) Alerts.reschedulePending(context)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED -> Alerts.restore(context)
        }
    }
}
