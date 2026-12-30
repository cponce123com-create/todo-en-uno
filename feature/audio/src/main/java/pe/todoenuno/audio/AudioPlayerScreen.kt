package pe.todoenuno.audio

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
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import java.util.Locale
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private data class Track(val uri: String, val name: String)

private fun timeText(value: Long): String {
    val s = (value / 1000L).coerceAtLeast(0L)
    return if (s >= 3600) "%d:%02d:%02d".format(Locale.ROOT, s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(Locale.ROOT, s / 60, s % 60)
}

@Composable
fun AudioPlayerScreen() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("audio_queue", Context.MODE_PRIVATE) }
    var queue by remember {
        mutableStateOf(runCatching {
            val saved = JSONArray(prefs.getString("tracks", "[]"))
            (0 until saved.length()).map { saved.getJSONObject(it).let { o -> Track(o.getString("uri"), o.getString("name")) } }
        }.getOrDefault(emptyList()))
    }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var index by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    fun store(list: List<Track>) {
        queue = list
        prefs.edit().putString("tracks", JSONArray().apply {
            list.forEach { put(JSONObject().put("uri", it.uri).put("name", it.name)) }
        }.toString()).apply()
    }
    fun item(track: Track) = MediaItem.Builder().setUri(Uri.parse(track.uri)).setMediaId(track.uri)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(track.name).build()).build()
    fun sync(player: Player) {
        playing = player.isPlaying
        index = player.currentMediaItemIndex
        title = player.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()
        speed = player.playbackParameters.speed
    }
    DisposableEffect(context) {
        val future = MediaController.Builder(context, SessionToken(context, ComponentName(context, AudioPlaybackService::class.java))).buildAsync()
        var active = true
        future.addListener({
            runCatching { future.get() }.onSuccess { ready ->
                if (active) {
                    if (ready.mediaItemCount == 0 && queue.isNotEmpty()) ready.setMediaItems(queue.map(::item))
                    controller = ready
                    sync(ready)
                }
            }.onFailure { if (active) error = "No se pudo iniciar el reproductor." }
        }, ContextCompat.getMainExecutor(context))
        onDispose { active = false; MediaController.releaseFuture(future) }
    }
    DisposableEffect(controller) {
        val current = controller
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = sync(player)
            override fun onPlayerError(failure: androidx.media3.common.PlaybackException) {
                error = "No se pudo abrir ese audio. Quizá lo moviste o lo borraste."
            }
        }
        current?.addListener(listener)
        onDispose { current?.removeListener(listener) }
    }
    LaunchedEffect(controller) {
        while (true) {
            controller?.let { position = it.currentPosition.coerceAtLeast(0L); duration = it.duration.coerceAtLeast(0L) }
            delay(400L)
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val fresh = uris.filter { uri -> queue.none { it.uri == uri.toString() } }.map { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
            }.getOrNull() ?: "Audio"
            Track(uri.toString(), name.substringBeforeLast('.'))
        }
        if (fresh.isNotEmpty()) controller?.let { player ->
            val first = queue.size
            store(queue + fresh)
            player.addMediaItems(fresh.map(::item))
            if (!player.isPlaying) { player.seekTo(first, 0L); player.prepare(); player.play() }
            error = null
        }
    }
    fun toggle(player: MediaController) {
        error = null
        if (player.isPlaying) player.pause() else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0, 0L)
            player.play()
        }
    }
    ToolColumn {
        if (queue.isEmpty()) {
            EmptyState(Ph.musicNote, "Tu música y tus audios", "Elige uno o varios archivos del teléfono. Siguen sonando con la pantalla apagada.")
            MainButton("Elegir audios", Modifier.fillMaxWidth(), Ph.plus, enabled = controller != null) { pick.launch(arrayOf("audio/*")) }
        } else {
            Panel(padding = 20.dp, spacing = 14.dp) {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                    val scheme = MaterialTheme.colorScheme
                    Box(Modifier.size(150.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Tone.PINK.from, Tone.VIOLET.to))), Alignment.Center) {
                        Ico(Ph.headphones, size = 76.dp, tint = Color.White)
                    }
                    Text(title.ifEmpty { queue.first().name }, style = MaterialTheme.typography.titleLarge, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    Column {
                        Slider(dragging ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f, { dragging = it },
                            enabled = duration > 0, onValueChangeFinished = {
                                dragging?.let { controller?.seekTo((it * duration).toLong()) }
                                dragging = null
                            })
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            Text(timeText(dragging?.let { (it * duration).toLong() } ?: position), fontFamily = Digits, color = scheme.onSurfaceVariant)
                            Text(timeText(duration), fontFamily = Digits, color = scheme.onSurfaceVariant)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconAction(Ph.caretLeft, "Anterior") { controller?.seekToPrevious() }
                        IconAction(Ph.rewind, "Retroceder") { controller?.seekBack() }
                        RoundAction(if (playing) Ph.pause else Ph.play, if (playing) "Pausar" else "Reproducir", size = 76.dp, enabled = controller != null) { controller?.let(::toggle) }
                        IconAction(Ph.fastForward, "Adelantar") { controller?.seekForward() }
                        IconAction(Ph.caretRight, "Siguiente") { controller?.seekToNext() }
                    }
                }
            }
            error?.let { Note(it, warning = true) }
            Panel {
                Text("Velocidad", style = MaterialTheme.typography.titleMedium)
                Picker(listOf(.75f, 1f, 1.25f, 1.5f, 2f), speed, label = { "$it×".replace(".0×", "×") }) { controller?.setPlaybackSpeed(it) }
                val left = if (SleepTimer.endsAt > 0) (SleepTimer.endsAt - SystemClock.elapsedRealtime()).coerceAtLeast(0) / 60_000 + 1 else 0
                Text(if (left > 0) "Se apaga en $left min" else "Apagado automático", style = MaterialTheme.typography.titleMedium)
                Picker(listOf(0, 15, 30, 45, 60), if (left > 0) -1 else 0, label = { if (it == 0) "No" else "$it min" }) {
                    SleepTimer.endsAt = if (it == 0) 0L else SystemClock.elapsedRealtime() + it * 60_000L
                }
            }
            SectionTitle("Lista · ${queue.size}") {
                TextButton({ store(emptyList()); controller?.run { stop(); clearMediaItems() } }) { Text("Vaciar") }
            }
            queue.forEachIndexed { at, track ->
                Panel(onClick = { controller?.run { seekTo(at, 0L); prepare(); play() }; error = null }, padding = 8.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Ico(if (at == index && playing) Ph.speakerHigh else Ph.musicNote, Modifier.padding(start = 8.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(track.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = if (at == index) FontWeight.SemiBold else FontWeight.Normal)
                        IconAction(Ph.x, "Quitar ${track.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant) {
                            store(queue.filterIndexed { i, _ -> i != at })
                            controller?.let { if (at < it.mediaItemCount) it.removeMediaItem(at) }
                        }
                    }
                }
            }
            SoftButton("Agregar audios", Modifier.fillMaxWidth(), Ph.plus) { pick.launch(arrayOf("audio/*")) }
        }
    }
}
