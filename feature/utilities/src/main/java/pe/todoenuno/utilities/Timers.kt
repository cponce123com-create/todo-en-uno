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
import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import pe.todoenuno.alerts.Alert
import pe.todoenuno.alerts.Alerts

/** Texto de un tiempo: 1:05:09 si hay horas, 05:09 si no. */
internal fun clockText(millis: Long, roundUp: Boolean = true): String {
    val total = (millis.coerceAtLeast(0) + if (roundUp) 999 else 0) / 1000
    val h = total / 3600; val m = total / 60 % 60; val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(Locale.ROOT, h, m, s) else "%02d:%02d".format(Locale.ROOT, m, s)
}

@Composable
private fun timerPrefs(): SharedPreferences {
    val context = LocalContext.current
    return remember(context) { context.getSharedPreferences("timers", Context.MODE_PRIVATE) }
}

/** Hora actual que se refresca solo mientras hace falta. */
@Composable
private fun rememberNow(active: Boolean, period: Long): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) {
        now = System.currentTimeMillis()
        while (active) { delay(period); now = System.currentTimeMillis() }
    }
    return now
}

/** Devuelve una función que ejecuta la acción y, si falta, pide antes el permiso de avisos. */
@Composable
private fun withNoticePermission(action: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val current by rememberUpdatedState(action)
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { current() }
    return {
        if (Build.VERSION.SDK_INT >= 33 && !Alerts.canNotify(context))
            request.launch(Manifest.permission.POST_NOTIFICATIONS)
        else current()
    }
}

/** Sin permiso de avisos, la alarma suena igual mientras la pantalla esté abierta. */
@Composable
private fun InAppAlarm(ringing: Boolean) {
    val context = LocalContext.current
    DisposableEffect(ringing) {
        val player = if (ringing && !Alerts.canNotify(context)) runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                setDataSource(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                isLooping = true
                prepare()
                start()
            }
        }.getOrNull() else null
        onDispose { player?.release() }
    }
}

// ---- Cronómetro ------------------------------------------------------------------------------

@Composable
fun StopwatchScreen() {
    val prefs = timerPrefs()
    var startedAt by remember { mutableLongStateOf(prefs.getLong("sw_start", 0L)) }
    var saved by remember { mutableLongStateOf(prefs.getLong("sw_saved", 0L)) }
    var laps by remember {
        mutableStateOf(prefs.getString("sw_laps", "").orEmpty().split(',').mapNotNull(String::toLongOrNull))
    }
    val running = startedAt > 0L
    val now = rememberNow(running, 31L)
    val elapsed = saved + if (running) (now - startedAt).coerceAtLeast(0L) else 0L
    fun store(start: Long, total: Long, marks: List<Long>) {
        startedAt = start; saved = total; laps = marks
        prefs.edit().putLong("sw_start", start).putLong("sw_saved", total)
            .putString("sw_laps", marks.joinToString(",")).apply()
    }
    fun total() = saved + if (startedAt > 0L) System.currentTimeMillis() - startedAt else 0L
    KeepScreenOn(running)
    ToolColumn(centered = laps.isEmpty()) {
        Ring((elapsed % 60_000L) / 60_000f, Modifier.size(280.dp).align(Alignment.CenterHorizontally)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Readout(clockText(elapsed, roundUp = false), size = 46.sp)
                Readout(".%02d".format(Locale.ROOT, elapsed / 10 % 100), size = 24.sp,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp),
            Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            RoundAction(Ph.arrowCounterClockwise, "Reiniciar", size = 60.dp, primary = false, enabled = elapsed > 0) {
                store(0L, 0L, emptyList())
            }
            RoundAction(if (running) Ph.pause else Ph.play, if (running) "Pausar" else "Iniciar") {
                if (running) store(0L, total(), laps) else store(System.currentTimeMillis(), saved, laps)
            }
            RoundAction(Ph.flag, "Marcar vuelta", size = 60.dp, primary = false, enabled = running) {
                store(startedAt, saved, (listOf(total()) + laps).take(200))
            }
        }
        if (laps.isNotEmpty()) Panel(spacing = 12.dp) {
            val splits = laps.mapIndexed { i, mark -> mark - (laps.getOrNull(i + 1) ?: 0L) }
            val best = splits.min(); val worst = splits.max()
            laps.forEachIndexed { index, mark ->
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("Vuelta ${laps.size - index}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(lapText(splits[index]), fontFamily = Digits, color = when {
                        laps.size < 3 -> MaterialTheme.colorScheme.onSurface
                        splits[index] == best -> Tone.GREEN.readable()
                        splits[index] == worst -> Tone.RED.readable()
                        else -> MaterialTheme.colorScheme.onSurface
                    })
                    Text(lapText(mark), fontFamily = Digits)
                }
            }
        }
    }
}

