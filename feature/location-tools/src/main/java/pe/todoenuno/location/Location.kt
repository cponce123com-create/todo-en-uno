package pe.todoenuno.location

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
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal fun coordinate(value: Double): String = String.format(Locale.ROOT, "%.6f", value)
fun mapsLink(location: Location) =
    "https://maps.google.com/?q=${coordinate(location.latitude)},${coordinate(location.longitude)}"

class Fix(val location: Location?, val granted: Boolean, val enabled: Boolean, val ask: () -> Unit)

/** Ubicación en vivo mientras la pantalla está abierta. GPS si hay permiso preciso; si no, la red. */
@SuppressLint("MissingPermission")
@Composable
fun rememberFix(): Fix {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(Context.LOCATION_SERVICE) as LocationManager }
    fun has(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    fun any() = has(Manifest.permission.ACCESS_FINE_LOCATION) || has(Manifest.permission.ACCESS_COARSE_LOCATION)
    var granted by remember { mutableStateOf(any()) }
    var location by remember { mutableStateOf<Location?>(null) }
    var enabled by remember { mutableStateOf(true) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = any() }
    DisposableEffect(granted) {
        val listener = object : LocationListener {
            override fun onLocationChanged(updated: Location) {
                val old = location
                // Una lectura de red no debe pisar una de GPS reciente y más precisa.
                if (old == null || updated.accuracy <= old.accuracy * 2 || updated.time - old.time > 15_000) location = updated
            }
            override fun onProviderEnabled(provider: String) { enabled = true }
            override fun onProviderDisabled(provider: String) { enabled = manager.getProviders(true).any { it != "passive" } }
            @Deprecated("Requerido por versiones antiguas de Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        if (granted) {
            val providers = manager.allProviders.filter { it == "network" || it == "gps" && has(Manifest.permission.ACCESS_FINE_LOCATION) }
            enabled = providers.any { manager.isProviderEnabled(it) }
            providers.forEach { provider -> runCatching { manager.requestLocationUpdates(provider, 1000L, 0f, listener) } }
        }
        onDispose { manager.removeUpdates(listener) }
    }
    return Fix(location, granted, enabled) {
        launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
}

/** Muestra permiso, ubicación apagada o espera; y [content] cuando ya hay lectura. */
@Composable
internal fun ColumnScope.WithFix(fix: Fix, why: String, content: @Composable ColumnScope.(Location) -> Unit) {
    val context = LocalContext.current
    val location = fix.location
    when {
        !fix.granted -> PermissionCard(Ph.mapPin, why, "Permitir ubicación", onClick = fix.ask)
        !fix.enabled && location == null -> PermissionCard(Ph.mapPin, "La ubicación del teléfono está apagada.", "Abrir ajustes") {
            context.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }
        location == null -> Column(Modifier.fillMaxWidth().padding(40.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Text("Buscando señal…", style = MaterialTheme.typography.titleMedium)
            Text("Al aire libre es más rápido", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        else -> content(location)
    }
}

@Composable
fun GpsToolScreen() {
    val context = LocalContext.current
    val fix = rememberFix()
    ToolColumn {
        WithFix(fix, "Se usa solo con esta pantalla abierta para mostrar tus coordenadas. No se guarda ni se envía.") { here ->
            Panel(onClick = { context.copyText("Coordenadas", "${coordinate(here.latitude)}, ${coordinate(here.longitude)}") },
                color = MaterialTheme.colorScheme.primaryContainer) {
                val ink = MaterialTheme.colorScheme.onPrimaryContainer
                Readout(coordinate(here.latitude), size = 34.sp, color = ink)
                Readout(coordinate(here.longitude), size = 34.sp, color = ink)
                Text("Toca para copiar", color = ink, style = MaterialTheme.typography.bodySmall)
            }
            StatGrid(listOf(
                Triple(Ph.target, "Precisión", "± ${here.accuracy.roundToInt()} m"),
                Triple(Ph.arrowUp, "Altitud", if (here.hasAltitude()) "${here.altitude.roundToInt()} m" else "Sin dato"),
                Triple(Ph.gauge, "Velocidad", if (here.hasSpeed()) "%.1f km/h".format(Locale.ROOT, here.speed * 3.6) else "Sin dato"),
                Triple(Ph.clock, "Actualizado", DateTimeFormatter.ofPattern("HH:mm:ss")
                    .format(Instant.ofEpochMilli(here.time).atZone(ZoneId.systemDefault())))))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MainButton("Compartir", Modifier.weight(1f), Ph.shareNetwork) { context.shareText("Estoy aquí: ${mapsLink(here)}") }
                SoftButton("Ver en mapa", Modifier.weight(1f).height(54.dp), Ph.globeHemisphereWest) {
                    val at = "${coordinate(here.latitude)},${coordinate(here.longitude)}"
                    context.launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$at?q=$at")), "No hay una aplicación de mapas")
                }
            }
        }
    }
}

@Composable
fun SpeedometerScreen() {
    val fix = rememberFix()
    var max by rememberSaveable { mutableFloatStateOf(0f) }
    var meters by rememberSaveable { mutableDoubleStateOf(0.0) }
    var seconds by rememberSaveable { mutableLongStateOf(0L) }
    var last by remember { mutableStateOf<Location?>(null) }
    var speed by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(fix.location) {
        val here = fix.location ?: return@LaunchedEffect
        // Quieto, el GPS «camina» solo: se descartan lecturas imprecisas y saltos dentro del error.
        speed = if (here.hasSpeed() && here.speed > .7f) here.speed * 3.6f else 0f
        if (here.accuracy <= 25f) {
            max = maxOf(max, speed)
            last?.let { from ->
                val gap = (here.time - from.time) / 1000
                if (speed > 0 && gap in 1..15) { meters += from.distanceTo(here); seconds += gap }
            }
            last = here
        }
    }
    KeepScreenOn()
    ToolColumn(centered = true) {
        WithFix(fix, "El velocímetro calcula tu velocidad con el GPS, solo mientras esta pantalla está abierta.") { here ->
            Gauge(speed / 160f, Modifier.fillMaxWidth().height(310.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Readout("${speed.roundToInt()}", size = 92.sp)
                    Text("km/h", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            StatGrid(listOf(
                Triple(Ph.arrowUp, "Máxima", "${max.roundToInt()} km/h"),
                Triple(Ph.gauge, "Promedio", if (seconds > 0) "${(meters / seconds * 3.6).roundToInt()} km/h" else "–"),
                Triple(Ph.path, "Recorrido", "%.2f km".format(Locale.ROOT, meters / 1000)),
                Triple(Ph.clock, "En movimiento", "${seconds / 60} min ${seconds % 60} s")))
            SoftButton("Empezar de cero", Modifier.fillMaxWidth(), Ph.arrowCounterClockwise) {
                max = 0f; meters = 0.0; seconds = 0L; last = null
            }
            if (here.accuracy > 25f) Note("Señal débil (± ${here.accuracy.roundToInt()} m). Espera unos segundos al aire libre.", warning = true)
            Note("Si manejas, que lo mire tu acompañante.")
        }
    }
}

/** Botón que rellena un campo con la ubicación actual, pidiendo permiso si hace falta. */
@Composable
private fun UseMyLocation(fix: Fix, onPoint: (String) -> Unit) {
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(waiting, fix.location) {
        val here = fix.location
        if (waiting && here != null) { onPoint("${coordinate(here.latitude)}, ${coordinate(here.longitude)}"); waiting = false }
    }
    SoftButton(if (waiting && fix.granted) "Buscando señal…" else "Usar mi ubicación", Modifier.fillMaxWidth(), Ph.target) {
        waiting = true
        if (!fix.granted) fix.ask()
    }
}

/** Lugar editable con acceso a la ubicación actual. */
@Composable
internal fun PlaceField(value: String, label: String, onChange: (String) -> Unit) {
    val fix = rememberFix()
    Field(value, { onChange(it.take(50)) }, label, leading = Ph.mapPin, error = parsePoint(value) == null)
    UseMyLocation(fix, onChange)
}

@Composable
fun DistanceCalculatorScreen() {
    var a by rememberSaveable { mutableStateOf("-12.0464, -77.0428") }
    var b by rememberSaveable { mutableStateOf("-11.1213, -75.3537") }
    val from = parsePoint(a); val to = parsePoint(b)
    val km = if (from != null && to != null) GeoDistance.km(from.first, from.second, to.first, to.second) else null
    ToolColumn {
        PlaceField(a, "Origen (latitud, longitud)") { a = it }
        Field(b, { b = it.take(50) }, "Destino (latitud, longitud)", leading = Ph.path, error = to == null)
        Panel(color = MaterialTheme.colorScheme.primaryContainer) {
            val ink = MaterialTheme.colorScheme.onPrimaryContainer
            Text("En línea recta", color = ink)
            Readout(km?.let { if (it < 1) "${(it * 1000).roundToInt()} m" else "%.2f km".format(Locale.US, it) } ?: "–", size = 42.sp, color = ink)
        }
        Note("En Google Maps, mantén presionado un punto y copia sus coordenadas. La ruta por carretera es más larga.")
    }
}

/** Acepta «-12.04, -77.04» tal como lo copia Google Maps. */
internal fun parsePoint(text: String): Pair<Double, Double>? {
    val parts = text.trim().removeSurrounding("(", ")").split(Regex("\\s*[,;]\\s*|\\s+")).mapNotNull { it.toDoubleOrNull() }
    return if (parts.size == 2 && parts[0] in -90.0..90.0 && parts[1] in -180.0..180.0) parts[0] to parts[1] else null
}
