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
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private const val RATE = 16000

internal class Mic(val granted: Boolean, val failed: Boolean, val ask: () -> Unit)

/** Entrega bloques de audio mientras la pantalla está abierta. Nada se guarda. */
@SuppressLint("MissingPermission")
@Composable
internal fun rememberMic(block: Int, onAudio: (ShortArray) -> Unit): Mic {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var failed by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(onAudio)
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(granted) {
        if (!granted) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val recorder = runCatching {
                AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 2, block * 2))
            }.getOrNull()
            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder?.release(); failed = true
                return@withContext
            }
            try {
                recorder.startRecording()
                val frame = ShortArray(block)
                while (currentCoroutineContext().isActive) {
                    var read = 0
                    while (read < block && currentCoroutineContext().isActive) {
                        val count = recorder.read(frame, read, block - read)
                        if (count <= 0) { failed = true; return@withContext }
                        read += count
                    }
                    if (read == block) current(frame)
                }
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
            }
        }
    }
    return Mic(granted, failed) { request.launch(Manifest.permission.RECORD_AUDIO) }
}

@Composable
fun SoundMeterScreen() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("sound_meter", Context.MODE_PRIVATE) }
    var level by remember { mutableDoubleStateOf(0.0) }
    var peak by remember { mutableDoubleStateOf(0.0) }
    var sum by remember { mutableDoubleStateOf(0.0) }
    var count by remember { mutableIntStateOf(0) }
    var offset by remember { mutableFloatStateOf(prefs.getFloat("offset", 0f)) }
    val mic = rememberMic(1600) { samples ->
        val raw = SoundMath.dbfs(samples, samples.size) + 90
        level = if (count == 0) raw else level * .6 + raw * .4
        peak = maxOf(peak, level); sum += level; count++
    }
    val shown = (level + offset).coerceIn(0.0, 130.0)
    KeepScreenOn(mic.granted)
    ToolColumn(centered = true) {
        if (!mic.granted) { PermissionCard(Ph.microphone, "Se escucha solo para medir el volumen. No se graba nada.", "Permitir micrófono", onClick = mic.ask); return@ToolColumn }
        Gauge((shown / 110).toFloat(), Modifier.fillMaxWidth().height(300.dp),
            color = when { shown < 60 -> Tone.GREEN; shown < 80 -> Tone.AMBER; else -> Tone.RED }.readable()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Readout("${shown.roundToInt()}", size = 84.sp)
                Text("dB aproximados", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(when { shown < 30 -> "Silencio"; shown < 45 -> "Muy tranquilo"; shown < 60 -> "Conversación"; shown < 75 -> "Ruidoso"; shown < 90 -> "Muy ruidoso"; else -> "Ensordecedor" },
                    style = MaterialTheme.typography.titleMedium)
            }
        }
        StatGrid(listOf(Triple(Ph.arrowUp, "Máximo", "${(peak + offset).roundToInt().coerceAtLeast(0)} dB"),
            Triple(Ph.pulse, "Promedio", if (count == 0) "–" else "${(sum / count + offset).roundToInt().coerceAtLeast(0)} dB")))
        SoftButton("Reiniciar medición", Modifier.fillMaxWidth(), Ph.arrowCounterClockwise) { peak = 0.0; sum = 0.0; count = 0 }
        Panel(spacing = 2.dp) {
            Text("Ajuste: ${if (offset > 0) "+" else ""}${offset.roundToInt()} dB", style = MaterialTheme.typography.titleMedium)
            Slider(offset, { offset = it }, valueRange = -30f..30f, onValueChangeFinished = { prefs.edit().putFloat("offset", offset).apply() })
        }
        Note("Cada micrófono es distinto: sirve para comparar, no como medición oficial. Si tienes un sonómetro, iguala el valor con el ajuste.")
        if (mic.failed) Note("Otra aplicación está usando el micrófono.", warning = true)
    }
}

private val guitar = listOf("Mi" to 82.41, "La" to 110.0, "Re" to 146.83, "Sol" to 196.0, "Si" to 246.94, "Mi" to 329.63)

@Composable
fun TunerScreen() {
    var pitch by remember { mutableStateOf<PitchResult?>(null) }
    var silent by remember { mutableIntStateOf(0) }
    val mic = rememberMic(4096) { frame ->
        val heard = PitchMath.detect(frame, RATE)?.let { PitchMath.note(it) }
        if (heard != null) { pitch = heard; silent = 0 } else if (++silent > 6) pitch = null
    }
    val cents = pitch?.cents ?: 0
    val needle by animateFloatAsState(cents / 50f, label = "aguja")
    val good = pitch != null && abs(cents) <= 5
    val color = if (good) Tone.GREEN.readable() else MaterialTheme.colorScheme.primary
    KeepScreenOn(mic.granted)
    ToolColumn(centered = true, spacing = 18.dp) {
        if (!mic.granted) { PermissionCard(Ph.guitar, "Se escucha tu instrumento para reconocer la nota. No se graba nada.", "Permitir micrófono", onClick = mic.ask); return@ToolColumn }
        if (pitch == null) Ico(Ph.guitar, Modifier.padding(vertical = 14.dp), 90.dp, color)
        else Text(pitch?.note.orEmpty().trimEnd { it.isDigit() || it == '-' }, fontSize = 108.sp, lineHeight = 118.sp, fontWeight = FontWeight.Bold, color = color)
        Text(when {
            pitch == null -> "Toca una cuerda"
            good -> "Afinado"
            cents < 0 -> "Está grave: tensa la cuerda"
            else -> "Está aguda: afloja la cuerda"
        }, style = MaterialTheme.typography.titleLarge)
        val scheme = MaterialTheme.colorScheme
        Canvas(Modifier.fillMaxWidth().height(96.dp)) {
            for (i in -10..10) {
                val x = center.x + i / 10f * size.width * .46f
                val tall = if (i == 0) 1f else if (i % 5 == 0) .6f else .35f
                drawLine(if (i == 0) Tone.GREEN.from else scheme.outlineVariant, Offset(x, size.height * (1 - tall) / 2), Offset(x, size.height * (1 + tall) / 2),
                    (if (i == 0) 4 else 3).dp.toPx(), StrokeCap.Round)
            }
            if (pitch != null) drawCircle(color, 15.dp.toPx(), Offset(center.x + needle.coerceIn(-1f, 1f) * size.width * .46f, center.y))
        }
        Text(pitch?.let { "%.1f Hz · %+d cents".format(Locale.ROOT, it.hz, it.cents) } ?: " ", fontFamily = Digits, color = scheme.onSurfaceVariant)
        SectionTitle("Guitarra, de la más gruesa a la más fina")
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            val near = pitch?.let { heard -> guitar.indices.minByOrNull { abs(log2(heard.hz / guitar[it].second)) }?.takeIf { abs(log2(heard.hz / guitar[it].second)) < .25 } }
            guitar.forEachIndexed { index, (name, hz) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .background(if (index == near) scheme.primary else scheme.surfaceContainerHigh).padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val ink = if (index == near) scheme.onPrimary else scheme.onSurface
                    Text(name, color = ink, style = MaterialTheme.typography.titleMedium)
                    Text("${hz.roundToInt()}", color = ink, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (mic.failed) Note("Otra aplicación está usando el micrófono.", warning = true)
    }
}
