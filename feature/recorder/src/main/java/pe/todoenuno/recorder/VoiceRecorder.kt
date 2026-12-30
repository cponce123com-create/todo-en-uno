package pe.todoenuno.recorder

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
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Clip(val file: File, val length: Long)

private fun clock(millis: Long): String {
    val s = millis / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(Locale.ROOT, s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(Locale.ROOT, s / 60, s % 60)
}

private fun clips(folder: File): List<Clip> = folder.listFiles().orEmpty()
    .filter { it.isFile && it.extension.equals("m4a", true) }.sortedByDescending { it.lastModified() }.map { file ->
        val reader = MediaMetadataRetriever()
        val length = runCatching {
            reader.setDataSource(file.path)
            reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()
        }.getOrNull() ?: 0L
        runCatching { reader.release() }
        Clip(file, length)
    }

/** Nombre de archivo sin signos problemáticos ni rutas. */
internal fun safeName(text: String): String =
    text.trim().replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim('.', ' ').take(60)

@Composable
fun VoiceRecorderScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folder = remember(context) { Recording.folder(context) }
    var items by remember { mutableStateOf<List<Clip>>(emptyList()) }
    var version by remember { mutableIntStateOf(0) }
    var levels by remember { mutableStateOf(List(48) { 0f }) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf<File?>(null) }
    var position by remember { mutableFloatStateOf(0f) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var deleting by remember { mutableStateOf<File?>(null) }
    var exporting by remember { mutableStateOf<File?>(null) }
    fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun stopPlayer() { player?.release(); player = null; playing = null; position = 0f }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (granted()) { stopPlayer(); RecorderService.start(context) }
        else Recording.message = "Sin permiso de micrófono no se puede grabar."
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/mp4")) { uri ->
        val file = exporting
        exporting = null
        if (uri != null && file != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri)).use { out -> file.inputStream().use { it.copyTo(out) } }
                }
                context.say("Audio guardado")
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                context.say("No se pudo guardar el audio")
            }
        }
    }
    LaunchedEffect(Recording.saved, version) { items = withContext(Dispatchers.IO) { clips(folder) } }
    LaunchedEffect(Recording.active, Recording.paused) {
        elapsed = Recording.elapsed()
        if (!Recording.active) levels = List(48) { 0f }
        while (Recording.active && !Recording.paused) {
            levels = levels.drop(1) + Recording.level()
            elapsed = Recording.elapsed()
            delay(70)
        }
    }
    LaunchedEffect(player) {
        while (player != null) {
            player?.let { p -> position = runCatching { p.currentPosition.toFloat() / p.duration.coerceAtLeast(1) }.getOrDefault(0f) }
            delay(100)
        }
    }
    DisposableEffect(Unit) { onDispose { player?.release() } }
    fun play(file: File) {
        if (playing == file) { stopPlayer(); return }
        stopPlayer()
        val fresh = MediaPlayer()
        val ok = runCatching {
            fresh.setDataSource(file.path)
            fresh.setOnCompletionListener { stopPlayer() }
            fresh.prepare(); fresh.start()
        }.isSuccess
        if (ok) { player = fresh; playing = file } else { fresh.release(); context.say("No se puede reproducir") }
    }
    ToolColumn {
        Panel(padding = 22.dp, spacing = 18.dp) {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                Readout(clock(elapsed), size = 52.sp)
                val color = if (Recording.active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surfaceContainerHighest
                Canvas(Modifier.fillMaxWidth().height(72.dp)) {
                    val step = size.width / levels.size
                    levels.forEachIndexed { index, level ->
                        val height = (kotlin.math.sqrt(level) * size.height).coerceAtLeast(4.dp.toPx())
                        drawLine(color, Offset(step * (index + .5f), center.y - height / 2), Offset(step * (index + .5f), center.y + height / 2),
                            step * .5f, StrokeCap.Round)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (Recording.active) RoundAction(if (Recording.paused) Ph.play else Ph.pause,
                        if (Recording.paused) "Continuar" else "Pausar", size = 60.dp, primary = false) { Recording.togglePause() }
                    RoundAction(if (Recording.active) Ph.stop else Ph.microphone,
                        if (Recording.active) "Detener y guardar" else "Grabar", size = 92.dp, color = MaterialTheme.colorScheme.error) {
                        when {
                            Recording.active -> RecorderService.stop(context)
                            granted() -> { stopPlayer(); RecorderService.start(context) }
                            else -> request.launch(listOfNotNull(Manifest.permission.RECORD_AUDIO,
                                Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 }).toTypedArray())
                        }
                    }
                }
                Text(when {
                    Recording.paused -> "En pausa"
                    Recording.active -> "Grabando. Puedes apagar la pantalla."
                    else -> "Toca para grabar"
                }, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Recording.message?.let { Note(it, warning = true) }
        SectionTitle("Tus grabaciones") { if (items.isNotEmpty()) Text("${items.size}", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (items.isEmpty()) EmptyState(Ph.microphone, "Aquí aparecerán tus audios")
        items.forEach { (file, length) ->
            val on = playing == file
            Panel(padding = 10.dp, spacing = 6.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RoundAction(if (on) Ph.stop else Ph.play, if (on) "Parar" else "Escuchar ${file.nameWithoutExtension}", size = 48.dp) { play(file) }
                    Column(Modifier.weight(1f)) {
                        Text(file.nameWithoutExtension.replace('_', ' '), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${clock(length)} · " + SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("es-PE")).format(Date(file.lastModified())),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconAction(Ph.dotsThree, "Opciones") { menu = true }
                        DropdownMenu(menu, { menu = false }) {
                            @Composable fun option(text: String, icon: Int, action: () -> Unit) =
                                DropdownMenuItem({ Text(text) }, { menu = false; action() }, leadingIcon = { Ico(icon) })
                            option("Compartir", Ph.shareNetwork) { context.shareFile(file, "audio/mp4") }
                            option("Guardar en el teléfono", Ph.downloadSimple) { exporting = file; export.launch(file.name) }
                            option("Cambiar nombre", Ph.pencilSimple) { renaming = file }
                            option("Borrar", Ph.trash) { deleting = file }
                        }
                    }
                }
                if (on) Slider(position, { value -> position = value; player?.let { it.seekTo((it.duration * value).toInt()) } })
            }
        }
    }
    renaming?.let { file ->
        var name by remember(file) { mutableStateOf(file.nameWithoutExtension) }
        val target = File(folder, safeName(name) + ".m4a")
        val valid = safeName(name).isNotEmpty() && (target == file || !target.exists())
        AlertDialog({ renaming = null }, {
            TextButton({ stopPlayer(); if (target != file) file.renameTo(target); renaming = null; version++ }, enabled = valid) { Text("Guardar") }
        }, dismissButton = { TextButton({ renaming = null }) { Text("Cancelar") } }, title = { Text("Cambiar nombre") },
            text = { Field(name, { name = it }, "Nombre", error = !valid) })
    }
    deleting?.let { file ->
        AlertDialog({ deleting = null }, {
            TextButton({ if (playing == file) stopPlayer(); file.delete(); deleting = null; version++ }) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
        }, dismissButton = { TextButton({ deleting = null }) { Text("Cancelar") } }, title = { Text("¿Borrar esta grabación?") },
            text = { Text("${file.nameWithoutExtension} se eliminará para siempre.") })
    }
}
