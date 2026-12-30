package pe.todoenuno.utilities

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
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Battery(val percent: Int, val charging: Boolean, val celsius: Float, val volts: Float, val health: String) {
    companion object {
        fun from(intent: Intent?): Battery? {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: return null
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            if (level < 0) return null
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, 0)
            return Battery(level * 100 / scale,
                status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
                intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f,
                intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000f,
                when (intent.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
                    BatteryManager.BATTERY_HEALTH_GOOD -> "Buena"
                    BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Sobrecalentada"
                    BatteryManager.BATTERY_HEALTH_DEAD -> "Agotada"
                    BatteryManager.BATTERY_HEALTH_COLD -> "Fría"
                    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Sobrevoltaje"
                    else -> "Sin datos"
                })
        }
    }
}

/** Batería en vivo; se actualiza al enchufar o cambiar de nivel. */
@Composable
fun rememberBattery(): Battery? {
    val context = LocalContext.current
    var battery by remember { mutableStateOf<Battery?>(null) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) { battery = Battery.from(intent) }
        }
        battery = Battery.from(context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        onDispose { context.unregisterReceiver(receiver) }
    }
    return battery
}

/** Bytes libres y totales del almacenamiento interno. */
fun storage(): Pair<Long, Long> = runCatching {
    StatFs(Environment.getDataDirectory().path).let { it.availableBytes to it.totalBytes }
}.getOrDefault(0L to 0L)

fun gigabytes(bytes: Long): String = "%.1f GB".format(Locale.ROOT, bytes / 1e9)

