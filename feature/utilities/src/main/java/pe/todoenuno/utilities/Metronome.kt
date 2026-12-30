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
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private const val RATE = 44100

/** Un golpe seguido de silencio exacto: el ritmo lo marca el audio, no un temporizador. */
internal fun beatSamples(bpm: Int, accent: Boolean): ShortArray {
    val data = ShortArray((RATE * 60.0 / bpm).roundToInt())
    val pitch = if (accent) 1760.0 else 1175.0
    for (i in 0 until minOf(data.size, RATE / 20)) {
        val t = i / RATE.toDouble()
        data[i] = (sin(2 * PI * pitch * t) * exp(-t * 90) * 26000).toInt().toShort()
    }
    return data
}

@Composable
fun MetronomeScreen() {
    var bpm by rememberSaveable { mutableIntStateOf(100) }
    var beats by rememberSaveable { mutableIntStateOf(4) }
    var running by remember { mutableStateOf(false) }
    var beat by remember { mutableIntStateOf(-1) }
    var taps by remember { mutableStateOf<List<Long>>(emptyList()) }
    var error by remember { mutableStateOf(false) }
    val currentBpm by rememberUpdatedState(bpm)
    val currentBeats by rememberUpdatedState(beats)
    KeepScreenOn(running)
    LaunchedEffect(running) {
        if (!running) { beat = -1; return@LaunchedEffect }
        withContext(Dispatchers.IO) {
            val format = AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            val size = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val track = runCatching {
                AudioTrack.Builder().setAudioFormat(format).setBufferSizeInBytes(size)
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
            }.getOrNull()
            if (track == null) { error = true; running = false; return@withContext }
            try {
                track.play()
                var index = 0
                while (currentCoroutineContext().isActive) {
                    beat = index % currentBeats
                    val sound = beatSamples(currentBpm, beat == 0 && currentBeats > 1)
                    var from = 0
                    while (from < sound.size && currentCoroutineContext().isActive) {
                        val wrote = track.write(sound, from, minOf(2048, sound.size - from))
                        if (wrote <= 0) throw IllegalStateException()
                        from += wrote
                    }
                    index = (index + 1) % currentBeats
                }
            } catch (_: IllegalStateException) {
                if (currentCoroutineContext().isActive) { error = true; running = false }
            } finally {
                runCatching { track.pause(); track.flush() }
                track.release()
            }
            Unit
        }
    }
    ToolColumn(centered = true, spacing = 20.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(beats) { index ->
                Box(Modifier.size(if (index == 0) 24.dp else 18.dp).clip(CircleShape).background(
                    if (index == beat) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Readout("$bpm", size = 88.sp)
            Text("BPM · " + when { bpm < 60 -> "Largo"; bpm < 76 -> "Adagio"; bpm < 108 -> "Andante"
                bpm < 120 -> "Moderato"; bpm < 168 -> "Allegro"; bpm < 200 -> "Presto"; else -> "Prestissimo" },
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconAction(Ph.minus, "Menos rápido", filled = true, enabled = bpm > 30) { bpm-- }
            Slider(bpm.toFloat(), { bpm = it.roundToInt() }, Modifier.weight(1f).padding(horizontal = 10.dp), valueRange = 30f..240f)
            IconAction(Ph.plus, "Más rápido", filled = true, enabled = bpm < 240) { bpm++ }
        }
        Picker(listOf(1, 2, 3, 4, 6), beats, centered = true, label = { when (it) { 1 -> "Libre"; 6 -> "6/8"; else -> "$it/4" } }) { beats = it }
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundAction(if (running) Ph.stop else Ph.play, if (running) "Detener" else "Iniciar") { error = false; running = !running }
            SoftButton("Marcar a mano", icon = Ph.target) {
                val now = System.currentTimeMillis()
                taps = (taps.filter { now - it < 6000 } + now).takeLast(6)
                if (taps.size > 1 && now - taps[taps.size - 2] > 2200) taps = listOf(now)
                if (taps.size >= 3) bpm = (60_000.0 * (taps.size - 1) / (taps.last() - taps.first())).roundToInt().coerceIn(30, 240)
            }
        }
        if (error) Note("El audio no está disponible en este momento.", warning = true)
    }
}
