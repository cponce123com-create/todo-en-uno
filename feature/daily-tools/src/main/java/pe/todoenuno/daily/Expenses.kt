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
import android.content.Context
import androidx.activity.compose.BackHandler
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt
import org.json.JSONObject

private val spanish = Locale.forLanguageTag("es-PE")

enum class Spend(val title: String, val icon: Int, val tone: Tone) {
    FOOD("Comida", Ph.forkKnife, Tone.ORANGE), TRANSPORT("Transporte", Ph.bus, Tone.BLUE), HOME("Casa", Ph.houseLine, Tone.GREEN),
    HEALTH("Salud", Ph.firstAid, Tone.RED), STUDY("Educación", Ph.graduationCap, Tone.INDIGO), FUN("Diversión", Ph.gameController, Tone.PINK),
    SHOPPING("Compras", Ph.shoppingCart, Tone.VIOLET), OTHER("Otros", Ph.coins, Tone.SLATE)
}

data class Expense(val id: String, val amount: Double, val kind: Spend, val note: String, val day: LocalDate) {
    companion object {
        fun store(context: Context) = JsonFile(context, "expenses.json", {
            Expense(it.getString("id"), it.getDouble("amount"), Spend.entries.firstOrNull { k -> k.name == it.optString("kind") } ?: Spend.OTHER,
                it.optString("note"), LocalDate.parse(it.getString("day")))
        }, { JSONObject().put("id", it.id).put("amount", it.amount).put("kind", it.kind.name).put("note", it.note).put("day", it.day.toString()) })

        fun csv(items: List<Expense>): String = "\uFEFFFecha,Categoría,Detalle,Monto (S/)\n" + items.sortedBy { it.day }.joinToString("\n") {
            // Un detalle que empiece con =, +, - o @ se trataría como fórmula en Excel.
            val safe = it.note.let { n -> if (n.firstOrNull()?.let { c -> c in "=+-@" } == true) "'$n" else n }.replace("\"", "\"\"")
            "${it.day},${it.kind.title},\"$safe\",${"%.2f".format(Locale.ROOT, it.amount)}"
        }
    }
}