private fun lapText(millis: Long) =
    clockText(millis, roundUp = false) + ".%02d".format(Locale.ROOT, millis / 10 % 100)

// ---- Temporizador ----------------------------------------------------------------------------

@Composable
fun CountdownScreen() {
    val context = LocalContext.current
    val prefs = timerPrefs()
    var exact by remember { mutableStateOf(Alerts.canScheduleExactly(context)) }
    val exactRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        exact = Alerts.canScheduleExactly(context)
        if (exact) Alerts.reschedulePending(context)
    }
    LaunchedEffect(Unit) { while (true) { delay(5_000); exact = Alerts.canScheduleExactly(context) } }
    var total by remember { mutableLongStateOf(prefs.getLong("cd_total", 300_000L)) }
    var left by remember { mutableLongStateOf(prefs.getLong("cd_left", total)) }
    var end by remember { mutableLongStateOf(prefs.getLong("cd_end", 0L)) }
    val started = end > 0L
    val now = rememberNow(started, 100L)
    val remaining = if (started) (end - now).coerceAtLeast(0L) else left
    val finished = started && remaining == 0L
    fun store(newTotal: Long, newLeft: Long, newEnd: Long) {
        total = newTotal; left = newLeft; end = newEnd
        prefs.edit().putLong("cd_total", newTotal).putLong("cd_left", newLeft).putLong("cd_end", newEnd).apply()
        if (newEnd > 0L) Alerts.save(context, Alert(Alerts.TIMER_ID, "¡Tiempo!",
            "Terminó tu temporizador de ${clockText(newTotal)}", newEnd, tool = "countdown"))
        else Alerts.remove(context, Alerts.TIMER_ID)
    }
    val start = withNoticePermission { if (left > 0) store(total, left, System.currentTimeMillis() + left) }
    KeepScreenOn(started && !finished)
    InAppAlarm(finished)
    ToolColumn(centered = true) {
        Ring(if (total > 0) remaining.toFloat() / total else 0f, Modifier.size(280.dp),
            color = if (finished) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Readout(clockText(remaining), size = if (remaining >= 3_600_000L) 44.sp else 58.sp)
                Text(when {
                    finished -> "¡Tiempo!"
                    started -> "Suena a las " + DateTimeFormatter.ofPattern("HH:mm")
                        .format(Instant.ofEpochMilli(end).atZone(ZoneId.systemDefault()))
                    left < total -> "En pausa"
                    else -> "Listo"
                }, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundAction(Ph.arrowCounterClockwise, "Reiniciar", size = 60.dp, primary = false) { store(total, total, 0L) }
            if (finished) RoundAction(Ph.stop, "Detener alarma") { store(total, total, 0L) }
            else RoundAction(if (started) Ph.pause else Ph.play, if (started) "Pausar" else "Iniciar",
                enabled = remaining > 0) { if (started) store(total, remaining, 0L) else start() }
            RoundAction(Ph.plus, "Sumar un minuto", size = 60.dp, primary = false, enabled = !finished) {
                val more = remaining + 60_000L
                store(maxOf(total, more), more, if (started) end + 60_000L else 0L)
            }
        }
        if (!started) {
            Picker(listOf(1, 3, 5, 10, 15, 20, 30, 45, 60), (total / 60_000L).toInt().takeIf { total % 60_000L == 0L } ?: -1,
                label = { "$it min" }) { store(it * 60_000L, it * 60_000L, 0L) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val parts = listOf(total / 3_600_000L, total / 60_000L % 60, total / 1000 % 60)
                listOf("Horas", "Min", "Seg").forEachIndexed { index, label ->
                    var text by remember(total) { mutableStateOf(parts[index].toString()) }
                    Field(text, { input ->
                        text = input.filter(Char::isDigit).take(2)
                        val values = parts.toMutableList().also {
                            it[index] = (text.toLongOrNull() ?: 0L).coerceAtMost(if (index == 0) 23L else 59L)
                        }
                        val millis = (values[0] * 3600 + values[1] * 60 + values[2]) * 1000
                        if (text.isNotEmpty() && millis != total) store(millis, millis, 0L)
                    }, label, Modifier.weight(1f), KeyboardType.Number)
                }
            }
        }
        if (!Alerts.canNotify(context)) Note("Sin permiso de notificaciones, solo sonará con esta pantalla abierta.")
        if (!exact && Build.VERSION.SDK_INT >= 31) Panel(onClick = { runCatching { exactRequest.launch(Alerts.exactAlarmSettings(context)) } }) {
            Text("Activa alarmas y recordatorios para que el temporizador suene a tiempo en segundo plano.")
        }
    }
}

// ---- Pomodoro --------------------------------------------------------------------------------

