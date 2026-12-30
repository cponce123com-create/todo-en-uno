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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class ListItem(val text: String, val done: Boolean = false, val price: Double? = null)
data class Checklist(val id: String, val name: String, val items: List<ListItem>) {
    val left get() = items.count { !it.done }
    val total get() = items.sumOf { it.price ?: 0.0 }

    fun asText(): String = name + "\n" + items.joinToString("\n") {
        (if (it.done) "✓ " else "• ") + it.text + (it.price?.let { p -> " (S/ ${money(p)})" } ?: "")
    } + if (total > 0) "\nTotal: S/ ${money(total)}" else ""

    companion object {
        fun store(context: android.content.Context) = JsonFile(context, "lists.json", { json ->
            val items = json.optJSONArray("items") ?: JSONArray()
            Checklist(json.getString("id"), json.optString("name"), (0 until items.length()).map { index ->
                items.getJSONObject(index).let { ListItem(it.optString("text"), it.optBoolean("done"), it.optDouble("price").takeIf(Double::isFinite)) }
            })
        }, { list ->
            JSONObject().put("id", list.id).put("name", list.name).put("items", JSONArray().apply {
                list.items.forEach { put(JSONObject().put("text", it.text).put("done", it.done).apply { it.price?.let { p -> put("price", p) } }) }
            })
        })

        /** «leche 4.50» o «pan S/ 2» separa el precio del nombre. */
        fun parse(raw: String): ListItem {
            val match = Regex("^(.*\\S)\\s+(?:s/\\.?\\s*)?(\\d+(?:[.,]\\d{1,2})|(?<=s/\\s?)\\d+)$", RegexOption.IGNORE_CASE).find(raw.trim())
                ?: return ListItem(raw.trim())
            return ListItem(match.groupValues[1].replace(Regex("\\s+s/\\.?$", RegexOption.IGNORE_CASE), "").trim(), price = match.groupValues[2].replace(',', '.').toDoubleOrNull())
        }
    }
}

internal fun money(value: Double): String = "%,.2f".format(Locale.US, value)

