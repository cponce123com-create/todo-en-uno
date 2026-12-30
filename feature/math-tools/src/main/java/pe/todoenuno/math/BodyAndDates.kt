package pe.todoenuno.math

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
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

object BodyMath {
    fun bmi(kilos: Double, cm: Double): Double? {
        if (!kilos.isFinite() || !cm.isFinite() || kilos <= 0 || cm <= 0) return null
        return kilos / (cm / 100.0).pow(2.0)
    }
    fun age(birthday: LocalDate, today: LocalDate = LocalDate.now()): Period? =
        if (birthday.isAfter(today)) null else Period.between(birthday, today)
}

object DateMath {
    /** Días de lunes a viernes después de [from] y hasta [to] inclusive. No descuenta feriados. */
    fun weekdays(from: LocalDate, to: LocalDate): Long {
        val (a, b) = if (from <= to) from to to else to to from
        val days = ChronoUnit.DAYS.between(a, b)
        var count = days / 7 * 5
        var day = a.plusDays(days / 7 * 7)
        while (day < b) {
            day = day.plusDays(1)
            if (day.dayOfWeek != DayOfWeek.SATURDAY && day.dayOfWeek != DayOfWeek.SUNDAY) count++
        }
        return count
    }
    fun nextBirthday(born: LocalDate, today: LocalDate): LocalDate {
        val thisYear = born.withYear(today.year)
        return if (thisYear < today) born.withYear(today.year + 1) else thisYear
    }
}

private val longDate = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-PE"))

private fun years(n: Int) = if (n == 1) "1 año" else "$n años"
private fun months(n: Int) = if (n == 1) "1 mes" else "$n meses"
private fun days(n: Long) = if (n == 1L) "1 día" else "%,d días".format(Locale.US, n)

@Composable
fun AgeScreen() {
    var born by rememberSaveable { mutableStateOf(LocalDate.of(1995, 1, 1)) }
    val today = LocalDate.now()
    val age = BodyMath.age(born, today)
    ToolColumn {
        DateButton("Fecha de nacimiento", born) { born = it }
        if (age == null) Note("Esa fecha todavía no llega.", warning = true)
        else {
            Panel(color = MaterialTheme.colorScheme.primaryContainer) {
                val ink = MaterialTheme.colorScheme.onPrimaryContainer
                Readout("${age.years}", unit = if (age.years == 1) "año" else "años", size = 64.sp, color = ink)
                Text("${months(age.months)} y ${days(age.days.toLong())}", color = ink, style = MaterialTheme.typography.titleMedium)
            }
            val next = DateMath.nextBirthday(born, today)
            StatGrid(listOf(
                Triple(Ph.cake, "Próximo cumpleaños", ChronoUnit.DAYS.between(today, next).let { if (it == 0L) "¡Hoy!" else "En ${days(it)}" }),
                Triple(Ph.sun, "Días vividos", days(ChronoUnit.DAYS.between(born, today))),
                Triple(Ph.calendarDots, "Naciste un", DateTimeFormatter.ofPattern("EEEE", Locale.forLanguageTag("es-PE")).format(born)),
                Triple(Ph.star, "Cumplirás", years(next.year - born.year))))
        }
    }
}

@Composable
fun BmiScreen() {
    var kg by rememberSaveable { mutableStateOf("70") }
    var cm by rememberSaveable { mutableStateOf("170") }
    val result = BodyMath.bmi(number(kg) ?: Double.NaN, number(cm) ?: Double.NaN)
    ToolColumn {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(kg, { kg = it.take(6) }, "Peso", Modifier.weight(1f), KeyboardType.Decimal, "kg")
            Field(cm, { cm = it.take(6) }, "Estatura", Modifier.weight(1f), KeyboardType.Decimal, "cm")
        }
        Gauge((((result ?: 10.0) - 10) / 35).toFloat(), Modifier.fillMaxWidth().height(250.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Readout(result?.let { "%.1f".format(Locale.ROOT, it) } ?: "–", size = 56.sp)
                Text("Índice de masa corporal", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Note("Es una referencia para adultos. No mide músculo ni grasa y no reemplaza la opinión de un profesional de salud.")
    }
}

@Composable
fun DateToolsScreen() {
    var between by rememberSaveable { mutableStateOf(true) }
    var from by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var to by rememberSaveable { mutableStateOf(LocalDate.now().plusMonths(1)) }
    var amount by rememberSaveable { mutableStateOf("30") }
    var unit by rememberSaveable { mutableStateOf(ChronoUnit.DAYS) }
    var subtract by rememberSaveable { mutableStateOf(false) }
    ToolColumn {
        Picker(listOf(true, false), between, label = { if (it) "Entre dos fechas" else "Sumar o restar" }) { between = it }
        DateButton(if (between) "Desde" else "Partiendo de", from) { from = it }
        if (between) {
            DateButton("Hasta", to) { to = it }
            val total = abs(ChronoUnit.DAYS.between(from, to))
            val period = if (from <= to) Period.between(from, to) else Period.between(to, from)
            Panel(color = MaterialTheme.colorScheme.primaryContainer) {
                Readout("%,d".format(Locale.US, total), unit = if (total == 1L) "día" else "días", size = 56.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            StatGrid(listOf(
                Triple(Ph.calendarDots, "Son", listOfNotNull(
                    period.years.takeIf { it > 0 }?.let(::years), period.months.takeIf { it > 0 }?.let(::months),
                    period.days.takeIf { it > 0 || period.isZero }?.let { days(it.toLong()) }).joinToString(", ")),
                Triple(Ph.clock, "En semanas", "${total / 7} y ${days(total % 7)}"),
                Triple(Ph.coffee, "De lunes a viernes", days(DateMath.weekdays(from, to)))))
            Note("El conteo de lunes a viernes no descuenta feriados.")
        } else {
            Picker(listOf(false, true), subtract, label = { if (it) "Restar" else "Sumar" }) { subtract = it }
            Field(amount, { amount = it.filter(Char::isDigit).take(5) }, "Cantidad", keyboard = KeyboardType.Number)
            Picker(listOf(ChronoUnit.DAYS, ChronoUnit.WEEKS, ChronoUnit.MONTHS, ChronoUnit.YEARS), unit, label = {
                when (it) { ChronoUnit.DAYS -> "Días"; ChronoUnit.WEEKS -> "Semanas"; ChronoUnit.MONTHS -> "Meses"; else -> "Años" }
            }) { unit = it }
            val result = runCatching { from.plus((amount.toLongOrNull() ?: 0L) * if (subtract) -1 else 1, unit) }.getOrNull()
            Panel(color = MaterialTheme.colorScheme.primaryContainer) {
                Text(result?.format(longDate)?.replaceFirstChar(Char::uppercase) ?: "Fuera de rango",
                    style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}
