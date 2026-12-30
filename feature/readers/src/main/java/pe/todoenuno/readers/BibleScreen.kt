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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private data class Hit(val book: Int, val chapter: Int, val verse: ScriptureVerse)

private fun fold(text: String) = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

/** Control de tamaño de letra compartido por los lectores. */
@Composable
internal fun FontControl(size: Float, onChange: (Float) -> Unit) {
    IconAction(Ph.minus, "Letra más pequeña", enabled = size > 14f) { onChange((size - 2).coerceAtLeast(14f)) }
    Ico(Ph.textT, size = 20.dp)
    IconAction(Ph.plus, "Letra más grande", enabled = size < 34f) { onChange((size + 2).coerceAtMost(34f)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BibleScreen() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("bible_progress", 0) }
    var book by rememberSaveable { mutableIntStateOf(prefs.getInt("book", 1).coerceIn(1, 66)) }
    var chapter by rememberSaveable { mutableIntStateOf(prefs.getInt("chapter", 1)) }
    var font by remember { mutableFloatStateOf(prefs.getFloat("font", 18f).coerceIn(14f, 34f)) }
    var target by remember { mutableIntStateOf(0) }
    var chapters by remember { mutableStateOf<Map<Int, List<ScriptureVerse>>>(emptyMap()) }
    var failed by remember { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(book) {
        chapters = emptyMap()
        val result = withContext(Dispatchers.IO) { runCatching { BibleLibrary.load(context, book) } }
        failed = result.isFailure
        chapters = result.getOrDefault(emptyMap())
        if (chapters.isNotEmpty() && chapter !in chapters) chapter = chapters.keys.first()
    }
    val verses = chapters[chapter].orEmpty()
    LaunchedEffect(verses, target) {
        if (verses.isNotEmpty()) { list.scrollToItem(verses.indexOfFirst { it.number == target }.coerceAtLeast(0)); }
    }
    fun go(newBook: Int, newChapter: Int, verse: Int = 0) {
        book = newBook.coerceIn(1, 66); chapter = newChapter.coerceAtLeast(1); target = verse
        prefs.edit().putInt("book", book).putInt("chapter", chapter).apply()
    }
    val last = chapters.keys.maxOrNull() ?: chapter
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            SoftButton("${BibleLibrary.books[book - 1]} $chapter", Modifier.weight(1f), Ph.caretDown) { choosing = true }
            IconAction(Ph.magnifyingGlass, "Buscar en la Biblia") { searching = true }
            FontControl(font) { font = it; prefs.edit().putFloat("font", it).apply() }
        }
        if (failed) Note("No se pudo abrir este libro.", Modifier.padding(16.dp), warning = true)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, PaddingValues(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(verses, key = { it.number }) { verse ->
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = (font * .72f).sp)) { append("${verse.number}  ") }
                    append(verse.text)
                }, Modifier.clip(RoundedCornerShape(10.dp))
                    .background(if (verse.number == target) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable(onClickLabel = "Compartir versículo") { context.shareText("«${verse.text}»\n${BibleLibrary.books[book - 1]} $chapter:${verse.number} (RV1909)") }
                    .padding(vertical = 2.dp), fontSize = font.sp, lineHeight = (font * 1.5f).sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(10.dp)) {
            SoftButton("Anterior", Modifier.weight(1f), Ph.caretLeft, enabled = chapter > 1 || book > 1) { if (chapter > 1) go(book, chapter - 1) else go(book - 1, 1) }
            SoftButton("Siguiente", Modifier.weight(1f), Ph.caretRight, enabled = chapter < last || book < 66) { if (chapter < last) go(book, chapter + 1) else go(book + 1, 1) }
        }
    }
    if (choosing) ModalBottomSheet({ choosing = false }) {
        var query by remember { mutableStateOf("") }
        var picked by remember { mutableIntStateOf(book) }
        Column(Modifier.padding(horizontal = 16.dp).imePadding(), Arrangement.spacedBy(10.dp)) {
            if (picked == book && chapters.isNotEmpty()) {
                Text("Capítulos de ${BibleLibrary.books[book - 1]}", style = MaterialTheme.typography.titleMedium)
                Picker(chapters.keys.toList(), chapter, label = { "$it" }) { go(book, it); choosing = false }
            }
            Field(query, { query = it }, "Buscar libro", leading = Ph.magnifyingGlass)
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(BibleLibrary.books.indices.filter { fold(BibleLibrary.books[it]).contains(fold(query.trim())) }) { index ->
                    Text(BibleLibrary.books[index], Modifier.fillMaxWidth().clickable { picked = index + 1; go(index + 1, 1); choosing = false }.padding(vertical = 13.dp),
                        color = if (index + 1 == book) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
    if (searching) ModalBottomSheet({ searching = false }) {
        var query by rememberSaveable { mutableStateOf("") }
        var hits by remember { mutableStateOf<List<Hit>>(emptyList()) }
        var progress by remember { mutableFloatStateOf(1f) }
        LaunchedEffect(query) {
            hits = emptyList(); progress = 1f
            val wanted = fold(query.trim())
            if (wanted.length < 3) return@LaunchedEffect
            delay(450)
            for (number in 1..66) {
                progress = number / 66f
                val found = withContext(Dispatchers.IO) {
                    try {
                        BibleLibrary.load(context, number).flatMap { (chapter, verses) ->
                            ensureActive()
                            verses.filter { fold(it.text).contains(wanted) }.map { Hit(number, chapter, it) }
                        }
                    } catch (error: Exception) { if (error is CancellationException) throw error; emptyList() }
                }
                hits = (hits + found).take(200)
                if (hits.size >= 200) break
            }
            progress = 1f
        }
        Column(Modifier.padding(horizontal = 16.dp).imePadding(), Arrangement.spacedBy(10.dp)) {
            Field(query, { query = it.take(60) }, "Palabra o frase", leading = Ph.magnifyingGlass)
            if (progress < 1f) LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
            else if (query.trim().length >= 3) Text(if (hits.size >= 200) "Primeros 200 resultados" else "${hits.size} resultados", color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.heightIn(min = 200.dp, max = 460.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(hits) { hit ->
                    Column(Modifier.fillMaxWidth().clickable { go(hit.book, hit.chapter, hit.verse.number); searching = false }.padding(vertical = 8.dp)) {
                        Text("${BibleLibrary.books[hit.book - 1]} ${hit.chapter}:${hit.verse.number}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                        Text(hit.verse.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
