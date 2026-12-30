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
import android.content.Context
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Escritura de la expresión, separada de la pantalla para poder probarla. */
object CalcInput {
    private val functions = setOf("sin", "cos", "tan", "asin", "acos", "atan", "log", "ln", "exp", "abs")
    private const val OPERATORS = "+−×÷^"

    fun press(expression: String, key: String, justSolved: Boolean = false): String {
        // Tras «=», un número empieza de nuevo y un operador continúa con el resultado.
        val base = if (justSolved && (key[0].isDigit() || key == "." || key in functions || key == "()")) "" else expression
        val last = base.lastOrNull()
        return when (key) {
            "AC" -> ""
            "⌫" -> functions.plus(listOf("sqrt", "cbrt")).filter { base.endsWith("$it(") }.maxByOrNull { it.length }
                ?.let { base.dropLast(it.length + 1) } ?: base.dropLast(1)
            "()" -> {
                val open = base.count { it == '(' } - base.count { it == ')' }
                if (open > 0 && last != null && last != '(' && last !in OPERATORS) "$base)" else "$base("
            }
            "." -> {
                val number = base.takeLastWhile { it.isDigit() || it == '.' }
                if ('.' in number) base else if (number.isEmpty()) base + "0." else "$base."
            }
            "+", "×", "÷", "−" -> when {
                base.isEmpty() || last == '(' -> if (key == "−") base + key else base
                last!! in OPERATORS -> if (key == "−" && last in "×÷^") base + key else base.trimEnd(*OPERATORS.toCharArray()) + key
                else -> base + key
            }
            "x²" -> if (base.isEmpty()) base else "$base^2"
            "xʸ" -> if (base.isEmpty()) base else "$base^"
            "√" -> base + "sqrt("
            "∛" -> base + "cbrt("
            "1/x" -> if (base.isEmpty()) "1÷" else "1÷($base)"
            "±" -> when {
                base.isEmpty() -> "−"
                base.startsWith("−(") && base.endsWith(")") -> base.substring(2, base.length - 1)
                else -> "−($base)"
            }
            in functions -> "$base$key("
            else -> base + key
        }.take(200)
    }

    /** Cierra los paréntesis pendientes para calcular mientras se escribe. */
    fun closed(expression: String): String =
        expression + ")".repeat((expression.count { it == '(' } - expression.count { it == ')' }).coerceAtLeast(0))

    fun pretty(expression: String): String = Regex("\\d+(\\.\\d*)?").replace(
        expression.replace("sqrt", "√").replace("cbrt", "∛")) { match ->
        val whole = match.value.substringBefore('.')
        val grouped = whole.reversed().chunked(3).joinToString(",").reversed()
        grouped + if ('.' in match.value) "." + match.value.substringAfter('.') else ""
    }
}

private val scientificKeys = listOf(
    listOf("sin", "cos", "tan", "π", "e"),
    listOf("asin", "acos", "atan", "log", "ln"),
    listOf("√", "∛", "x²", "xʸ", "!"),
    listOf("1/x", "±", "exp", "abs", "Ans"),
)
private val mainKeys = listOf(
    listOf("AC", "()", "%", "÷"),
    listOf("7", "8", "9", "×"),
    listOf("4", "5", "6", "−"),
    listOf("1", "2", "3", "+"),
    listOf("0", ".", "⌫", "="),
)
private val spoken = mapOf("AC" to "Borrar todo", "⌫" to "Borrar", "()" to "Paréntesis", "%" to "Por ciento",
    "÷" to "Dividir", "×" to "Multiplicar", "−" to "Restar", "+" to "Sumar", "=" to "Igual", "." to "Punto",
    "√" to "Raíz cuadrada", "∛" to "Raíz cúbica", "x²" to "Al cuadrado", "xʸ" to "Potencia", "!" to "Factorial",
    "1/x" to "Inverso", "±" to "Cambiar signo", "Ans" to "Último resultado")

