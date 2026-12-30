package pe.todoenuno.peru

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import pe.todoenuno.design.*
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Color por magnitud: mismo criterio en la lista y en el inicio. */
fun quakeTone(magnitude: Double?): Tone = when {
    magnitude == null -> Tone.SLATE
    magnitude < 4.0 -> Tone.GREEN
    magnitude < 5.0 -> Tone.AMBER
    magnitude < 6.0 -> Tone.ORANGE
    else -> Tone.RED
}

fun agoText(time: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = (now - time).coerceAtLeast(0L) / 60_000
    return when {
        minutes < 1 -> "hace un momento"
        minutes < 60 -> "hace $minutes min"
        minutes < 1440 -> "hace ${minutes / 60} h"
        minutes < 2880 -> "ayer"
        else -> "hace ${minutes / 1440} días"
    }
}

/** Placa con la magnitud. */
@Composable
fun MagnitudeBadge(magnitude: Double?, modifier: Modifier = Modifier) {
    val tone = quakeTone(magnitude)
    Box(modifier.size(56.dp).clip(RoundedCornerShape(17.dp)).background(Brush.linearGradient(listOf(tone.from, tone.to))),
        contentAlignment = Alignment.Center) {
        Text(magnitude?.let { "%.1f".format(Locale.ROOT, it) } ?: "–", color = tone.ink, fontFamily = Digits, fontSize = 21.sp)
    }
}

@Composable
fun EarthquakesPeruScreen() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences("igp_last_query", Context.MODE_PRIVATE) }
    val alertPrefs = remember(context) { context.getSharedPreferences(QuakeAlerts.PREFS, Context.MODE_PRIVATE) }
    var reports by remember { mutableStateOf(QuakeCache.load(context)) }
    var updated by remember { mutableLongStateOf(QuakeCache.updated(context)) }
    var failed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var alert by remember { mutableStateOf<QuakeReport?>(null) }
    var loadedOnce by remember { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var threshold by remember { mutableFloatStateOf(alertPrefs.getFloat("minimum_magnitude", 4.5f)) }
    var monitor by remember { mutableStateOf(prefs.getBoolean("monitor_enabled", false) && QuakeAlerts.allowed(context)) }
    fun setMonitor(on: Boolean) {
        if (on) QuakeAlerts.enable(context) else QuakeAlerts.disable(context)
        monitor = on
        prefs.edit().putBoolean("monitor_enabled", on).apply()
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) setMonitor(true) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumed = true
            if (event == Lifecycle.Event.ON_PAUSE) resumed = false
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    fun refresh() {
        if (loading) return
        loading = true
        scope.launch {
            val (igp, usgs) = coroutineScope {
                val first = async(Dispatchers.IO) { runCatching { IgpService.fetch() } }
                val second = async { runCatching { QuakeAlerts.fetchUsgs() } }
                first.await() to second.await()
            }
            failed = igp.isFailure && usgs.isFailure
            if (!failed) {
                val fresh = QuakeAlerts.deduplicate(igp.getOrNull().orEmpty() + usgs.getOrNull().orEmpty())
                val known = reports.mapTo(mutableSetOf()) { it.eventId }
                reports = IgpService.newestFirst(QuakeAlerts.deduplicate(fresh + reports)).take(100)
                alert = fresh.firstOrNull {
                    loadedOnce && it.eventId !in known && (it.magnitude ?: 0.0) >= threshold &&
                        (it.eventTimeMillis ?: 0L) >= System.currentTimeMillis() - 1_800_000L
                } ?: alert
                loadedOnce = true
                updated = System.currentTimeMillis()
                QuakeCache.save(context, reports, updated)
                alertPrefs.edit().putBoolean("initialized", true)
                    .putStringSet("seen", QuakeAlerts.remember(alertPrefs.getStringSet("seen", emptySet()).orEmpty(), fresh)).apply()
            }
            loading = false
        }
    }
    LaunchedEffect(resumed) { while (resumed) { refresh(); delay(60_000L) } }
    ToolColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Sismos registrados en Perú", style = MaterialTheme.typography.titleLarge)
                Text(when {
                    loading && reports.isEmpty() -> "Consultando al IGP…"
                    updated > 0L -> "IGP y USGS · actualizado ${agoText(updated)}"
                    else -> "Fuentes: IGP y USGS"
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (loading) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 3.dp)
            else IconAction(Ph.arrowsClockwise, "Actualizar", filled = true) { refresh() }
        }
        if (failed) Note("Sin conexión con las fuentes. Se muestra lo último guardado.", warning = true)
        if (reports.isEmpty() && !loading) EmptyState(Ph.pulse, "Aún no hay reportes", "Conéctate a Internet y actualiza.")
        reports.take(if (showAll) 100 else 6).forEachIndexed { index, event -> QuakeCard(event, big = index == 0) }
        if (reports.size > 6) SoftButton(if (showAll) "Ver menos" else "Ver los ${reports.size} guardados", Modifier.fillMaxWidth()) { showAll = !showAll }
        SectionTitle("Avisos")
        Panel(spacing = 14.dp) {
            SwitchRow("Avisarme de nuevos sismos", monitor, detail = "Revisa cada 15 minutos o más, según Android", icon = Ph.bellRinging) { on ->
                when {
                    !on -> setMonitor(false)
                    Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED -> request.launch(Manifest.permission.POST_NOTIFICATIONS)
                    QuakeAlerts.allowed(context) -> setMonitor(true)
                    else -> context.launch(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
            }
            Text("Desde magnitud ${"%.1f".format(Locale.US, threshold)}", style = MaterialTheme.typography.titleMedium)
            Slider(threshold, { threshold = it }, valueRange = 3f..7f, steps = 7, onValueChangeFinished = {
                alertPrefs.edit().putFloat("minimum_magnitude", threshold).apply()
            })
        }
        Note("Son reportes de sismos que ya ocurrieron. No es una alerta temprana: sigue las indicaciones de INDECI y deja activadas las alertas de terremoto de Android.", warning = true)
        SoftButton("Ver reportes oficiales del IGP", Modifier.fillMaxWidth(), Ph.globeHemisphereWest) { context.openUrl(IgpService.PAGE) }
    }
    alert?.let { event ->
        AlertDialog({ alert = null }, { TextButton({ alert = null }) { Text("Entendido") } },
            icon = { Ico(Ph.pulse, size = 32.dp, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Nuevo sismo reportado: ${event.magnitude ?: "N/D"}") },
            text = { Text("${event.reference}\n${event.date} ${event.time}\nFuente: ${event.source}") })
    }
}

@Composable
private fun QuakeCard(event: QuakeReport, big: Boolean) {
    val context = LocalContext.current
    val lat = event.latitude; val lon = event.longitude
    Panel(onClick = {
        if (lat != null && lon != null) context.launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon(Sismo)&z=8")), "No hay una aplicación de mapas")
    }, padding = if (big) 18.dp else 13.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            MagnitudeBadge(event.magnitude)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(event.reference, style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(event.eventTimeMillis?.let(::agoText), "${event.date} ${event.time.take(5)}",
                    event.depthKm?.let { "${it.toInt()} km de profundidad" }, event.source.takeIf { it == "USGS" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
