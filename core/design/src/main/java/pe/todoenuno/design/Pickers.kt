package pe.todoenuno.design

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val longDate = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-PE"))

@Composable
private fun ChoiceCard(@DrawableRes icon: Int, label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Panel(modifier, onClick = onClick, spacing = 2.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Ico(icon, size = 28.dp, tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Muestra la fecha y abre el calendario al tocarla. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateButton(label: String, date: LocalDate, modifier: Modifier = Modifier, onChange: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ChoiceCard(Ph.calendarDots, label, date.format(longDate).replaceFirstChar(Char::uppercase), modifier) { open = true }
    if (open) {
        val state = rememberDatePickerState(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), yearRange = 1900..2150)
        DatePickerDialog({ open = false }, {
            TextButton({
                state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                open = false
            }) { Text("Aceptar") }
        }, dismissButton = { TextButton({ open = false }) { Text("Cancelar") } }) { DatePicker(state) }
    }
}

/** Muestra la hora y abre el reloj al tocarla. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeButton(label: String, time: LocalTime, modifier: Modifier = Modifier, onChange: (LocalTime) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ChoiceCard(Ph.clock, label, time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("es-PE"))), modifier) { open = true }
    if (open) {
        val state = rememberTimePickerState(time.hour, time.minute, is24Hour = false)
        AlertDialog({ open = false }, {
            TextButton({ onChange(LocalTime.of(state.hour, state.minute)); open = false }) { Text("Aceptar") }
        }, dismissButton = { TextButton({ open = false }) { Text("Cancelar") } }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { TimePicker(state) }
        })
    }
}