private enum class Plan(val title: String, val focus: Int, val rest: Int, val long: Int) {
    CLASSIC("25 / 5", 25, 5, 15), DEEP("50 / 10", 50, 10, 20), SHORT("15 / 3", 15, 3, 10)
}

@Composable
fun PomodoroScreen() {
    val context = LocalContext.current
    var exact by remember { mutableStateOf(Alerts.canScheduleExactly(context)) }
    val exactRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        exact = Alerts.canScheduleExactly(context)
        if (exact) Alerts.reschedulePending(context)
    }
    LaunchedEffect(Unit) { while (true) { delay(5_000); exact = Alerts.canScheduleExactly(context) } }
    val prefs = timerPrefs()
    val today = LocalDate.now().toString()
    var plan by remember { mutableStateOf(Plan.entries[prefs.getInt("po_plan", 0).coerceIn(0, 2)]) }
    var focus by remember { mutableStateOf(prefs.getBoolean("po_focus", true)) }
    var done by remember { mutableIntStateOf(if (prefs.getString("po_day", "") == today) prefs.getInt("po_done", 0) else 0) }
    fun length(isFocus: Boolean, sessions: Int, p: Plan = plan) = 60_000L * when {
        isFocus -> p.focus
        sessions > 0 && sessions % 4 == 0 -> p.long
        else -> p.rest
    }
    var left by remember { mutableLongStateOf(prefs.getLong("po_left", length(focus, done))) }
    var end by remember { mutableLongStateOf(prefs.getLong("po_end", 0L)) }
    val running = end > 0L
    val now = rememberNow(running, 200L)
    val remaining = if (running) (end - now).coerceAtLeast(0L) else left
    fun store(newLeft: Long, newEnd: Long) {
        left = newLeft; end = newEnd
        prefs.edit().putInt("po_plan", plan.ordinal).putBoolean("po_focus", focus).putInt("po_done", done)
            .putString("po_day", today).putLong("po_left", newLeft).putLong("po_end", newEnd).apply()
        if (newEnd > 0L) Alerts.save(context, Alert(Alerts.POMODORO_ID,
            if (focus) "Hora de descansar" else "Hora de enfocarse",
            if (focus) "Terminaste una sesión de ${plan.focus} minutos" else "Se acabó el descanso", newEnd, tool = "pomodoro"))
        else Alerts.remove(context, Alerts.POMODORO_ID)
    }
    fun change(finished: Boolean) {
        if (finished && focus) done++
        focus = !focus
        left = length(focus, done)
        end = 0L
        prefs.edit().putBoolean("po_focus", focus).putInt("po_done", done).putString("po_day", today)
            .putLong("po_left", left).putLong("po_end", 0L).apply()
    }
    LaunchedEffect(running, remaining == 0L) { if (running && remaining == 0L) change(finished = true) }
    val start = withNoticePermission { store(left, System.currentTimeMillis() + left) }
    KeepScreenOn(running)
    val color = if (focus) accentFill else Tone.GREEN.readable()
    ToolColumn(centered = true) {
        Picker(listOf(true, false), focus, centered = true,
            label = { if (it) "Enfoque" else "Descanso" }, icon = { if (it) Ph.brain else Ph.coffee }) {
            if (it != focus) { Alerts.remove(context, Alerts.POMODORO_ID); change(finished = false) }
        }
        Ring(remaining.toFloat() / length(focus, done), Modifier.size(280.dp), color = color) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Readout(clockText(remaining), size = 58.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val filled = if (done > 0 && done % 4 == 0 && !focus) 4 else done % 4
                    repeat(4) { Box(Modifier.size(11.dp).clip(CircleShape).background(
                        if (it < filled) color else MaterialTheme.colorScheme.surfaceContainerHighest)) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundAction(Ph.arrowCounterClockwise, "Reiniciar", size = 60.dp, primary = false) { store(length(focus, done), 0L) }
            RoundAction(if (running) Ph.pause else Ph.play, if (running) "Pausar" else "Iniciar", color = color) {
                if (running) store(remaining, 0L) else start()
            }
            RoundAction(Ph.caretRight, "Saltar", size = 60.dp, primary = false) {
                Alerts.remove(context, Alerts.POMODORO_ID); change(finished = false)
            }
        }
        if (!exact && Build.VERSION.SDK_INT >= 31) Panel(onClick = { runCatching { exactRequest.launch(Alerts.exactAlarmSettings(context)) } }) {
            Text("Activa alarmas y recordatorios para recibir los avisos a tiempo en segundo plano.")
        }
        Text(if (done == 1) "1 sesión hoy" else "$done sesiones hoy", style = MaterialTheme.typography.titleMedium)
        if (!running) Picker(Plan.entries, plan, centered = true, label = { it.title }) {
            plan = it
            store(length(focus, done, it), 0L)
        }
    }
}