@Composable
fun ExpensesScreen() {
    val context = LocalContext.current
    val store = remember(context) { Expense.store(context) }
    val prefs = remember(context) { context.getSharedPreferences("expenses", Context.MODE_PRIVATE) }
    val loaded = remember(store) { runCatching { store.load() } }
    var all by remember { mutableStateOf(loaded.getOrDefault(emptyList())) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var budget by remember { mutableFloatStateOf(prefs.getFloat("budget", 0f)) }
    var editing by remember { mutableStateOf<Expense?>(null) }
    var askBudget by remember { mutableStateOf(false) }
    fun save(next: List<Expense>) {
        all = next
        runCatching { store.save(next) }.onFailure { context.say("No se pudo guardar el gasto") }
    }
    BackHandler(editing != null) { editing = null }
    if (loaded.isFailure) { ToolColumn { Note("No se pudieron leer tus gastos. No se modificará el archivo guardado.", warning = true) }; return }
    editing?.let { current ->
        ExpenseEditor(current, all.any { it.id == current.id }, { save(all.filterNot { it.id == current.id }); editing = null }) { done ->
            save((all.filterNot { it.id == done.id } + done).sortedByDescending { it.day })
            month = YearMonth.from(done.day); editing = null
        }
        return
    }
    val items = all.filter { YearMonth.from(it.day) == month }.sortedByDescending { it.day }
    val total = items.sumOf { it.amount }
    ToolColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconAction(Ph.caretLeft, "Mes anterior", filled = true) { month = month.minusMonths(1) }
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", spanish)).replaceFirstChar(Char::uppercase), Modifier.weight(1f),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
            IconAction(Ph.caretRight, "Mes siguiente", filled = true, enabled = month < YearMonth.now()) { month = month.plusMonths(1) }
        }
        Panel(onClick = { askBudget = true }, padding = 20.dp) {
            Text("Gastaste", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Readout("S/ ${money(total)}", size = 40.sp)
            if (budget > 0) {
                val used = (total / budget).toFloat()
                val color = when { used > 1f -> Tone.RED; used > .8f -> Tone.AMBER; else -> Tone.GREEN }.readable()
                LinearProgressIndicator({ used.coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(10.dp), color = color, trackColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                Text(if (used > 1f) "Te pasaste S/ ${money(total - budget)} de tu límite" else "Te quedan S/ ${money(budget - total)} de S/ ${money(budget.toDouble())}", color = color)
            } else Text("Toca para poner un límite mensual", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        MainButton("Anotar gasto", Modifier.fillMaxWidth(), Ph.plus) {
            editing = Expense(UUID.randomUUID().toString(), 0.0, Spend.FOOD, "", if (month == YearMonth.now()) LocalDate.now() else month.atDay(1))
        }
        if (items.isEmpty()) EmptyState(Ph.wallet, "Sin gastos este mes", "Anota lo que gastas y mira en qué se va tu dinero.")
        else {
            Panel(spacing = 12.dp) {
                items.groupBy { it.kind }.mapValues { (_, list) -> list.sumOf { it.amount } }.entries.sortedByDescending { it.value }.forEach { (kind, sum) ->
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Ico(kind.icon, size = 20.dp, tint = kind.tone.readable())
                            Text(kind.title, Modifier.weight(1f))
                            Text("${(sum / total * 100).roundToInt()} %", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            Text("S/ ${money(sum)}", fontFamily = Digits)
                        }
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            Box(Modifier.fillMaxWidth((sum / total).toFloat().coerceIn(.02f, 1f)).fillMaxHeight().clip(CircleShape).background(kind.tone.from))
                        }
                    }
                }
            }
            SectionTitle("Detalle") {
                TextButton({
                    val file = File(context.shareFolder(), "Gastos-$month.csv")
                    file.writeText(Expense.csv(items)); context.shareFile(file, "text/csv")
                }) { Text("Exportar a Excel") }
            }
            items.forEach { expense ->
                Panel(onClick = { editing = expense }, padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconTile(expense.kind.icon, expense.kind.tone, size = 42.dp)
                        Column(Modifier.weight(1f)) {
                            Text(expense.note.ifBlank { expense.kind.title }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(expense.day.format(DateTimeFormatter.ofPattern("EEE d", spanish)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("S/ ${money(expense.amount)}", fontFamily = Digits)
                    }
                }
            }
        }
    }
    if (askBudget) {
        var text by remember { mutableStateOf(if (budget > 0) "%.0f".format(Locale.ROOT, budget) else "") }
        AlertDialog({ askBudget = false }, {
            TextButton({ budget = text.replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() && it > 0 } ?: 0f; prefs.edit().putFloat("budget", budget).apply(); askBudget = false }) { Text("Guardar") }
        }, dismissButton = { TextButton({ askBudget = false }) { Text("Cancelar") } }, title = { Text("Límite mensual") },
            text = { Field(text, { text = it.take(9) }, "Vacío para no usar límite", keyboard = KeyboardType.Decimal, suffix = "S/") })
    }
}

@Composable
private fun ExpenseEditor(expense: Expense, exists: Boolean, delete: () -> Unit, save: (Expense) -> Unit) {
    var amount by rememberSaveable(expense.id) { mutableStateOf(if (expense.amount > 0) "%.2f".format(Locale.ROOT, expense.amount) else "") }
    var kind by rememberSaveable(expense.id) { mutableStateOf(expense.kind) }
    var note by rememberSaveable(expense.id) { mutableStateOf(expense.note) }
    var day by rememberSaveable(expense.id) { mutableStateOf(expense.day) }
    val value = amount.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 && it < 1e8 }
    ToolColumn {
        Field(amount, { amount = it.take(11) }, "¿Cuánto gastaste?", keyboard = KeyboardType.Decimal, suffix = "S/")
        SectionTitle("¿En qué?")
        Spend.entries.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { option ->
                    val on = option == kind
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                        .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent).clickable { kind = option }.padding(vertical = 10.dp),
                        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                        IconTile(option.icon, option.tone, size = 46.dp)
                        Text(option.title, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }
        Field(note, { note = it.take(80) }, "Detalle (opcional)")
        DateButton("Día", day) { day = it }
        MainButton("Guardar", Modifier.fillMaxWidth(), Ph.check, enabled = value != null) { value?.let { save(expense.copy(amount = it, kind = kind, note = note.trim(), day = day)) } }
        if (exists) SoftButton("Borrar gasto", Modifier.fillMaxWidth(), Ph.trash, onClick = delete)
    }
}
