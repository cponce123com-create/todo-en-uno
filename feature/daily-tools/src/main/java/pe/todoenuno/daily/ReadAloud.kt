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
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale

/** Parte un texto largo por frases: el motor de voz no acepta más de 4000 caracteres por vez. */
internal fun speechParts(text: String, limit: Int = 600): List<String> {
    val parts = mutableListOf<String>()
    var current = StringBuilder()
    fun flush() { current.toString().trim().takeIf { it.isNotEmpty() }?.let(parts::add); current = StringBuilder() }
    Regex("[^.!?…\\n]+[.!?…\\n]*|[.!?…\\n]+").findAll(text).forEach { match ->
        match.value.chunked(limit).forEach { piece ->
            if (current.length + piece.length > limit) flush()
            current.append(piece)
        }
    }
    flush()
    return parts
}

@Composable
fun ReadAloudScreen() {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    var ready by remember { mutableStateOf<Boolean?>(null) }
    var spanish by remember { mutableStateOf(true) }
    var speaking by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var rate by rememberSaveable { mutableFloatStateOf(1f) }
    var part by rememberSaveable { mutableIntStateOf(0) }
    val parts = remember(text) { speechParts(text) }
    val main = androidx.core.content.ContextCompat.getMainExecutor(context)
    val file = remember(context) { File(context.shareFolder(), "lectura.wav") }
    val total by rememberUpdatedState(parts.size)
    val engine = remember(context) {
        var created: TextToSpeech? = null
        created = TextToSpeech(context.applicationContext) { status -> main.execute {
            val tts = created
            if (status != TextToSpeech.SUCCESS || tts == null) { ready = false; return@execute }
            val result = listOf(Locale.forLanguageTag("es-PE"), Locale.forLanguageTag("es-US"), Locale.forLanguageTag("es-MX"), Locale.forLanguageTag("es-ES"))
                .firstOrNull { tts.isLanguageAvailable(it) >= TextToSpeech.LANG_COUNTRY_AVAILABLE } ?: Locale.forLanguageTag("es")
            spanish = tts.setLanguage(result) >= TextToSpeech.LANG_AVAILABLE
            ready = true
        } }
        created.apply {
            setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String) = main.execute { id.toIntOrNull()?.let { part = it } }
                override fun onDone(id: String) = main.execute {
                    if (id == "archivo") { saving = false; context.shareFile(file, "audio/x-wav") }
                    else if (id.toIntOrNull() == total - 1) { speaking = false; part = 0 }
                }
                @Deprecated("Requerido por la clase base")
                override fun onError(id: String?) = main.execute { speaking = false; saving = false; context.say("El motor de voz no pudo leer el texto") }
            })
        }
    }
    DisposableEffect(engine) { onDispose { engine.stop(); engine.shutdown() } }
    fun speak(from: Int) {
        engine.setSpeechRate(rate)
        parts.drop(from).forEachIndexed { index, piece ->
            engine.speak(piece, if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, Bundle(), "${from + index}")
        }
        speaking = true
    }
    fun stop() { engine.stop(); speaking = false }
    KeepScreenOn(speaking)
    ToolColumn {
        when {
            ready == false -> Note("Tu teléfono no tiene un motor de voz. Instala «Servicios de voz de Google» desde Play Store.", warning = true)
            ready == true && !spanish -> Panel(onClick = { context.launch(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }) { Text("Falta la voz en español. Toca aquí para descargarla.") }
        }
        Field(text, { text = it.take(50000); part = 0; if (speaking) stop() }, "Texto para escuchar", singleLine = false, minLines = 7, maxLines = 12)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Ph.notebook, "Pegar", filled = true) {
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(context)?.let { text = (text + it).take(50000) }
            }
            IconAction(Ph.trash, "Borrar texto", filled = true, enabled = text.isNotEmpty()) { stop(); text = ""; part = 0 }
            Text("${text.length} caracteres", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (speaking) Panel(color = MaterialTheme.colorScheme.primaryContainer) {
            Text(parts.getOrElse(part) { "" }, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            RoundAction(Ph.rewind, "Frase anterior", size = 60.dp, primary = false, enabled = speaking && part > 0) { speak(part - 1) }
            RoundAction(if (speaking) Ph.pause else Ph.play, if (speaking) "Pausar" else "Escuchar", enabled = ready == true && parts.isNotEmpty()) {
                if (speaking) stop() else speak(part.coerceIn(0, parts.lastIndex))
            }
            RoundAction(Ph.fastForward, "Frase siguiente", size = 60.dp, primary = false, enabled = speaking && part < parts.lastIndex) { speak(part + 1) }
        }
        Panel {
            Text("Velocidad", style = MaterialTheme.typography.titleMedium)
            Picker(listOf(.7f, .85f, 1f, 1.2f, 1.5f), rate, label = { if (it == 1f) "Normal" else "$it×" }) { rate = it; if (speaking) speak(part) }
        }
        SoftButton(if (saving) "Creando audio…" else "Compartir como audio", Modifier.fillMaxWidth(), Ph.shareNetwork,
            enabled = ready == true && !saving && text.isNotBlank() && text.length <= 3900) {
            stop(); saving = true
            engine.setSpeechRate(rate)
            if (engine.synthesizeToFile(text, Bundle(), file, "archivo") != TextToSpeech.SUCCESS) saving = false
        }
        if (text.length > 3900) Note("Para compartir como audio, el texto puede tener hasta 3900 caracteres.")
    }
}
