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
import android.content.Context
import androidx.compose.ui.graphics.drawscope.Stroke
import java.text.Normalizer
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay

private val spanish = Locale.forLanguageTag("es-PE")

data class City(val name: String, val country: String, val zone: String)

val worldCities = """
    Lima|Perú|America/Lima
    Bogotá|Colombia|America/Bogota
    Quito|Ecuador|America/Guayaquil
    La Paz|Bolivia|America/La_Paz
    Santiago|Chile|America/Santiago
    Buenos Aires|Argentina|America/Argentina/Buenos_Aires
    São Paulo|Brasil|America/Sao_Paulo
    Caracas|Venezuela|America/Caracas
    Montevideo|Uruguay|America/Montevideo
    Asunción|Paraguay|America/Asuncion
    Ciudad de Panamá|Panamá|America/Panama
    San José|Costa Rica|America/Costa_Rica
    Ciudad de México|México|America/Mexico_City
    La Habana|Cuba|America/Havana
    Santo Domingo|Rep. Dominicana|America/Santo_Domingo
    Nueva York|EE. UU.|America/New_York
    Miami|EE. UU.|America/New_York
    Chicago|EE. UU.|America/Chicago
    Houston|EE. UU.|America/Chicago
    Denver|EE. UU.|America/Denver
    Los Ángeles|EE. UU.|America/Los_Angeles
    Toronto|Canadá|America/Toronto
    Madrid|España|Europe/Madrid
    Barcelona|España|Europe/Madrid
    Lisboa|Portugal|Europe/Lisbon
    Londres|Reino Unido|Europe/London
    París|Francia|Europe/Paris
    Roma|Italia|Europe/Rome
    Milán|Italia|Europe/Rome
    Berlín|Alemania|Europe/Berlin
    Zúrich|Suiza|Europe/Zurich
    Atenas|Grecia|Europe/Athens
    Moscú|Rusia|Europe/Moscow
    Estambul|Turquía|Europe/Istanbul
    El Cairo|Egipto|Africa/Cairo
    Johannesburgo|Sudáfrica|Africa/Johannesburg
    Dubái|Emiratos Árabes|Asia/Dubai
    Nueva Delhi|India|Asia/Kolkata
    Bangkok|Tailandia|Asia/Bangkok
    Pekín|China|Asia/Shanghai
    Hong Kong|China|Asia/Hong_Kong
    Seúl|Corea del Sur|Asia/Seoul
    Tokio|Japón|Asia/Tokyo
    Sídney|Australia|Australia/Sydney
    Auckland|Nueva Zelanda|Pacific/Auckland
""".trimIndent().lines().map { line -> line.split('|').let { City(it[0], it[1], it[2]) } }

internal fun offsetText(minutes: Long): String {
    if (minutes == 0L) return "Misma hora"
    val size = abs(minutes)
    return (if (minutes > 0) "+" else "−") + size / 60 + (if (size % 60 > 0) ":%02d".format(Locale.ROOT, size % 60) else "") + " h"
}

