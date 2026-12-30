package pe.todoenuno.peru

import android.annotation.SuppressLint
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

internal object QuakeAlerts {
    const val PREFS = "quake_alert_state"
    private const val CHANNEL = "quake_alerts"
    private const val WORK = "todo-en-uno-quake-alerts"
    private const val FEED = "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/all_hour.geojson"

    fun enable(context: Context) {
        ensureChannel(context)
        val request = PeriodicWorkRequestBuilder<QuakeAlertWorker>(15, TimeUnit.MINUTES)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun disable(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(WORK)

    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "Avisos sísmicos", NotificationManager.IMPORTANCE_HIGH)
            channel.description = "Nuevos sismos reportados por fuentes públicas"
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    // allowed() checks both POST_NOTIFICATIONS and the app-level notification toggle.
    @SuppressLint("MissingPermission")
    fun notify(context: Context, report: QuakeReport) {
        if (!allowed(context)) return
        ensureChannel(context)
        val id = 7401 + (report.eventId.hashCode() and 0x7fffffff) % 100000
        val open = PendingIntent.getActivity(context, id,
            Intent(Intent.ACTION_VIEW, Uri.parse("todoenuno://tool/earthquakes")),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val text = "M ${report.magnitude ?: "N/D"} · ${report.reference}"
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(pe.todoenuno.peru.R.drawable.ic_stat_quake)
            .setContentTitle("Sismo reportado · ${report.source}")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$text\n${report.date} ${report.time}. Reporte sísmico; no es alerta temprana."))
            .setCategory(NotificationCompat.CATEGORY_EVENT).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open).setAutoCancel(true).build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    suspend fun fetchUsgs(): List<QuakeReport> = withContext(Dispatchers.IO) {
        val connection = (URL(FEED).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000; readTimeout = 8000; requestMethod = "GET"
        }
        try {
            require(connection.responseCode == 200) { "USGS no disponible" }
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val out=StringBuilder();val buffer=CharArray(4096)
                while(true) { val n=reader.read(buffer);if(n<0)break
                    require(out.length+n<=1_000_000) { "Respuesta USGS demasiado grande" };out.append(buffer,0,n) }
                out.toString()
            }
            decodeUsgs(text)
        } finally { connection.disconnect() }
    }

    /** Los identificadores nuevos van primero: si se cortaran, el mismo sismo avisaría una y otra vez. */
    fun remember(seen: Set<String>, events: List<QuakeReport>): Set<String> =
        HashSet((events.map { it.eventId } + seen).distinct().take(500))

    fun decodeUsgs(text: String): List<QuakeReport> {
        val features = JSONObject(text).optJSONArray("features") ?: return emptyList()
        return (0 until features.length()).mapNotNull { index ->
            val feature = features.optJSONObject(index) ?: return@mapNotNull null
            val props = feature.optJSONObject("properties") ?: return@mapNotNull null
            val coords = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@mapNotNull null
            val lon = coords.optDouble(0); val lat = coords.optDouble(1); val timestamp = props.optLong("time")
            val mag = props.optDouble("mag").takeIf { it.isFinite() }
            if (!lat.isFinite() || !lon.isFinite() || lat !in -21.0..1.0 || lon !in -83.0..-67.0 || timestamp <= 0 || mag == null) return@mapNotNull null
            fun date(pattern: String) = SimpleDateFormat(pattern, Locale("es", "PE")).apply { timeZone = TimeZone.getTimeZone("America/Lima") }.format(Date(timestamp))
            QuakeReport(mag, coords.optDouble(2).takeIf { it.isFinite() }, date("dd/MM/yyyy"), date("HH:mm:ss"),
                props.optString("place", "Ubicación no informada"), lat, lon, "USGS", feature.optString("id", "usgs-$timestamp"), timestamp)
        }
    }

    fun deduplicate(events: List<QuakeReport>): List<QuakeReport> {
        val ordered = events.sortedBy { if (it.source.startsWith("IGP")) 0 else 1 }
        val kept = mutableListOf<QuakeReport>()
        ordered.forEach { event ->
            val duplicate = kept.any { old ->
                val samePlace = event.latitude != null && event.longitude != null && old.latitude != null && old.longitude != null &&
                    kotlin.math.abs(event.latitude - old.latitude) <= .5 && kotlin.math.abs(event.longitude - old.longitude) <= .5
                samePlace && event.eventTimeMillis != null && old.eventTimeMillis != null &&
                    kotlin.math.abs(event.eventTimeMillis - old.eventTimeMillis) <= 300_000 &&
                    event.magnitude != null && old.magnitude != null && kotlin.math.abs(event.magnitude - old.magnitude) <= .5
            }
            if (!duplicate && kept.none { it.eventId == event.eventId }) kept += event
        }
        return kept
    }
}

class QuakeAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!QuakeAlerts.allowed(applicationContext)) return Result.success()
        val prefs = applicationContext.getSharedPreferences(QuakeAlerts.PREFS, Context.MODE_PRIVATE)
        return try {
            val igp = runCatching { withContext(Dispatchers.IO) { IgpService.fetch() } }
            val usgs = runCatching { QuakeAlerts.fetchUsgs() }
            if (igp.isFailure && usgs.isFailure) return Result.retry()
            val events = QuakeAlerts.deduplicate(igp.getOrNull().orEmpty() + usgs.getOrNull().orEmpty())
            val seen = prefs.getStringSet("seen", emptySet()).orEmpty()
            if (!prefs.getBoolean("initialized", false)) {
                prefs.edit().putBoolean("initialized", true).putStringSet("seen", HashSet(events.map { it.eventId })).apply()
                return Result.success()
            }
            val min = prefs.getFloat("minimum_magnitude", 4.5f).toDouble()
            val now = System.currentTimeMillis()
            events.filter { it.eventId !in seen && (it.magnitude ?: 0.0) >= min && (it.eventTimeMillis ?: 0L) >= now - 3_600_000L }
                .forEach { QuakeAlerts.notify(applicationContext, it) }
            prefs.edit().putStringSet("seen", QuakeAlerts.remember(seen, events)).apply()
            Result.success()
        } catch (_: Exception) { Result.retry() }
    }
}
