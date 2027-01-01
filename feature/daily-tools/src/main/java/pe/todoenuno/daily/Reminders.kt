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
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.delay
import pe.todoenuno.alerts.Alert
import pe.todoenuno.alerts.Alerts
import pe.todoenuno.alerts.Repeat

private val spanish = Locale.forLanguageTag("es-PE")

/** «Hoy, 8:00 a. m.», «Mañana, …» o la fecha completa. */
fun whenText(millis: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
    val at = Instant.ofEpochMilli(millis).atZone(zone)
    val days = ChronoUnit.DAYS.between(Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), at.toLocalDate())
    val day = when (days) {
        0L -> "Hoy"
        1L -> "Mañana"
        -1L -> "Ayer"
        in 2L..6L -> DateTimeFormatter.ofPattern("EEEE", spanish).format(at).replaceFirstChar(Char::uppercase)
        else -> DateTimeFormatter.ofPattern(if (days in 0L..300L) "d 'de' MMMM" else "d MMM yyyy", spanish).format(at)
    }
    return day + ", " + DateTimeFormatter.ofPattern("h:mm a", spanish).format(at)
}

@Composable
fun RemindersScreen() {
    val context = LocalContext.current
    var alerts by remember { mutableStateOf(Alerts.reminders(context)) }
    var editing by remember { mutableStateOf<Alert?>(null) }
    var allowed by remember { mutableStateOf(Alerts.canNotify(context)) }
    var exact by remember { mutableStateOf(Alerts.canScheduleExactly(context)) }
    val exactRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        exact = Alerts.canScheduleExactly(context)
        if (exact) Alerts.reschedulePending(context)
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = Alerts.canNotify(context) }
    LaunchedEffect(Unit) { while (true) { delay(5_000); alerts = Alerts.reminders(context); allowed = Alerts.canNotify(context); exact = Alerts.canScheduleExactly(context) } }
    fun askNotices() {
        if (Build.VERSION.SDK_INT >= 33) request.launch(Manifest.permission.POST_NOTIFICATIONS)
        else context.launch(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
    fun newOne() {
        val start = LocalDate.now().atTime(LocalTime.now().plusHours(1).truncatedTo(ChronoUnit.HOURS)).let { if (it.isBefore(java.time.LocalDateTime.now())) it.plusDays(1) else it }
        editing = Alert(Alerts.newId(context), "", "", start.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }
    val current = editing
    BackHandler(current != null) { editing = null }
    if (current != null) ReminderEditor(current, alerts.any { it.id == current.id }, { editing = null }, {
        Alerts.remove(context, current.id); alerts = Alerts.reminders(context); editing = null
    }) {
        Alerts.save(context, it); alerts = Alerts.reminders(context); editing = null
        if (!allowed && Build.VERSION.SDK_INT >= 33) askNotices()
    } else ToolColumn {
        MainButton("Nuevo recordatorio", Modifier.fillMaxWidth(), Ph.plus) { newOne() }
        if (!allowed && alerts.isNotEmpty()) Panel(onClick = { askNotices() }, color = MaterialTheme.colorScheme.errorContainer) {
            Text("Tus recordatorios no sonarán hasta que permitas las notificaciones. Toca aquí para activarlas.", color = MaterialTheme.colorScheme.onErrorContainer)
        }
        if (!exact && Build.VERSION.SDK_INT >= 31) Panel(onClick = { runCatching { exactRequest.launch(Alerts.exactAlarmSettings(context)) } }) {
            Text("Para recibir los avisos a la hora indicada, activa las alarmas y recordatorios. Sin este permiso pueden llegar tarde.")
        }
        val now = System.currentTimeMillis()
        val (next, past) = alerts.partition { it.enabled && it.at > now }
        if (alerts.isEmpty()) EmptyState(Ph.bellRinging, "Nada pendiente", "Pagos, medicinas, reuniones o cumpleaños: guarda aquí tus recordatorios.")
        next.sortedBy { it.at }.forEach { ReminderCard(it, Ph.bellRinging) { editing = it } }
        if (past.isNotEmpty()) {
            SectionTitle("Ya pasaron") {
                TextButton({ past.forEach { Alerts.remove(context, it.id) }; alerts = Alerts.reminders(context) }) { Text("Limpiar") }
            }
            past.sortedByDescending { it.at }.forEach { ReminderCard(it, Ph.check) { editing = it } }
        }
    }
}

@Composable
private fun ReminderCard(alert: Alert, icon: Int, onClick: () -> Unit) {
    Panel(onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Ico(icon, size = 28.dp, tint = if (alert.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Column {
                Text(alert.title, style = MaterialTheme.typography.titleMedium)
                Text(whenText(alert.at) + if (alert.repeat == Repeat.NONE) "" else " · " + alert.repeat.title.lowercase(),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (alert.text.isNotBlank()) Text(alert.text, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ReminderEditor(alert: Alert, exists: Boolean, close: () -> Unit, delete: () -> Unit, save: (Alert) -> Unit) {
    val zone = ZoneId.systemDefault()
    // Al editar uno repetido se parte de su próxima fecha, no de la primera.
    val start = remember(alert.id) { Instant.ofEpochMilli(alert.at).atZone(zone) }
    var title by rememberSaveable(alert.id) { mutableStateOf(alert.title) }
    var text by rememberSaveable(alert.id) { mutableStateOf(alert.text) }
    var date by rememberSaveable(alert.id) { mutableStateOf(start.toLocalDate()) }
    var time by rememberSaveable(alert.id) { mutableStateOf(start.toLocalTime()) }
    var repeat by rememberSaveable(alert.id) { mutableStateOf(alert.repeat) }
    val at = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
    val late = repeat == Repeat.NONE && at <= System.currentTimeMillis()
    ToolColumn {
        Field(title, { title = it.take(80) }, "¿Qué te recordamos?")
        DateButton("Día", date) { date = it }
        TimeButton("Hora", time) { time = it }
        Picker(Repeat.entries, repeat, label = { it.title }) { repeat = it }
        Field(text, { text = it.take(300) }, "Detalle (opcional)", singleLine = false)
        if (late) Note("Esa hora ya pasó. Elige una futura.", warning = true)
        MainButton("Guardar", Modifier.fillMaxWidth(), Ph.check, enabled = title.isNotBlank() && !late) {
            save(alert.copy(title = title.trim(), text = text.trim(), first = at, at = at, repeat = repeat, enabled = true))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton("Cancelar", Modifier.weight(1f), onClick = close)
            if (exists) SoftButton("Borrar", Modifier.weight(1f), Ph.trash, onClick = delete)
        }
    }
}
