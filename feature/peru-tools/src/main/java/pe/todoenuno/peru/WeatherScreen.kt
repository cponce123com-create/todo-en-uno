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
import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle as DayStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

fun weatherDescription(code: Int): String = when (code) {
    0 -> "Despejado"
    1 -> "Mayormente despejado"
    2 -> "Parcialmente nublado"
    3 -> "Nublado"
    45, 48 -> "Niebla"
    51, 53, 55, 56, 57 -> "Llovizna"
    61, 63, 65, 66, 67 -> "Lluvia"
    71, 73, 75, 77 -> "Nieve"
    80, 81, 82 -> "Chubascos"
    85, 86 -> "Chubascos de nieve"
    95, 96, 99 -> "Tormenta"
    else -> "Código meteorológico WMO $code"
}

fun weatherIcon(code: Int, day: Boolean = true): Int = when (code) {
    0, 1 -> if (day) Ph.sun else Ph.moon
    2 -> if (day) Ph.cloudSun else Ph.cloud
    3 -> Ph.cloud
    45, 48 -> Ph.cloudFog
    in 51..67, in 80..82 -> Ph.cloudRain
    in 71..77, 85, 86 -> Ph.cloudSnow
    in 95..99 -> Ph.cloudLightning
    else -> Ph.cloud
}

data class Place(val name: String, val region: String, val lat: Double, val lon: Double)
data class HourForecast(val time: LocalDateTime, val temperature: Double, val code: Int, val rain: Int)
data class DayForecast(val date: LocalDate, val max: Double, val min: Double, val code: Int, val rain: Int, val uv: Double)
data class Forecast(val place: Place, val saved: Long, val time: LocalDateTime, val temperature: Double, val feels: Double,
                    val humidity: Int, val wind: Double, val code: Int, val day: Boolean,
                    val hours: List<HourForecast>, val days: List<DayForecast>)

/** Pronóstico de Open-Meteo con copia local de la última consulta. */
object Weather {
    private fun prefs(context: Context) = context.getSharedPreferences("weather", Context.MODE_PRIVATE)

    fun cached(context: Context): Forecast? {
        val saved = prefs(context)
        val raw = saved.getString("json", null) ?: return null
        return runCatching { decode(place(JSONObject(saved.getString("place", "{}").orEmpty())), raw, saved.getLong("at", 0L)) }.getOrNull()
    }

