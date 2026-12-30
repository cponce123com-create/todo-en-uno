package pe.todoenuno.daily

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
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.net.Uri
import kotlin.math.PI
import kotlin.math.sin
import org.json.JSONObject
import pe.todoenuno.location.mapsLink
import pe.todoenuno.location.rememberFix

private data class Line(val number: String, val name: String, val detail: String, val icon: Int, val tone: Tone)

/** Centrales nacionales de Perú, según gob.pe. */
private val lines = listOf(
    Line("105", "Policía", "Robos y violencia", Ph.policeCar, Tone.BLUE),
    Line("116", "Bomberos", "Incendios y rescates", Ph.fireTruck, Tone.RED),
    Line("106", "SAMU", "Ambulancia", Ph.ambulance, Tone.ORANGE),
    Line("100", "Línea 100", "Violencia familiar o sexual", Ph.handHeart, Tone.PINK),
    Line("115", "Defensa Civil", "Desastres", Ph.shieldCheck, Tone.GREEN),
    Line("110", "Policía de Carreteras", "Accidentes en ruta", Ph.car, Tone.INDIGO),
)

data class Contact(val name: String, val phone: String) {
    companion object {
        fun store(context: Context) = JsonFile(context, "contacts.json", { Contact(it.getString("name"), it.getString("phone")) },
            { JSONObject().put("name", it.name).put("phone", it.phone) })
    }
}

/** Sirena que sube y baja, por el canal de alarma para que suene aunque el teléfono esté en silencio. */
private fun siren(): AudioTrack {
    val rate = 22050
    val data = ShortArray(rate * 2)
    var phase = 0.0
    for (i in data.indices) {
        val sweep = 1100 + 650 * sin(2 * PI * i / data.size - PI / 2)
        phase += 2 * PI * sweep / rate
        data[i] = ((if (sin(phase) > 0) .55 else -.55) * 32000 + sin(phase) * 9000).toInt().coerceIn(-32767, 32767).toShort()
    }
    return AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(data.size * 2).build().apply {
            write(data, 0, data.size)
            setLoopPoints(0, data.size, -1)
        }
}

@Composable
fun EmergencyScreen() {
    val context = LocalContext.current
    val store = remember(context) { Contact.store(context) }
    var contacts by remember { mutableStateOf(runCatching { store.load() }.getOrDefault(emptyList())) }
    var adding by remember { mutableStateOf(false) }
    var sounding by remember { mutableStateOf(false) }
    val fix = rememberFix()
    fun save(next: List<Contact>) { contacts = next; runCatching { store.save(next) }.onFailure { context.say("No se pudo guardar el contacto") } }
    fun dial(number: String) = context.launch(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)), "Este dispositivo no puede llamar")
    DisposableEffect(sounding) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val before = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        val track = if (sounding) runCatching {
            runCatching { audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0) }
            siren().apply { play() }
        }.getOrNull() else null
        onDispose {
            if (sounding || track != null) {
                runCatching { track?.stop() }
                track?.release()
                runCatching { audio.setStreamVolume(AudioManager.STREAM_ALARM, before, 0) }
            }
        }
    }
    ToolColumn {
        lines.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { line ->
                    Box(Modifier.weight(1f).height(126.dp).clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(line.tone.from, line.tone.to)))
                        .clickable(onClickLabel = "Marcar ${line.number}") { dial(line.number) }.padding(14.dp)) {
                        Ico(line.icon, Modifier.align(Alignment.TopEnd), 34.dp, Color.White)
                        Column(Modifier.align(Alignment.BottomStart)) {
                            Text(line.number, color = Color.White, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
                            Text(line.name, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(line.detail, color = Color.White, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        Text("Al tocar se abre el marcador con el número listo. Tú confirmas la llamada.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MainButton(if (sounding) "Apagar sirena" else "Sonar sirena", Modifier.fillMaxWidth(), if (sounding) Ph.speakerSlash else Ph.siren, danger = !sounding) { sounding = !sounding }
        SectionTitle("Avisar dónde estoy")
        val here = fix.location
        val message = here?.let { "Necesito ayuda. Estoy aquí: ${mapsLink(it)}" }
        when {
            !fix.granted -> PermissionCard(Ph.mapPin, "Permite la ubicación para mandar un mensaje con el lugar exacto donde estás.", "Permitir ubicación", onClick = fix.ask)
            !fix.enabled && here == null -> Note("Enciende la ubicación del teléfono para poder compartirla.", warning = true)
            message == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp); Text("Buscando tu ubicación…")
            }
            else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (contacts.isNotEmpty()) MainButton("SMS a mis contactos", Modifier.weight(1f), Ph.chatText) {
                    context.launch(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + contacts.joinToString(";") { it.phone.filter { c -> c.isDigit() || c == '+' } }))
                        .putExtra("sms_body", message))
                }
                SoftButton("WhatsApp y otros", Modifier.weight(1f).height(54.dp), Ph.shareNetwork) { context.shareText(message) }
            }
        }
        SectionTitle("Mis contactos de confianza") { if (contacts.size < 5) TextButton({ adding = true }) { Text("Agregar") } }
        if (contacts.isEmpty()) Text("Agrega a tu familia para llamarla o escribirle desde aquí.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        contacts.forEach { contact ->
            Panel(onClick = { dial(contact.phone) }, padding = 10.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(Ph.phone, Tone.GREEN, size = 44.dp)
                    Column(Modifier.weight(1f)) {
                        Text(contact.name, style = MaterialTheme.typography.titleMedium)
                        Text(contact.phone, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconAction(Ph.x, "Quitar a ${contact.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant) { save(contacts - contact) }
                }
            }
        }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        val valid = name.isNotBlank() && phone.count(Char::isDigit) >= 6
        AlertDialog({ adding = false }, { TextButton({ save(contacts + Contact(name.trim(), phone.trim())); adding = false }, enabled = valid) { Text("Guardar") } },
            dismissButton = { TextButton({ adding = false }) { Text("Cancelar") } }, title = { Text("Contacto de confianza") }, text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(name, { name = it.take(40) }, "Nombre")
                    Field(phone, { phone = it.take(18) }, "Celular", keyboard = KeyboardType.Phone)
                }
            })
    }
}
