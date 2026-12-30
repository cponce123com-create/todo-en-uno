package pe.todoenuno.readers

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
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.layout.ContentScale
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object ConstitutionSource {
    const val OFFICIAL = "https://www3.congreso.gob.pe/biblioteca/constituciones-peru/"
}

/**
 * Copia un documento elegido a [target] y solo reemplaza el anterior si [verify] lo acepta.
 * Un archivo dañado nunca borra el que ya funcionaba.
 */
internal fun <T> importDocument(context: Context, uri: Uri, target: File, verify: (File) -> T): T {
    target.parentFile?.mkdirs()
    val temp = File(target.parentFile, target.name + ".tmp")
    val backup = File(target.parentFile, target.name + ".anterior")
    try {
        checkNotNull(context.contentResolver.openInputStream(uri)) { "No se pudo abrir el archivo" }.use { input ->
            temp.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 30L * 1024 * 1024) { "El archivo supera los 30 MB" }
                    output.write(buffer, 0, count)
                }
            }
        }
        val result = verify(temp)
        backup.delete()
        if (target.exists()) check(target.renameTo(backup)) { "No se pudo respaldar el archivo anterior" }
        if (!temp.renameTo(target)) {
            if (backup.exists()) backup.renameTo(target)
            error("No se pudo guardar el archivo")
        }
        backup.delete()
        return result
    } finally { temp.delete() }
}

/** Lector de texto con búsqueda, capítulos y tamaño de letra. */
@Composable
internal fun ColumnScope.EpubReader(book: EpubBook, prefsName: String, chapterKey: String) {
    val context = LocalContext.current
    val prefs = remember(prefsName) { context.getSharedPreferences(prefsName, Context.MODE_PRIVATE) }
    var chapter by remember(book) { mutableIntStateOf(prefs.getInt(chapterKey, 0).coerceIn(0, book.chapters.lastIndex)) }
    var font by remember { mutableFloatStateOf(prefs.getFloat("epubFont", 18f).coerceIn(14f, 34f)) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    fun go(index: Int) { chapter = index.coerceIn(0, book.chapters.lastIndex); prefs.edit().putInt(chapterKey, chapter).apply() }
    LaunchedEffect(chapter) { list.scrollToItem(0) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(book.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        IconAction(Ph.magnifyingGlass, "Buscar en el texto") { searching = !searching; query = "" }
        FontControl(font) { font = it; prefs.edit().putFloat("epubFont", it).apply() }
    }
    if (searching) {
        Field(query, { query = it.take(80) }, "Buscar", leading = Ph.magnifyingGlass)
        val hits = remember(book, query) {
            if (query.trim().length < 2) emptyList() else book.chapters.indices.filter { book.chapters[it].text.contains(query.trim(), ignoreCase = true) }
        }
        if (query.trim().length >= 2) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (hits.isEmpty()) "Sin coincidencias" else "En ${hits.size} secciones", Modifier.weight(1f))
            IconAction(Ph.caretLeft, "Coincidencia anterior", enabled = hits.isNotEmpty()) { go(hits.lastOrNull { it < chapter } ?: hits.last()) }
            IconAction(Ph.caretRight, "Coincidencia siguiente", enabled = hits.isNotEmpty()) { go(hits.firstOrNull { it > chapter } ?: hits.first()) }
        }
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, PaddingValues(vertical = 10.dp)) {
        val paragraphs = book.chapters[chapter].text.split(Regex("\\n+")).filter { it.isNotBlank() }
        items(paragraphs.size) { Text(paragraphs[it], Modifier.padding(bottom = 12.dp), fontSize = font.sp, lineHeight = (font * 1.5f).sp) }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconAction(Ph.caretLeft, "Sección anterior", filled = true, enabled = chapter > 0) { go(chapter - 1) }
        Text("${chapter + 1} de ${book.chapters.size}", Modifier.weight(1f), textAlign = TextAlign.Center)
        IconAction(Ph.caretRight, "Sección siguiente", filled = true, enabled = chapter < book.chapters.lastIndex) { go(chapter + 1) }
    }
}

@Composable
private fun ReaderColumn(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp).padding(bottom = 12.dp), Arrangement.spacedBy(10.dp), content = content)

private val epubTypes = arrayOf("application/epub+zip", "application/octet-stream")

@Composable
fun RecipeEpubScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val file = remember(context) { File(context.filesDir, "recipes/my_recipes.epub") }
    var book by remember { mutableStateOf<EpubBook?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(file.exists()) }
    LaunchedEffect(Unit) {
        if (file.exists()) book = withContext(Dispatchers.IO) { runCatching { SimpleEpubReader.parse(file) } }
            .onFailure { error = "No se pudo abrir el libro guardado." }.getOrNull()
        busy = false
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true; error = null
            try {
                book = withContext(Dispatchers.IO) { importDocument(context, uri, file, SimpleEpubReader::parse) }
                context.getSharedPreferences("epub_recipe_position", Context.MODE_PRIVATE).edit().putInt("chapter", 0).apply()
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = "No se pudo importar: ${failure.message}"
            } finally { busy = false }
        }
    }
    val open = book
    ReaderColumn {
        error?.let { Note(it, warning = true) }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (open == null) {
            if (!busy) EmptyState(Ph.cookingPot, "Tu recetario, sin Internet", "Importa un libro de recetas en formato EPUB, sin protección DRM.")
            MainButton("Importar libro", Modifier.fillMaxWidth(), Ph.uploadSimple, enabled = !busy) { pick.launch(epubTypes) }
        } else {
            EpubReader(open, "epub_recipe_position", "chapter")
            TextButton({ pick.launch(epubTypes) }, Modifier.align(Alignment.CenterHorizontally), enabled = !busy) { Text("Cambiar libro") }
        }
    }
}