    suspend fun search(query: String): List<Place> = withContext(Dispatchers.IO) {
        val results = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?count=8&language=es&format=json&name=" +
            URLEncoder.encode(query.trim(), "UTF-8"))).optJSONArray("results") ?: return@withContext emptyList()
        (0 until results.length()).map { index ->
            val item = results.getJSONObject(index)
            Place(item.optString("name"), listOf(item.optString("admin2"), item.optString("admin1"), item.optString("country"))
                .filter { it.isNotBlank() && it != item.optString("name") }.distinct().joinToString(", "),
                item.getDouble("latitude"), item.getDouble("longitude"))
        // Primero los lugares de Perú: hay un San Ramón en varios países.
        }.sortedByDescending { it.region.endsWith("Perú") }
    }

    suspend fun fetch(context: Context, place: Place): Forecast = withContext(Dispatchers.IO) {
        val raw = get("https://api.open-meteo.com/v1/forecast?latitude=${place.lat}&longitude=${place.lon}" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,is_day" +
            "&hourly=temperature_2m,weather_code,precipitation_probability" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,uv_index_max" +
            "&timezone=auto&forecast_days=7")
        val now = System.currentTimeMillis()
        decode(place, raw, now).also {
            prefs(context).edit().putString("json", raw).putLong("at", now).putString("place",
                JSONObject().put("name", place.name).put("region", place.region).put("lat", place.lat).put("lon", place.lon).toString()).apply()
        }
    }

    /** Actualiza si la copia tiene más de una hora. Sin ciudad elegida, no consulta nada. */
    suspend fun refreshIfOld(context: Context): Forecast? {
        val old = cached(context) ?: return null
        if (System.currentTimeMillis() - old.saved < 3_600_000L) return old
        return try { fetch(context, old.place) } catch (error: Exception) {
            if (error is CancellationException) throw error
            old
        }
    }

    private fun place(json: JSONObject) = Place(json.getString("name"), json.optString("region"), json.getDouble("lat"), json.getDouble("lon"))

    internal fun decode(place: Place, raw: String, saved: Long): Forecast {
        val root = JSONObject(raw)
        val current = root.getJSONObject("current")
        val time = LocalDateTime.parse(current.getString("time"))
        val hourly = root.getJSONObject("hourly"); val daily = root.getJSONObject("daily")
        fun JSONObject.list(key: String): JSONArray = getJSONArray(key)
        val hours = hourly.list("time").let { times ->
            (0 until times.length()).map {
                HourForecast(LocalDateTime.parse(times.getString(it)), hourly.list("temperature_2m").optDouble(it),
                    hourly.list("weather_code").optInt(it), hourly.list("precipitation_probability").optInt(it))
            }.filter { !it.time.isBefore(time.minusMinutes(59)) && it.temperature.isFinite() }.take(24)
        }
        val days = daily.list("time").let { dates ->
            (0 until dates.length()).map {
                DayForecast(LocalDate.parse(dates.getString(it)), daily.list("temperature_2m_max").optDouble(it),
                    daily.list("temperature_2m_min").optDouble(it), daily.list("weather_code").optInt(it),
                    daily.list("precipitation_probability_max").optInt(it), daily.list("uv_index_max").optDouble(it))
            }.filter { it.max.isFinite() && it.min.isFinite() }
        }
        return Forecast(place, saved, time, current.getDouble("temperature_2m"), current.getDouble("apparent_temperature"),
            current.getInt("relative_humidity_2m"), current.getDouble("wind_speed_10m"), current.getInt("weather_code"),
            current.optInt("is_day", 1) == 1, hours, days)
    }

    private fun get(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 9000; readTimeout = 9000; setRequestProperty("Accept", "application/json")
        }
        return try {
            check(connection.responseCode == 200) { "Servicio no disponible" }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally { connection.disconnect() }
    }
}

private fun degrees(value: Double) = "${value.roundToInt()}°"

