package pe.todoenuno.peru

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

data class QuakeReport(
    val magnitude:Double?,
    val depthKm:Double?,
    val date:String,
    val time:String,
    val reference:String,
    val latitude:Double?,
    val longitude:Double?,
    val source:String="IGP / CENSIS",
    val eventId:String="${date}|${time}|${reference}|${magnitude}",
    val eventTimeMillis:Long?=null,
)

object IgpService {
    const val PAGE="https://ultimosismo.igp.gob.pe/productos/reportes-sismicos"
    // Fuente histórica pública IGP, capa Sismos Reportados. Orden del servidor antes de paginar.
    const val ENDPOINT="https://ide.igp.gob.pe/arcgis/rest/services/monitoreocensis/SismosReportados/MapServer/0/query?where=fechaevento%20IS%20NOT%20NULL&outFields=code,fechaevento,hora,magnitud,prof,ref,lat,lon&returnGeometry=false&orderByFields=fechaevento%20DESC&resultRecordCount=30&f=json"

    fun decode(json:String):List<QuakeReport> {
        val root=JSONObject(json)
        if(root.has("error"))error("El servicio del IGP devolvió un error.")
        val array=root.optJSONArray("features")?:return emptyList()
        return newestFirst((0 until array.length()).mapNotNull {idx->
            val attrs=array.optJSONObject(idx)?.optJSONObject("attributes")?:return@mapNotNull null
            val historical=attrs.has("fechaevento")
            val instant=attrs.optLong("fechaevento",0L)
            if(historical && instant<=0L)return@mapNotNull null
            fun formatted(pattern:String)=SimpleDateFormat(pattern,Locale("es","PE")).apply {
                timeZone=java.util.TimeZone.getTimeZone("America/Lima")
            }.format(Date(instant))
            QuakeReport(
                attrs.optDouble("magnitud").takeIf{it.isFinite()},
                attrs.optDouble(if(historical)"prof" else "profundidad").takeIf{it.isFinite()},
                if(historical)formatted("dd/MM/yyyy") else attrs.optString("fecha_local"),
                if(historical)formatted("HH:mm:ss") else attrs.optString("hora_local"),
                attrs.optString(if(historical)"ref" else "referencia","Sin referencia"),
                attrs.optDouble(if(historical)"lat" else "latitud").takeIf{it.isFinite()},
                attrs.optDouble(if(historical)"lon" else "longitud").takeIf{it.isFinite()},
                eventId=attrs.optString("code").ifBlank { "igp-$instant-${attrs.optString("ref")}" },
                eventTimeMillis=instant.takeIf { it > 0L }
            )
        }).take(30)
    }
    fun newestFirst(events:List<QuakeReport>):List<QuakeReport> {
        val formats=listOf("dd/MM/yyyy HH:mm:ss","dd/MM/yyyy HH:mm","yyyy-MM-dd HH:mm:ss","yyyy-MM-dd HH:mm")
        fun timestamp(event:QuakeReport):Long {
            event.eventTimeMillis?.let { return it }
            val raw="${event.date} ${event.time}".trim()
            for(pattern in formats) {
                val parsed=runCatching {
                    SimpleDateFormat(pattern,Locale("es","PE")).apply { isLenient=false;timeZone=java.util.TimeZone.getTimeZone("America/Lima") }.parse(raw)
                }.getOrNull()
                if(parsed!=null)return parsed.time
            }
            return 0L
        }
        return events.sortedByDescending(::timestamp)
    }
    fun fetch():List<QuakeReport> {
        val conn=(URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            connectTimeout=9000
            readTimeout=9000
            requestMethod="GET"
            setRequestProperty("Accept","application/json")
        }
        return try {
            require(conn.responseCode==200){"Servidor IGP no disponible."}
            val raw=conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val result=StringBuilder()
                val buffer=CharArray(4096)
                while(true) {
                    val count=reader.read(buffer)
                    if(count<0)break
                    require(result.length+count<=200000){"Respuesta demasiado grande."}
                    result.append(buffer,0,count)
                }
                result.toString()
            }
            decode(raw)
        }finally{conn.disconnect()}
    }
}