@Composable
fun ConstitutionScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences("constitution_reader", 0) }
    val pdf = remember(context) { File(context.filesDir, "legal/constitucion-peru.pdf") }
    val epub = remember(context) { File(context.filesDir, "legal/constitucion-peru.epub") }
    var book by remember { mutableStateOf<EpubBook?>(null) }
    var hasPdf by remember { mutableStateOf(pdf.exists()) }
    var asBook by remember { mutableStateOf(prefs.getBoolean("epubMode", false)) }
    var version by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (epub.exists()) book = withContext(Dispatchers.IO) { runCatching { SimpleEpubReader.parse(epub) }.getOrNull() } }
    fun choose(value: Boolean) { asBook = value; prefs.edit().putBoolean("epubMode", value).apply() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true; error = null
            try {
                withContext(Dispatchers.IO) {
                    val head = context.contentResolver.openInputStream(uri)?.use { input -> ByteArray(4).also { input.read(it) } } ?: ByteArray(4)
                    if (String(head, Charsets.ISO_8859_1) == "%PDF") {
                        importDocument(context, uri, pdf) { file ->
                            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { require(it.pageCount > 0) } }
                        }
                        null
                    } else importDocument(context, uri, epub, SimpleEpubReader::parse)
                }.let { parsed ->
                    if (parsed == null) { hasPdf = true; prefs.edit().putInt("page", 0).apply(); choose(false); version++ }
                    else { prefs.edit().putInt("epubChapter", 0).apply(); book = parsed; choose(true) }
                }
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = "No se pudo importar: ${failure.message}"
            } finally { busy = false }
        }
    }
    val types = arrayOf("application/pdf") + epubTypes
    val open = book
    ReaderColumn {
        error?.let { Note(it, warning = true) }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (open == null && !hasPdf) {
            EmptyState(Ph.scroll, "Lleva la Constitución contigo", "Descarga la edición oficial del Congreso e impórtala una vez. Después la lees sin Internet.")
            MainButton("1. Descargar del Congreso", Modifier.fillMaxWidth(), Ph.globeHemisphereWest) { context.openUrl(ConstitutionSource.OFFICIAL) }
            SoftButton("2. Importar PDF o EPUB", Modifier.fillMaxWidth(), Ph.uploadSimple, enabled = !busy) { pick.launch(types) }
        } else {
            if (open != null && hasPdf) Picker(listOf(false, true), asBook, label = { if (it) "Texto" else "PDF" }) { choose(it) }
            if (open != null && (asBook || !hasPdf)) EpubReader(open, "constitution_reader", "epubChapter")
            else PdfPages(pdf, version, prefs.getInt("page", 0)) { prefs.edit().putInt("page", it).apply() }
            TextButton({ pick.launch(types) }, Modifier.align(Alignment.CenterHorizontally), enabled = !busy) { Text("Importar otra edición") }
        }
    }
}

@Composable
private fun ColumnScope.PdfPages(file: File, version: Int, start: Int, onPage: (Int) -> Unit) {
    var page by remember(version) { mutableIntStateOf(start) }
    var pages by remember { mutableIntStateOf(0) }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var jump by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(page, version) {
        withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        renderer.openPage(page.coerceIn(0, renderer.pageCount - 1)).use { sheet ->
                            val scale = minOf(1600f / sheet.width, 2300f / sheet.height, 3f)
                            val bitmap = Bitmap.createBitmap((sheet.width * scale).toInt(), (sheet.height * scale).toInt(), Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            sheet.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            renderer.pageCount to bitmap
                        }
                    }
                }
            }
        }.onSuccess { (count, bitmap) -> pages = count; image = bitmap; failed = false }.onFailure { failed = true }
    }
    fun go(index: Int) { page = index.coerceIn(0, (pages - 1).coerceAtLeast(0)); onPage(page) }
    if (failed) Note("No se pudo mostrar esta página.", warning = true)
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White)) {
        val width = maxWidth * zoom
        Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).verticalScroll(rememberScrollState())) {
            image?.let { Image(it.asImageBitmap(), "Página ${page + 1}", Modifier.width(width), contentScale = ContentScale.FillWidth) }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconAction(Ph.caretLeft, "Página anterior", filled = true, enabled = page > 0) { go(page - 1) }
        TextButton({ jump = "" }, Modifier.weight(1f)) { Text("Página ${page + 1} de $pages") }
        IconAction(Ph.minus, "Alejar", enabled = zoom > 1f) { zoom = (zoom - .5f).coerceAtLeast(1f) }
        IconAction(Ph.plus, "Acercar", enabled = zoom < 3f) { zoom = (zoom + .5f).coerceAtMost(3f) }
        IconAction(Ph.caretRight, "Página siguiente", filled = true, enabled = page + 1 < pages) { go(page + 1) }
    }
    jump?.let { text ->
        AlertDialog({ jump = null }, { TextButton({ text.toIntOrNull()?.let { go(it - 1) }; jump = null }) { Text("Ir") } },
            dismissButton = { TextButton({ jump = null }) { Text("Cancelar") } }, title = { Text("Ir a la página") },
            text = { Field(text, { jump = it.filter(Char::isDigit).take(4) }, "Entre 1 y $pages", keyboard = KeyboardType.Number) })
    }
}