@Composable
fun CalculatorScreen() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("scientific_history", Context.MODE_PRIVATE) }
    var expression by rememberSaveable { mutableStateOf("") }
    var solved by rememberSaveable { mutableStateOf(false) }
    var answer by rememberSaveable { mutableStateOf("0") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var angle by rememberSaveable { mutableStateOf(AngleUnit.DEG) }
    var scientific by rememberSaveable { mutableStateOf(prefs.getBoolean("scientific", false)) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var history by remember {
        mutableStateOf(prefs.getString("items", "").orEmpty().split("\u001e").filter { it.isNotBlank() }.take(50))
    }
    val preview = remember(expression, angle) {
        if (expression.isEmpty()) null
        else ScientificExpressionEngine.evaluate(CalcInput.closed(expression), angle).getOrNull()?.display
    }
    fun press(key: String) {
        error = null
        if (key == "=") {
            if (expression.isEmpty()) return
            ScientificExpressionEngine.evaluate(CalcInput.closed(expression), angle).onSuccess { value ->
                val entry = "${CalcInput.closed(expression)} = ${value.display}"
                history = (listOf(entry) + history).distinct().take(50)
                prefs.edit().putString("items", history.joinToString("\u001e")).apply()
                answer = value.display
                expression = value.display.replace('-', '−')
                solved = true
            }.onFailure { error = it.message ?: "Operación no válida" }
            return
        }
        expression = CalcInput.press(expression, if (key == "Ans") answer.replace('-', '−') else key, solved)
        solved = false
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        val display: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier.padding(horizontal = 20.dp), Arrangement.Bottom, Alignment.End) {
                val shown = CalcInput.pretty(expression).ifEmpty { "0" }
                SelectableLine(shown, when { shown.length > 22 -> 24.sp; shown.length > 11 -> 34.sp; else -> 54.sp })
                Text(error ?: preview?.takeIf { !solved && expression.any { c -> !c.isDigit() && c != '.' } }
                    ?.let { "= " + CalcInput.pretty(it) }.orEmpty(),
                    Modifier.fillMaxWidth().heightIn(min = 34.dp), textAlign = TextAlign.End,
                    color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleLarge, maxLines = 2)
            }
        }
        val toolbar: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(Ph.clockCounterClockwise, "Historial") { showHistory = true }
                IconAction(Ph.copy, "Copiar resultado", enabled = preview != null) { preview?.let { context.copyText("Resultado", it) } }
                Spacer(Modifier.weight(1f))
                if (scientific || wide) TextButton({ angle = if (angle == AngleUnit.DEG) AngleUnit.RAD else AngleUnit.DEG }) {
                    Text(if (angle == AngleUnit.DEG) "Grados" else "Radianes")
                }
                if (!wide) IconAction(Ph.function(scientific), if (scientific) "Modo simple" else "Modo científico",
                    tint = if (scientific) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) {
                    scientific = !scientific
                    prefs.edit().putBoolean("scientific", scientific).apply()
                }
            }
        }
        if (wide) Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f)) {
                toolbar(); display(Modifier.weight(1f).fillMaxWidth())
                Keys(scientificKeys, Modifier.weight(1.6f).padding(8.dp), small = true, ::press)
            }
            Keys(mainKeys, Modifier.weight(1f).fillMaxHeight().padding(8.dp), small = false, ::press)
        } else Column(Modifier.fillMaxSize()) {
            toolbar()
            display(Modifier.weight(1f).fillMaxWidth())
            if (scientific) Keys(scientificKeys, Modifier.weight(1.25f).padding(horizontal = 12.dp), small = true, ::press)
            Spacer(Modifier.height(8.dp))
            Keys(mainKeys, Modifier.weight(if (scientific) 2f else 2.4f).padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                small = false, ::press)
        }
    }
    if (showHistory) HistorySheet(history, { showHistory = false },
        { expression = it.substringBefore(" = "); solved = false; error = null; showHistory = false },
        { history = emptyList(); prefs.edit().remove("items").apply() })
}

private fun Ph.function(on: Boolean) = if (on) calculator else flask

@Composable
private fun SelectableLine(text: String, size: TextUnit) {
    val scroll = rememberScrollState()
    LaunchedEffect(text) { scroll.scrollTo(scroll.maxValue) }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll), Arrangement.End) {
        Text(text, fontSize = size, lineHeight = size * 1.15f, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun Keys(rows: List<List<String>>, modifier: Modifier, small: Boolean, press: (String) -> Unit) {
    Column(modifier, Arrangement.spacedBy(if (small) 6.dp else 9.dp)) {
        rows.forEach { row ->
            Row(Modifier.weight(1f), Arrangement.spacedBy(if (small) 6.dp else 9.dp)) {
                row.forEach { key ->
                    KeyCap(if (key == "()") "( )" else key, when {
                        key == "AC" -> KeyKind.CLEAR
                        key == "=" -> KeyKind.EQUALS
                        key in listOf("÷", "×", "−", "+") -> KeyKind.OPERATOR
                        key[0].isDigit() && key.length == 1 || key == "." -> KeyKind.NUMBER
                        else -> KeyKind.FUNCTION
                    }, Modifier.weight(1f).fillMaxHeight(), if (small) 15.sp else 25.sp,
                        if (key == "⌫") Ph.backspace else null, spoken[key] ?: key) { press(key) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistorySheet(history: List<String>, close: () -> Unit, use: (String) -> Unit, clear: () -> Unit) {
    ModalBottomSheet(close) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            SectionTitle("Historial") { if (history.isNotEmpty()) TextButton(clear) { Text("Borrar") } }
            if (history.isEmpty()) EmptyState(Ph.clockCounterClockwise, "Aún no hay cálculos")
            history.forEach { entry ->
                Column(Modifier.fillMaxWidth().clickable { use(entry) }.padding(vertical = 10.dp), horizontalAlignment = Alignment.End) {
                    Text(CalcInput.pretty(entry.substringBefore(" = ")), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(CalcInput.pretty(entry.substringAfter(" = ").substringBefore(" [")), style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

private val money = DecimalFormatSymbols(Locale.US)
internal fun amount(value: Double): String = DecimalFormat("#,##0.00", money).format(value)
internal fun number(text: String): Double? = text.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