@Composable
fun DeviceInfoScreen() {
    val context = LocalContext.current
    val battery = rememberBattery()
    val (free, total) = remember { storage() }
    val memory = remember {
        ActivityManager.MemoryInfo().also {
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it)
        }
    }
    val metrics = context.resources.displayMetrics
    val uptime = SystemClock.elapsedRealtime() / 60_000
    ToolColumn {
        Panel {
            Text("${Build.MANUFACTURER.replaceFirstChar(Char::uppercase)} ${Build.MODEL}", style = MaterialTheme.typography.headlineSmall)
            Text("Android ${Build.VERSION.RELEASE} · parche ${Build.VERSION.SECURITY_PATCH}",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                Triple("Batería", (battery?.percent ?: 0) / 100f, "${battery?.percent ?: "–"} %"),
                Triple("Espacio usado", if (total > 0) 1f - free.toFloat() / total else 0f,
                    "${if (total > 0) ((1f - free.toFloat() / total) * 100).roundToInt() else 0} %"),
                Triple("RAM usada", 1f - memory.availMem.toFloat() / memory.totalMem,
                    "${((1f - memory.availMem.toFloat() / memory.totalMem) * 100).roundToInt()} %"),
            ).forEach { (label, value, text) ->
                Panel(Modifier.weight(1f), padding = 12.dp) {
                    Ring(value, Modifier.fillMaxWidth().aspectRatio(1f), stroke = 8.dp) {
                        Text(text, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(label, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        StatGrid(listOf(
            Triple(Ph.lightning, "Carga", if (battery?.charging == true) "Conectado" else "Con batería"),
            Triple(Ph.thermometer, "Temperatura", battery?.let { "%.1f °C".format(Locale.ROOT, it.celsius) } ?: "Sin datos"),
            Triple(Ph.heart, "Salud de batería", battery?.health ?: "Sin datos"),
            Triple(Ph.hardDrives, "Espacio libre", "${gigabytes(free)} de ${gigabytes(total)}"),
            Triple(Ph.memory, "RAM libre", "${gigabytes(memory.availMem)} de ${gigabytes(memory.totalMem)}"),
            Triple(Ph.cpu, "Procesador", "${Runtime.getRuntime().availableProcessors()} núcleos"),
            Triple(Ph.deviceMobile, "Pantalla", "${metrics.widthPixels} × ${metrics.heightPixels}"),
            Triple(Ph.clock, "Encendido hace", "${uptime / 1440} d ${uptime / 60 % 24} h ${uptime % 60} min"),
        ))
        SoftButton("Liberar espacio", Modifier.fillMaxWidth(), Ph.hardDrives) {
            context.launch(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
        }
    }
}

private data class NetState(val type: String, val internet: Boolean, val metered: Boolean, val vpn: Boolean,
                            val ip: String, val dns: String)

@Composable
fun NetworkInfoScreen() {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<NetState?>(null) }
    var latency by remember { mutableStateOf<Int?>(null) }
    var speed by remember { mutableStateOf<Double?>(null) }
    var testing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun read(caps: NetworkCapabilities?, link: LinkProperties?): NetState? = caps?.let {
        NetState(
            when {
                it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Datos móviles"
                it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Cable"
                else -> "Otra red"
            },
            it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            it.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
            link?.linkAddresses?.map { a -> a.address }?.firstOrNull { a -> a is Inet4Address }?.hostAddress ?: "Sin datos",
            link?.dnsServers?.joinToString("\n") { d -> d.hostAddress.orEmpty() }?.ifBlank { null } ?: "Sin datos")
    }
    DisposableEffect(manager) {
        fun refresh(network: Network?) {
            state = network?.let { read(manager.getNetworkCapabilities(it), manager.getLinkProperties(it)) }
        }
        refresh(manager.activeNetwork)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refresh(network)
            override fun onLinkPropertiesChanged(network: Network, link: LinkProperties) = refresh(network)
            override fun onLost(network: Network) { state = null }
        }
        manager.registerDefaultNetworkCallback(callback)
        onDispose { manager.unregisterNetworkCallback(callback) }
    }
    fun test() {
        testing = true; failed = false; latency = null; speed = null
        scope.launch {
            try {
                latency = withContext(Dispatchers.IO) {
                    (1..4).map {
                        val from = SystemClock.elapsedRealtimeNanos()
                        Socket().use { s -> s.connect(InetSocketAddress("1.1.1.1", 443), 4000) }
                        (SystemClock.elapsedRealtimeNanos() - from) / 1e6
                    }.min().roundToInt()
                }
                withContext(Dispatchers.IO) {
                    val connection = URL("https://speed.cloudflare.com/__down?bytes=10000000").openConnection() as HttpURLConnection
                    connection.connectTimeout = 6000; connection.readTimeout = 6000
                    try {
                        connection.inputStream.use { input ->
                            val buffer = ByteArray(32768)
                            val from = SystemClock.elapsedRealtime()
                            var bytes = 0L
                            while (true) {
                                ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                bytes += count
                                val millis = SystemClock.elapsedRealtime() - from
                                if (millis > 300) speed = bytes * 8.0 / millis / 1000
                                if (millis > 10_000) break
                            }
                            if (speed == null) speed = bytes * 8.0 / (SystemClock.elapsedRealtime() - from).coerceAtLeast(1) / 1000
                        }
                    } finally { connection.disconnect() }
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                failed = true
            } finally { testing = false }
        }
    }
    ToolColumn {
        val current = state
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                IconTile(if (current == null) Ph.warning else Ph.wifiHigh, if (current == null) Tone.RED else Tone.GREEN)
                Column {
                    Text(current?.type ?: "Sin conexión", style = MaterialTheme.typography.titleLarge)
                    Text(when {
                        current == null -> "Revisa el Wi-Fi o tus datos"
                        !current.internet -> "Conectado, pero sin Internet"
                        else -> "Con acceso a Internet"
                    }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Panel(padding = 20.dp) {
            Gauge(((speed ?: 0.0) / 100).toFloat(), Modifier.fillMaxWidth().height(230.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Readout(speed?.let { "%.1f".format(Locale.ROOT, it) } ?: "–", size = 46.sp)
                    Text("Mbps de bajada", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    latency?.let { Text("Respuesta: $it ms", style = MaterialTheme.typography.labelLarge) }
                }
            }
            MainButton(if (testing) "Midiendo…" else "Medir velocidad", Modifier.fillMaxWidth(), Ph.gauge,
                enabled = !testing && current != null) { test() }
            if (failed) Note("No se pudo completar la prueba. Inténtalo de nuevo.", warning = true)
            Note("Cada prueba descarga hasta 10 MB" + if (current?.metered == true) " y estás usando una red con límite de datos." else ".")
        }
        if (current != null) StatGrid(listOf(
            Triple(Ph.deviceMobile, "IP en tu red", current.ip), Triple(Ph.globeHemisphereWest, "Servidores DNS", current.dns),
            Triple(Ph.coins, "Red con límite", if (current.metered) "Sí" else "No"),
            Triple(Ph.shieldCheck, "VPN", if (current.vpn) "Activa" else "No")))
    }
}