@Composable
fun ChecklistsScreen() {
    val context = LocalContext.current
    val store = remember(context) { Checklist.store(context) }
    val loaded = remember(store) { runCatching { store.load() } }
    var lists by remember { mutableStateOf(loaded.getOrDefault(emptyList())) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var naming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Checklist?>(null) }
    fun save(next: List<Checklist>) {
        lists = next
        runCatching { store.save(next) }.onFailure { context.say("No se pudo guardar la lista") }
    }
    fun update(list: Checklist) = save(lists.map { if (it.id == list.id) list else it })
    val open = lists.firstOrNull { it.id == openId }
    BackHandler(open != null) { openId = null }
    if (loaded.isFailure) ToolColumn { Note("No se pudieron leer tus listas. No se modificará el archivo guardado.", warning = true) }
    else if (open != null) OpenList(open, ::update) { deleting = open }
    else ToolColumn {
        MainButton("Nueva lista", Modifier.fillMaxWidth(), Ph.plus) { naming = true }
        if (lists.isEmpty()) EmptyState(Ph.listChecks, "Compras, pendientes o viajes", "Marca lo que ya está y suma los precios.")
        lists.forEach { list ->
            Panel(onClick = { openId = list.id }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val done = if (list.items.isEmpty()) 0f else 1f - list.left.toFloat() / list.items.size
                    Ring(done, Modifier.size(48.dp), 5.dp) { if (list.items.isNotEmpty() && list.left == 0) Ico(Ph.check, size = 20.dp, tint = MaterialTheme.colorScheme.primary) else Text("${list.left}") }
                    Column(Modifier.weight(1f)) {
                        Text(list.name, style = MaterialTheme.typography.titleMedium)
                        Text(when { list.items.isEmpty() -> "Vacía"; list.left == 0 -> "Todo listo"; list.left == 1 -> "Falta 1"; else -> "Faltan ${list.left}" } +
                            if (list.total > 0) " · S/ ${money(list.total)}" else "", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Ico(Ph.caretRight, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (naming) {
        var name by remember { mutableStateOf("") }
        fun create(text: String) {
            val list = Checklist(UUID.randomUUID().toString(), text.trim(), emptyList())
            save(listOf(list) + lists); openId = list.id; naming = false
        }
        AlertDialog({ naming = false }, { TextButton({ create(name) }, enabled = name.isNotBlank()) { Text("Crear") } },
            dismissButton = { TextButton({ naming = false }) { Text("Cancelar") } }, title = { Text("Nueva lista") }, text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Field(name, { name = it.take(50) }, "Nombre")
                    Picker(listOf("Mercado", "Pendientes", "Viaje"), "", label = { it }) { create(it) }
                }
            })
    }
    deleting?.let { list ->
        AlertDialog({ deleting = null }, {
            TextButton({ openId = null; save(lists.filterNot { it.id == list.id }); deleting = null }) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
        }, dismissButton = { TextButton({ deleting = null }) { Text("Cancelar") } }, title = { Text("¿Borrar «${list.name}»?") })
    }
}

@Composable
private fun OpenList(list: Checklist, update: (Checklist) -> Unit, delete: () -> Unit) {
    val context = LocalContext.current
    var text by rememberSaveable(list.id) { mutableStateOf("") }
    fun add() {
        if (text.isBlank()) return
        update(list.copy(items = list.items + Checklist.parse(text)))
        text = ""
    }
    ToolColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(list.name, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            IconAction(Ph.shareNetwork, "Compartir", enabled = list.items.isNotEmpty()) { context.shareText(list.asText()) }
            IconAction(Ph.trash, "Borrar lista", onClick = delete)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val scheme = MaterialTheme.colorScheme
            TextField(text, { text = it.take(120) }, Modifier.weight(1f), placeholder = { Text("Leche 4.50") }, label = { Text("Agregar") }, singleLine = true,
                shape = RoundedCornerShape(18.dp), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { add() },
                colors = TextFieldDefaults.colors(focusedContainerColor = scheme.surfaceContainerHigh, unfocusedContainerColor = scheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
            RoundAction(Ph.plus, "Agregar a la lista", size = 54.dp, enabled = text.isNotBlank()) { add() }
        }
        if (list.items.isEmpty()) EmptyState(Ph.listChecks, "Lista vacía", "Escribe algo arriba. Si agregas el precio al final, se suma solo.")
        if (list.items.isNotEmpty()) Panel(padding = 6.dp, spacing = 0.dp) {
            list.items.withIndex().sortedBy { it.value.done }.forEach { (index, item) ->
                fun toggle() = update(list.copy(items = list.items.mapIndexed { i, old -> if (i == index) old.copy(done = !old.done) else old }))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { toggle() }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(item.done, { toggle() }, Modifier.semantics { contentDescription = item.text })
                    Text(item.text, Modifier.weight(1f), textDecoration = if (item.done) TextDecoration.LineThrough else null,
                        color = if (item.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    item.price?.let { Text("S/ ${money(it)}", fontFamily = Digits) }
                    IconAction(Ph.x, "Quitar ${item.text}", tint = MaterialTheme.colorScheme.onSurfaceVariant) {
                        update(list.copy(items = list.items.filterIndexed { i, _ -> i != index }))
                    }
                }
            }
        }
        if (list.total > 0) Panel(color = MaterialTheme.colorScheme.primaryContainer) {
            val ink = MaterialTheme.colorScheme.onPrimaryContainer
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column {
                    Text("Total", color = ink)
                    Text("En el carrito: S/ ${money(list.items.filter { it.done }.sumOf { it.price ?: 0.0 })}", color = ink, style = MaterialTheme.typography.bodySmall)
                }
                Readout("S/ ${money(list.total)}", size = 28.sp, color = ink)
            }
        }
        if (list.items.any { it.done }) SoftButton("Quitar lo marcado", Modifier.fillMaxWidth(), Ph.trash) { update(list.copy(items = list.items.filterNot { it.done })) }
    }
}

