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
import java.math.BigDecimal
import java.math.MathContext
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

data class UnitChoice(val id: String, val name: String, val factor: Double)

private fun u(id: String, name: String, factor: Double) = UnitChoice(id, name, factor)

enum class UnitGroup(val title: String, val icon: Int, val units: List<UnitChoice>) {
    LENGTH("Longitud", Ph.ruler, listOf(u("m", "Metros", 1.0), u("km", "Kilómetros", 1000.0), u("cm", "Centímetros", 0.01),
        u("mm", "Milímetros", 0.001), u("in", "Pulgadas", 0.0254), u("ft", "Pies", 0.3048), u("yd", "Yardas", 0.9144),
        u("mi", "Millas", 1609.344), u("nmi", "Millas náuticas", 1852.0))),
    MASS("Peso", Ph.scales, listOf(u("kg", "Kilogramos", 1.0), u("g", "Gramos", 0.001), u("lb", "Libras", 0.45359237),
        u("oz", "Onzas", 0.028349523125), u("t", "Toneladas", 1000.0), u("arroba", "Arrobas (11.5 kg)", 11.5),
        u("qq", "Quintales (46 kg)", 46.0))),
    TEMP("Temperatura", Ph.thermometer, listOf(u("C", "Celsius", 1.0), u("F", "Fahrenheit", 1.0), u("K", "Kelvin", 1.0))),
    VOLUME("Volumen", Ph.drop, listOf(u("L", "Litros", 1.0), u("mL", "Mililitros", 0.001), u("m3", "Metros cúbicos", 1000.0),
        u("gal", "Galones (EE. UU.)", 3.785411784), u("taza", "Tazas (240 ml)", 0.24), u("cda", "Cucharadas (15 ml)", 0.015),
        u("cdta", "Cucharaditas (5 ml)", 0.005), u("floz", "Onzas líquidas", 0.0295735295625))),
    AREA("Área", Ph.gridFour, listOf(u("m2", "Metros cuadrados", 1.0), u("ha", "Hectáreas", 10000.0),
        u("km2", "Kilómetros cuadrados", 1e6), u("ft2", "Pies cuadrados", 0.09290304), u("ac", "Acres", 4046.8564224))),
    SPEED("Velocidad", Ph.gauge, listOf(u("kmh", "Kilómetros por hora", 1.0), u("ms", "Metros por segundo", 3.6),
        u("mph", "Millas por hora", 1.609344), u("kn", "Nudos", 1.852))),
    TIME("Tiempo", Ph.clock, listOf(u("s", "Segundos", 1.0), u("min", "Minutos", 60.0), u("h", "Horas", 3600.0),
        u("day", "Días", 86400.0), u("week", "Semanas", 604800.0))),
    DATA("Datos", Ph.hardDrives, listOf(u("B", "Bytes", 1.0), u("KiB", "KB (1024)", 1024.0), u("MiB", "MB (1024)", 1048576.0),
        u("GiB", "GB (1024)", 1073741824.0), u("TiB", "TB (1024)", 1099511627776.0), u("Mbit", "Megabits", 125000.0))),
    PRESSURE("Presión", Ph.waves, listOf(u("psi", "PSI", 6894.757293168), u("bar", "Bar", 100000.0), u("kPa", "Kilopascales", 1000.0),
        u("atm", "Atmósferas", 101325.0), u("Pa", "Pascales", 1.0), u("mmHg", "Milímetros de mercurio", 133.322387415))),
    ENERGY("Energía", Ph.lightning, listOf(u("kcal", "Kilocalorías", 4184.0), u("kJ", "Kilojulios", 1000.0),
        u("kWh", "Kilovatios hora", 3.6e6), u("J", "Julios", 1.0), u("BTU", "BTU", 1055.05585262))),
    POWER("Potencia", Ph.car, listOf(u("kW", "Kilovatios", 1000.0), u("W", "Vatios", 1.0), u("HP", "Caballos (HP)", 745.6998715823),
        u("CV", "Caballos (CV)", 735.49875)));
}

object UnitConverter {
    fun convert(value: Double, group: UnitGroup, from: String, to: String): Double {
        require(value.isFinite())
        val a = requireNotNull(group.units.firstOrNull { it.id == from })
        val b = requireNotNull(group.units.firstOrNull { it.id == to })
        if (group == UnitGroup.TEMP) {
            val celsius = when (from) { "F" -> (value - 32.0) * 5.0 / 9.0; "K" -> value - 273.15; else -> value }
            return when (to) { "F" -> celsius * 9.0 / 5.0 + 32.0; "K" -> celsius + 273.15; else -> celsius }
        }
        return value * a.factor / b.factor
    }
    fun show(value: Double): String = when {
        value == 0.0 -> "0"
        abs(value) in 1e-4..1e12 -> DecimalFormat("#,##0.######", DecimalFormatSymbols(Locale.US))
            .format(BigDecimal(value).round(MathContext(10)))
        else -> BigDecimal(value).round(MathContext(7)).stripTrailingZeros().toEngineeringString()
    }
}

@Composable
fun ConverterScreen() {
    val context = LocalContext.current
    var group by rememberSaveable { mutableStateOf(UnitGroup.LENGTH) }
    var from by rememberSaveable(group) { mutableStateOf(group.units[0].id) }
    var text by rememberSaveable { mutableStateOf("1") }
    val value = number(text)
    ToolColumn {
        Picker(UnitGroup.entries, group, label = { it.title }, icon = { it.icon }) { group = it }
        Panel {
            Field(text, { text = it.take(18) }, "Cantidad", keyboard = KeyboardType.Decimal, suffix = from, error = value == null)
            Picker(group.units, group.units.first { it.id == from }, label = { it.name }) { from = it.id }
        }
        SectionTitle("Equivale a")
        group.units.filter { it.id != from }.forEach { unit ->
            val result = value?.let { UnitConverter.show(UnitConverter.convert(it, group, from, unit.id)) } ?: "–"
            Panel(onClick = { if (value != null) context.copyText(unit.name, result.replace(",", "")) }, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(unit.name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(result, fontFamily = Digits, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    Text(if (unit.id.length > 4) "" else unit.id, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Note("Toca un resultado para copiarlo.")
    }
}