@Composable
fun EarthquakesPeruScreen() {
    val context=LocalContext.current
    val lifecycleOwner=LocalLifecycleOwner.current
    val scope=rememberCoroutineScope()
    val prefs=remember(context){context.getSharedPreferences("igp_last_query",Context.MODE_PRIVATE)}
    var reports by remember{mutableStateOf<List<QuakeReport>>(runCatching {
        val saved=JSONArray(prefs.getString("reports","[]"))
        (0 until saved.length()).map { i ->
            val o=saved.getJSONObject(i)
            QuakeReport(
                o.optDouble("magnitude").takeIf{!o.isNull("magnitude") && it.isFinite()},
                o.optDouble("depthKm").takeIf{!o.isNull("depthKm") && it.isFinite()},
                o.optString("date"),o.optString("time"),o.optString("reference"),
                o.optDouble("latitude").takeIf{!o.isNull("latitude") && it.isFinite()},
                o.optDouble("longitude").takeIf{!o.isNull("longitude") && it.isFinite()},
                o.optString("source","IGP / CENSIS"),
                o.optString("eventId","${o.optString("date")}|${o.optString("time")}|${o.optString("reference")}|${o.optDouble("magnitude")}"),
                o.optLong("eventTimeMillis").takeIf{it>0L}
            )
        }
    }.getOrDefault(emptyList()))}
    var status by remember{mutableStateOf("")}
    var updated by remember{mutableStateOf(prefs.getLong("updated",0L))}
    var loading by remember{mutableStateOf(false)}
    var showAll by remember{mutableStateOf(false)}
    var alert by remember { mutableStateOf<QuakeReport?>(null) }
    var hasLoadedOnce by remember { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var threshold by remember { mutableStateOf(context.getSharedPreferences(QuakeAlerts.PREFS,Context.MODE_PRIVATE).getFloat("minimum_magnitude",4.5f)) }
    var monitor by remember { mutableStateOf(prefs.getBoolean("monitor_enabled",false) && QuakeAlerts.allowed(context)) }
    val notificationRequest=androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if(granted) { QuakeAlerts.enable(context);monitor=true;prefs.edit().putBoolean("monitor_enabled",true).apply() }
    }
    DisposableEffect(lifecycleOwner) {
        val observer=LifecycleEventObserver { _,event -> resumed=event==Lifecycle.Event.ON_RESUME }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun refresh(){
        if(loading)return
        loading=true
        scope.launch{
            runCatching {
                val (igp,usgs)=coroutineScope {
                    val igp=async(Dispatchers.IO){runCatching{IgpService.fetch()}}
                    val usgs=async { runCatching{QuakeAlerts.fetchUsgs()} }
                    igp.await() to usgs.await()
                }
                check(igp.isSuccess || usgs.isSuccess) { "No se pudo consultar ninguna fuente." }
                QuakeAlerts.deduplicate(igp.getOrNull().orEmpty()+usgs.getOrNull().orEmpty())
            }.onSuccess {list->
                    val previous=reports.mapTo(mutableSetOf()){it.eventId}
                    // Keep a bounded local history across app restarts; never invent events.
                    reports=IgpService.newestFirst((list+reports).distinctBy { it.eventId }).take(100)
                    alert=list.firstOrNull { hasLoadedOnce && it.eventId !in previous && (it.magnitude ?: 0.0)>=threshold &&
                        (it.eventTimeMillis ?: 0L)>=System.currentTimeMillis()-1_800_000L }
                    hasLoadedOnce=true
                    updated=System.currentTimeMillis()
                    val json=JSONArray()
                    reports.forEach { event ->
                        json.put(JSONObject().apply {
                            put("magnitude",event.magnitude ?: JSONObject.NULL)
                            put("depthKm",event.depthKm ?: JSONObject.NULL)
                            put("date",event.date);put("time",event.time)
                            put("reference",event.reference)
                            put("latitude",event.latitude ?: JSONObject.NULL)
                            put("longitude",event.longitude ?: JSONObject.NULL)
                            put("source",event.source);put("eventId",event.eventId)
                            put("eventTimeMillis",event.eventTimeMillis ?: JSONObject.NULL)
                        })
                    }
                    prefs.edit().putLong("updated",updated).putString("reports",json.toString()).apply()
                    val alertPrefs=context.getSharedPreferences(QuakeAlerts.PREFS,Context.MODE_PRIVATE)
                    alertPrefs.edit().putBoolean("initialized",true)
                        .putStringSet("seen",HashSet((alertPrefs.getStringSet("seen",emptySet()).orEmpty()+list.map{it.eventId}).toList().take(500))).apply()
                    status=if(list.isEmpty())"El servicio no devolvió eventos." else "Consulta completada."
                }.onFailure{status="No se pudo consultar ninguna fuente sísmica. Revisa tu conexión."}
            loading=false
        }
    }
    LaunchedEffect(resumed) {
        if (!resumed) return@LaunchedEffect
        refresh()
        while (true) { kotlinx.coroutines.delay(60_000L); refresh() }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(14.dp)){
        Text("Sismos registrados en Perú",style=MaterialTheme.typography.headlineSmall,
            fontWeight=FontWeight.Bold)
        Text("Datos oficiales del Instituto Geofísico del Perú (IGP / CENSIS).",
            style=MaterialTheme.typography.bodyMedium)
        Text("No predice terremotos ni sustituye una alerta temprana o avisos de INDECI.",
            color=MaterialTheme.colorScheme.error,
            style=MaterialTheme.typography.bodySmall)
        Button(onClick={refresh()},enabled=!loading) {
            Text(if(loading)"Consultando…" else "Actualizar fuentes sísmicas")
        }
        Text("Los reportes IGP/CENSIS se complementan con USGS. Todo en Uno no recibe alertas privadas de Google ni garantiza aviso previo.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.material3.OutlinedButton(onClick={
            if(monitor) { QuakeAlerts.disable(context); monitor=false; prefs.edit().putBoolean("monitor_enabled",false).apply() }
            else if(android.os.Build.VERSION.SDK_INT>=33 && androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED) {
                notificationRequest.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else if(QuakeAlerts.allowed(context)) { QuakeAlerts.enable(context);monitor=true;prefs.edit().putBoolean("monitor_enabled",true).apply() }
            else context.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,context.packageName))
        }) { Text(if(monitor)"Avisos de fondo activados" else "Activar avisos en segundo plano") }
        Text("Con esta pantalla abierta se actualiza aproximadamente cada minuto. En segundo plano Android puede demorar 15 minutos o más; estos avisos son de mejor esfuerzo.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Umbral de aviso: M ${"%.1f".format(Locale.US,threshold)}")
        Slider(value=threshold,onValueChange={threshold=it},onValueChangeFinished={context.getSharedPreferences(QuakeAlerts.PREFS,Context.MODE_PRIVATE).edit().putFloat("minimum_magnitude",threshold).apply()},valueRange=3f..7f,steps=7)
        if(status.isNotBlank())Text(status)
        if(updated>0L)Text(
            "Última consulta: ${SimpleDateFormat("dd/MM/yyyy HH:mm",Locale("es","PE")).format(Date(updated))}",
            color=MaterialTheme.colorScheme.onSurfaceVariant,
            style=MaterialTheme.typography.bodySmall)
        if(reports.isEmpty() && !loading)Text("Pulsa actualizar para consultar el evento disponible.")
        Text("Últimos ${minOf(5,reports.size)} reportes guardados")
        if(reports.size<5)Text("Aún hay menos de cinco reportes guardados. Actualiza para consultar los últimos eventos disponibles del IGP.",
            style=MaterialTheme.typography.bodySmall)
        (if(showAll)reports else reports.take(5)).forEach {event->
            Card(Modifier.fillMaxWidth()){
                Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Text("Magnitud: ${event.magnitude ?: "N/D"}",
                        style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    Text(event.reference)
                    Text("Fecha: ${event.date} ${event.time} (hora reportada por IGP)")
                    Text("Profundidad: ${event.depthKm?.let{"$it km"} ?: "N/D"}")
                    Text("Fuente: ${event.source}",style=MaterialTheme.typography.bodySmall)
                    if(event.latitude!=null && event.longitude!=null)
                        Text("Lat. ${event.latitude} · Lon. ${event.longitude}")
                }
            }
        }
        if(reports.size>5) Button(onClick={showAll=!showAll}) {
            Text(if(showAll)"Mostrar solo los últimos cinco" else "Ver historial local (${reports.size} eventos)")
        }
        Button(onClick={
            context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(IgpService.PAGE)))
        },modifier=Modifier.fillMaxWidth()) {
            Text("Ver reportes y antecedentes en portal oficial")
        }
        Text("La consulta trae hasta 30 reportes recientes del servicio histórico oficial. El historial local conserva hasta 100 eventos consultados. La app no crea ni modifica magnitudes.",
            style=MaterialTheme.typography.bodySmall,
            color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
    alert?.let { event -> AlertDialog(onDismissRequest={alert=null},title={Text("Sismo reportado · M ${event.magnitude ?: "N/D"}")},text={Text("${event.reference}\n${event.date} ${event.time}\nFuente: ${event.source}. Es un reporte, no una alerta temprana.")},confirmButton={androidx.compose.material3.TextButton(onClick={alert=null}){Text("Entendido")}}) }
}