private fun plain(text: String) =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorldClockScreen() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("world_clock", Context.MODE_PRIVATE) }
    var chosen by remember {
        mutableStateOf((prefs.getString("cities", null) ?: "Lima|Ciudad de México|Nueva York|Madrid|Tokio").split('|')
            .mapNotNull { name -> worldCities.firstOrNull { it.name == name } })
    }
    var shift by remember { mutableFloatStateOf(0f) }
    var adding by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while (true) { now = Instant.now(); delay(1000 - System.currentTimeMillis() % 1000) } }
    fun store(list: List<City>) {
        chosen = list
        prefs.edit().putString("cities", list.joinToString("|") { it.name }).apply()
    }
    val here = ZoneId.systemDefault()
    val halfHours = shift.roundToInt()
    val moment = now.plusSeconds(halfHours * 1800L)
    ToolColumn {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Readout(DateTimeFormatter.ofPattern(if (halfHours == 0) "HH:mm:ss" else "HH:mm").format(moment.atZone(here)), size = 54.sp)
            Text(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", spanish).format(moment.atZone(here)).replaceFirstChar(Char::uppercase),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Panel(spacing = 2.dp) {
            Text(if (halfHours == 0) "Desliza para ver otra hora"
                else "Dentro de " + "%.1f".format(Locale.ROOT, halfHours / 2f).removeSuffix(".0") + " h", style = MaterialTheme.typography.labelLarge)
            Slider(shift, { shift = it }, valueRange = 0f..48f)
        }
        chosen.forEach { city ->
            val local = moment.atZone(ZoneId.of(city.zone))
            val gap = (local.offset.totalSeconds - moment.atZone(here).offset.totalSeconds) / 60L
            val day = local.hour in 6..17
            Panel(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Ico(if (day) Ph.sun else Ph.moon, size = 28.dp, tint = (if (day) Tone.AMBER else Tone.INDIGO).readable())
                    Column(Modifier.weight(1f)) {
                        Text(city.name, style = MaterialTheme.typography.titleMedium)
                        Text(DateTimeFormatter.ofPattern("EEE d", spanish).format(local) + " · " + offsetText(gap),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Readout(DateTimeFormatter.ofPattern("HH:mm").format(local), size = 28.sp)
                    IconAction(Ph.x, "Quitar ${city.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant) { store(chosen - city) }
                }
            }
        }
        MainButton("Agregar ciudad", Modifier.fillMaxWidth(), Ph.plus) { adding = true }
    }
    if (adding) ModalBottomSheet({ adding = false }) {
        var query by remember { mutableStateOf("") }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).imePadding(), Arrangement.spacedBy(10.dp)) {
            Field(query, { query = it }, "Ciudad o país", leading = Ph.magnifyingGlass)
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                worldCities.filter { it !in chosen && plain("${it.name} ${it.country}").contains(plain(query.trim())) }.forEach { city ->
                    Row(Modifier.fillMaxWidth().clickable { store(chosen + city); adding = false }.padding(vertical = 13.dp), Arrangement.SpaceBetween) {
                        Text(city.name)
                        Text(city.country, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun SolarLunarScreen() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("sun_place", Context.MODE_PRIVATE) }
    var place by remember { mutableStateOf(prefs.getString("place", null) ?: "-12.0464, -77.0428") }
    val point = parsePoint(place)
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val clock = DateTimeFormatter.ofPattern("HH:mm")
    fun at(rising: Boolean): LocalTime? = point?.let { (lat, lon) ->
        SunMath.utcMinutes(today, lat, lon, rising)?.let { minutes ->
            today.atStartOfDay(ZoneOffset.UTC).toInstant().plusSeconds((minutes * 60).toLong()).atZone(zone).toLocalTime()
        }
    }
    val rise = at(true); val set = at(false)
    val moon = SunMath.moonFraction(Instant.now())
    val scheme = MaterialTheme.colorScheme
    ToolColumn {
        Panel(padding = 20.dp) {
            val sun = Tone.AMBER.readable()
            val part = if (rise != null && set != null && rise < set)
                Duration.between(rise, LocalTime.now(zone)).toMinutes().toFloat() / Duration.between(rise, set).toMinutes() else -1f
            Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                val radius = minOf(size.width / 2 - 20.dp.toPx(), size.height - 28.dp.toPx())
                val base = Offset(center.x, size.height - 8.dp.toPx())
                val corner = base - Offset(radius, radius)
                val box = Size(radius * 2, radius * 2)
                val stroke = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
                drawArc(scheme.surfaceContainerHighest, 180f, 180f, false, corner, box, style = stroke)
                drawLine(scheme.outlineVariant, Offset(0f, base.y), Offset(size.width, base.y), 2.dp.toPx())
                if (part in 0f..1f) {
                    drawArc(sun, 180f, 180f * part, false, corner, box, style = stroke)
                    val angle = PI * (1 + part)
                    drawCircle(sun, 13.dp.toPx(), base + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * radius)
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Column { Text("Amanece", color = scheme.onSurfaceVariant); Readout(rise?.format(clock) ?: "–", size = 30.sp) }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Anochece", color = scheme.onSurfaceVariant); Readout(set?.format(clock) ?: "–", size = 30.sp)
                }
            }
        }
        if (rise != null && set != null && rise < set) StatGrid(listOf(
            Triple(Ph.sun, "Horas de luz", Duration.between(rise, set).let { "${it.toHours()} h ${it.toMinutes() % 60} min" }),
            Triple(Ph.camera, "Hora dorada", "${set.minusHours(1).format(clock)} – ${set.format(clock)}")))
        Panel(padding = 20.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Moon(moon, southern = (point?.first ?: 0.0) < 0, Modifier.size(92.dp))
                Column {
                    Text(SunMath.moonLabel(moon), style = MaterialTheme.typography.titleLarge)
                    Text("${((1 - cos(2 * PI * moon)) / 2 * 100).roundToInt()} % iluminada", color = scheme.onSurfaceVariant)
                    val days = ((.5 - moon).mod(1.0) * 29.53).roundToInt()
                    Text(when (days) { 0, 30 -> "Hoy hay luna llena"; 1 -> "Luna llena mañana"; else -> "Luna llena en $days días" },
                        color = scheme.onSurfaceVariant)
                }
            }
        }
        PlaceField(place, "Lugar (latitud, longitud)") {
            place = it
            if (parsePoint(it) != null) prefs.edit().putString("place", it).apply()
        }
        Note("Horas aproximadas para un horizonte despejado. Entre cerros, el sol sale más tarde y se oculta antes.")
    }
}

/** Dibuja la fase. En el hemisferio sur la luna creciente se ilumina por la izquierda. */
@Composable
private fun Moon(phase: Double, southern: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        val litRight = (phase < .5) != southern
        drawCircle(Color(0xFF39435F), r)
        val rows = 90
        val k = cos(2 * PI * phase).toFloat()
        for (i in 0..rows) {
            val y = -r + 2 * r * i / rows
            val half = sqrt((r * r - y * y).coerceAtLeast(0f))
            val from = if (litRight) half * k else -half
            val to = if (litRight) half else -half * k
            if (to > from) drawLine(Color(0xFFF4EBD0), center + Offset(from, y), center + Offset(to, y), 2 * r / rows + 1.5f)
        }
    }
}