@Composable
fun WeatherScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var forecast by remember { mutableStateOf(Weather.cached(context)) }
    var choosing by rememberSaveable { mutableStateOf(forecast == null) }
    var query by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Place>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun work(block: suspend () -> Unit) {
        busy = true; error = null
        scope.launch {
            try { block() } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = "No se pudo consultar. Revisa tu conexión."
            } finally { busy = false }
        }
    }
    LaunchedEffect(Unit) { Weather.refreshIfOld(context)?.let { forecast = it } }
    ToolColumn {
        val now = forecast
        if (choosing || now == null) {
            Field(query, { query = it.take(80) }, "¿De qué ciudad?", leading = Ph.magnifyingGlass, placeholder = "San Ramón, La Merced, Lima…")
            MainButton(if (busy) "Buscando…" else "Buscar", Modifier.fillMaxWidth(), enabled = !busy && query.trim().length >= 2) {
                work { found = Weather.search(query) }
            }
            found?.let { places ->
                if (places.isEmpty()) EmptyState(Ph.mapPin, "No encontramos esa ciudad", "Prueba con el nombre del distrito o la provincia.")
                places.forEach { place ->
                    Panel(onClick = { if (!busy) work { forecast = Weather.fetch(context, place); choosing = false; found = null; query = "" } }, padding = 14.dp, spacing = 2.dp) {
                        Text(place.name, style = MaterialTheme.typography.titleMedium)
                        Text(place.region, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (now != null) TextButton({ choosing = false }) { Text("Volver a ${now.place.name}") }
        } else {
            val tone = when { !now.day -> Tone.INDIGO; now.code in 0..2 -> Tone.BLUE; else -> Tone.SLATE }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(tone.from, tone.to)))) {
                Ico(weatherIcon(now.code, now.day), Modifier.align(Alignment.TopEnd).padding(18.dp), 120.dp, Color.White)
                Column(Modifier.padding(22.dp)) {
                    Text(now.place.name, color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Text(degrees(now.temperature), color = Color.White, fontSize = 82.sp, lineHeight = 92.sp, fontWeight = FontWeight.SemiBold)
                    Text(weatherDescription(now.code), color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text("Se siente como ${degrees(now.feels)} · ${agoText(now.saved)}", color = Color.White)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton("Cambiar ciudad", Modifier.weight(1f), Ph.mapPin) { choosing = true }
                SoftButton(if (busy) "Actualizando…" else "Actualizar", Modifier.weight(1f), Ph.arrowsClockwise, enabled = !busy) { work { forecast = Weather.fetch(context, now.place) } }
            }
            StatGrid(listOf(Triple(Ph.drop, "Humedad", "${now.humidity} %"), Triple(Ph.wind, "Viento", "${now.wind.roundToInt()} km/h"),
                Triple(Ph.sun, "UV máx.", now.days.firstOrNull()?.uv?.takeIf { it.isFinite() }?.roundToInt()?.toString() ?: "–")), columns = 3)
            SectionTitle("Próximas horas")
            Panel(padding = 6.dp) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    now.hours.forEachIndexed { index, hour ->
                        Column(Modifier.width(64.dp).padding(vertical = 10.dp), Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally) {
                            Text(if (index == 0) "Ahora" else "${hour.time.hour}:00", style = MaterialTheme.typography.labelMedium)
                            Ico(weatherIcon(hour.code, hour.time.hour in 6..17), size = 28.dp, tint = MaterialTheme.colorScheme.primary)
                            Text(degrees(hour.temperature), style = MaterialTheme.typography.titleMedium)
                            Text(if (hour.rain >= 10) "${hour.rain} %" else "", style = MaterialTheme.typography.labelSmall, color = Tone.BLUE.readable())
                        }
                    }
                }
            }
            SectionTitle("Esta semana")
            Panel(spacing = 4.dp) {
                val low = now.days.minOfOrNull { it.min } ?: 0.0
                val span = ((now.days.maxOfOrNull { it.max } ?: 1.0) - low).coerceAtLeast(1.0)
                now.days.forEachIndexed { index, day ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                        Text(if (index == 0) "Hoy" else day.date.dayOfWeek.getDisplayName(DayStyle.SHORT, Locale.forLanguageTag("es")).trimEnd('.').replaceFirstChar(Char::uppercase),
                            Modifier.width(38.dp), style = MaterialTheme.typography.titleSmall)
                        Ico(weatherIcon(day.code), size = 26.dp, tint = MaterialTheme.colorScheme.primary)
                        Text(if (day.rain >= 10) "${day.rain} %" else "", Modifier.width(40.dp), style = MaterialTheme.typography.labelSmall, color = Tone.BLUE.readable())
                        Text(degrees(day.min), Modifier.width(30.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                        val back = MaterialTheme.colorScheme.surfaceContainerHigh
                        Canvas(Modifier.weight(1f).height(8.dp)) {
                            val radius = CornerRadius(size.height / 2)
                            drawRoundRect(back, cornerRadius = radius)
                            val from = ((day.min - low) / span * size.width).toFloat(); val to = ((day.max - low) / span * size.width).toFloat()
                            drawRoundRect(Brush.horizontalGradient(listOf(Tone.CYAN.from, Tone.ORANGE.from), 0f, size.width),
                                Offset(from, 0f), Size((to - from).coerceAtLeast(size.height), size.height), radius)
                        }
                        Text(degrees(day.max), Modifier.width(30.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            Text("Datos: Open-Meteo.com", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        error?.let { Note(it, warning = true) }
    }
}
