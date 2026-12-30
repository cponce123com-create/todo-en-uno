package pe.todoenuno.personal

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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val noteTones = listOf("", Tone.AMBER.name, Tone.GREEN.name, Tone.CYAN.name, Tone.PINK.name, Tone.VIOLET.name)

@Composable
private fun noteColor(tone: String): Color = Tone.entries.firstOrNull { it.name == tone }
    ?.let { lerp(MaterialTheme.colorScheme.surfaceContainer, it.from, if (LocalDark.current) .22f else .26f) }
    ?: MaterialTheme.colorScheme.surfaceContainer

@Composable
fun QuickNotesScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { NoteStore(context.applicationContext) }
    var notes by remember { mutableStateOf<List<QuickNote>>(emptyList()) }
    var ready by remember { mutableStateOf(false) }
    var broken by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf("") }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var pinned by rememberSaveable { mutableStateOf(false) }
    var tone by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf<QuickNote?>(null) }
    LaunchedEffect(store) {
        try { notes = withContext(Dispatchers.IO) { store.load() }; ready = true } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            broken = true
        }
    }
    fun persist(next: List<QuickNote>) {
        val before = notes
        notes = next
        scope.launch {
            try { withContext(Dispatchers.IO) { store.save(next) }; error = null } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                if (notes === next) notes = before
                error = "No se pudo guardar: ${failure.message}"
            }
        }
    }
    /** Lista con la nota abierta ya incorporada, o nulo si no hay nada que guardar. */
    fun edited(): List<QuickNote>? {
        val id = openId ?: return null
        if (!ready) return null
        val old = notes.firstOrNull { it.id == id }
        if (title.isBlank() && body.isBlank()) return if (old != null) notes - old else null
        if (old != null && old.title == title.trim() && old.text == body && old.pinned == pinned && old.tone == tone) return null
        val note = QuickNote(id, title.trim(), body, System.currentTimeMillis(), pinned, tone)
        return (notes.filterNot { it.id == id } + note).sortedByDescending { it.updated }
    }
    fun save() { edited()?.let(::persist) }
    fun open(note: QuickNote?) {
        title = note?.title.orEmpty(); body = note?.text.orEmpty(); pinned = note?.pinned ?: false; tone = note?.tone.orEmpty()
        openId = note?.id ?: UUID.randomUUID().toString()
    }
    // Se guarda sola al volver, al cambiar de app o al apagar la pantalla.
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(::save)
    val pending by rememberUpdatedState(::edited)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) latest() }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            // La pantalla ya se va: aquí se guarda sin esperar a una corrutina que quedaría cancelada.
            pending()?.let { next -> runCatching { store.save(next) } }
        }
    }
    BackHandler(openId != null) { save(); openId = null }

    if (openId != null) {
        Column(Modifier.fillMaxSize().background(noteColor(tone)).imePadding().padding(horizontal = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ save(); openId = null }) { Ico(Ph.check, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(6.dp)); Text("Listo") }
                Spacer(Modifier.weight(1f))
                IconAction(Ph.pushPin, if (pinned) "Quitar de arriba" else "Fijar arriba",
                    tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) { pinned = !pinned }
                IconAction(Ph.shareNetwork, "Compartir", enabled = title.isNotBlank() || body.isNotBlank()) {
                    context.shareText(listOf(title, body).filter { it.isNotBlank() }.joinToString("\n\n"))
                }
                IconAction(Ph.trash, "Borrar nota") {
                    val saved = notes.firstOrNull { it.id == openId }
                    if (saved == null) openId = null else deleting = saved
                }
            }
            Row(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(10.dp)) {
                noteTones.forEach { option ->
                    Box(Modifier.size(34.dp).clip(CircleShape).background(noteColor(option))
                        .border(if (option == tone) 3.dp else 1.dp, if (option == tone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable(onClickLabel = "Cambiar color") { tone = option })
                }
            }
            val clear = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent)
            TextField(title, { title = it.take(100) }, Modifier.fillMaxWidth(), placeholder = { Text("Título", style = MaterialTheme.typography.headlineSmall) },
                textStyle = MaterialTheme.typography.headlineSmall, singleLine = true, colors = clear)
            TextField(body, { body = it.take(20000) }, Modifier.fillMaxWidth().weight(1f), placeholder = { Text("Escribe aquí…") },
                textStyle = MaterialTheme.typography.bodyLarge, colors = clear)
        }
    } else ToolColumn {
        if (broken) Note("No se pudieron leer tus notas. No se modificará el archivo guardado.", warning = true)
        error?.let { Note(it, warning = true) }
        if (ready) MainButton("Nueva nota", Modifier.fillMaxWidth(), Ph.plus) {
            if (notes.size >= 300) error = "Llegaste a 300 notas. Borra alguna para crear otra." else open(null)
        }
        if (notes.size > 4) Field(filter, { filter = it.take(80) }, "Buscar en tus notas", leading = Ph.magnifyingGlass)
        val shown = notes.filter { filter.isBlank() || it.title.contains(filter.trim(), true) || it.text.contains(filter.trim(), true) }
            .sortedWith(compareByDescending<QuickNote> { it.pinned }.thenByDescending { it.updated })
        if (ready && notes.isEmpty()) EmptyState(Ph.notePencil, "Apunta lo que no quieras olvidar", "Se guardan solas y solo en este teléfono.")
        else if (ready && shown.isEmpty()) EmptyState(Ph.magnifyingGlass, "Ninguna nota coincide")
        shown.forEach { note ->
            Panel(onClick = { open(note) }, color = noteColor(note.tone), spacing = 4.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(note.title.ifBlank { note.text.lineSequence().first { it.isNotBlank() }.trim() }, Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (note.pinned) Ico(Ph.pushPin, size = 18.dp, tint = MaterialTheme.colorScheme.primary, description = "Fijada")
                }
                if (note.title.isNotBlank() && note.text.isNotBlank()) Text(note.text.trim(), maxLines = 3, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("es-PE")).format(Date(note.updated)),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    deleting?.let { note ->
        AlertDialog({ deleting = null }, {
            TextButton({ persist(notes.filterNot { it.id == note.id }); deleting = null; openId = null }) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
        }, dismissButton = { TextButton({ deleting = null }) { Text("Cancelar") } }, title = { Text("¿Borrar esta nota?") },
            text = { Text("No se puede deshacer.") })
    }
}
