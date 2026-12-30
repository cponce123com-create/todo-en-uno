package pe.todoenuno.peru

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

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

/** Últimos reportes consultados, disponibles sin conexión y para el inicio de la app. */
object QuakeCache {
    private fun prefs(context: Context) = context.getSharedPreferences("igp_last_query", Context.MODE_PRIVATE)

    fun updated(context: Context): Long = prefs(context).getLong("updated", 0L)

    fun load(context: Context): List<QuakeReport> = runCatching {
        val saved = JSONArray(prefs(context).getString("reports", "[]"))
        (0 until saved.length()).map { index ->
            val item = saved.getJSONObject(index)
            fun number(key: String) = item.optDouble(key).takeIf { !item.isNull(key) && it.isFinite() }
            QuakeReport(
                number("magnitude"), number("depthKm"), item.optString("date"), item.optString("time"),
                item.optString("reference"), number("latitude"), number("longitude"),
                item.optString("source", "IGP / CENSIS"),
                item.optString("eventId", "${item.optString("date")}|${item.optString("time")}|${item.optString("reference")}"),
                item.optLong("eventTimeMillis").takeIf { it > 0L })
        }
    }.getOrDefault(emptyList())

    fun save(context: Context, reports: List<QuakeReport>, now: Long = System.currentTimeMillis()) {
        val json = JSONArray()
        reports.forEach { event ->
            json.put(JSONObject().put("magnitude", event.magnitude ?: JSONObject.NULL)
                .put("depthKm", event.depthKm ?: JSONObject.NULL).put("date", event.date).put("time", event.time)
                .put("reference", event.reference).put("latitude", event.latitude ?: JSONObject.NULL)
                .put("longitude", event.longitude ?: JSONObject.NULL).put("source", event.source)
                .put("eventId", event.eventId).put("eventTimeMillis", event.eventTimeMillis ?: JSONObject.NULL))
        }
        prefs(context).edit().putLong("updated", now).putString("reports", json.toString()).apply()
    }
}
