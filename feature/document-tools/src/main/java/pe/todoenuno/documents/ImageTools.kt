package pe.todoenuno.documents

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
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun fileSize(bytes: Long): String = when {
    bytes >= 1_000_000 -> "%.1f MB".format(Locale.ROOT, bytes / 1e6)
    else -> "${(bytes / 1000).coerceAtLeast(1)} KB"
}

private class Small(val name: String, val before: Long, val bytes: ByteArray, val width: Int, val height: Int)

private enum class Quality(val title: String, val side: Int, val level: Int) {
    HIGH("Alta", 2560, 85), MEDIUM("Para enviar", 1600, 78), LOW("Mínima", 1024, 65)
}

/** Reduce fotos para trámites, correo o WhatsApp. No toca el original y elimina la ubicación guardada en la foto. */
@Composable
fun PhotoShrinkScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var uris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var quality by rememberSaveable { mutableStateOf(Quality.MEDIUM) }
    var results by remember { mutableStateOf<List<Small>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableIntStateOf(0) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { if (it.isNotEmpty()) uris = it }
    LaunchedEffect(uris, quality) {
        results = emptyList(); failed = 0
        if (uris.isEmpty()) return@LaunchedEffect
        busy = true
        try {
            uris.forEach { uri ->
                val small = withContext(Dispatchers.IO) {
                    runCatching {
                        var name = "foto"; var before = 0L
                        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
                            if (it.moveToFirst()) { name = it.getString(0) ?: name; before = it.getLong(1) }
                        }
                        val image = Photos.read(context, uri, quality.side)
                        // JPEG no tiene transparencia: se pone fondo blanco en vez de negro.
                        val flat = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
                        android.graphics.Canvas(flat).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(image, 0f, 0f, null) }
                        val out = ByteArrayOutputStream()
                        flat.compress(Bitmap.CompressFormat.JPEG, quality.level, out)
                        Small(name.substringBeforeLast('.') + "-reducida.jpg", before, out.toByteArray(), flat.width, flat.height).also { image.recycle(); flat.recycle() }
                    }.getOrNull()
                }
                if (small == null) failed++ else results = results + small
            }
        } finally { busy = false }
    }
    ToolColumn {
        if (uris.isEmpty()) EmptyState(Ph.fileImage, "Fotos que pesan menos", "Para subirlas a trámites o enviarlas gastando menos datos.")
        MainButton(if (uris.isEmpty()) "Elegir fotos" else "Elegir otras", Modifier.fillMaxWidth(), Ph.image) {
            pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        if (uris.isNotEmpty()) {
            Picker(Quality.entries, quality, label = { it.title }) { quality = it }
            if (busy) LinearProgressIndicator({ results.size.toFloat() / uris.size }, Modifier.fillMaxWidth())
            val before = results.sumOf { it.before }; val after = results.sumOf { it.bytes.size.toLong() }
            Panel(color = MaterialTheme.colorScheme.primaryContainer) {
                val ink = MaterialTheme.colorScheme.onPrimaryContainer
                Text("${results.size} de ${uris.size} fotos", color = ink)
                Text(if (before > 0) "${fileSize(before)}  →  ${fileSize(after)}" else fileSize(after), style = MaterialTheme.typography.headlineMedium, color = ink)
                if (before > after) Text("Pesan ${100 - after * 100 / before} % menos", color = ink)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MainButton("Guardar", Modifier.weight(1f), Ph.downloadSimple, enabled = !busy && results.isNotEmpty()) {
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) { results.count { context.saveImage(it.name, "image/jpeg", it.bytes) } }
                        context.say(if (saved == results.size) "Guardadas en tu galería" else "Usa Compartir para guardar las fotos en este teléfono")
                    }
                }
                SoftButton("Compartir", Modifier.weight(1f).height(54.dp), Ph.shareNetwork, enabled = !busy && results.isNotEmpty()) {
                    scope.launch {
                        val files = withContext(Dispatchers.IO) {
                            results.mapIndexed { i, item -> File(context.shareFolder(), "${i + 1}-" + item.name.replace(Regex("[^\\p{L}\\p{N}._-]"), "_")).apply { writeBytes(item.bytes) } }
                        }
                        context.shareFiles(files, "image/jpeg")
                    }
                }
            }
            results.forEach { Text("${it.width} × ${it.height} · ${fileSize(it.bytes.size.toLong())}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (failed > 0) Note("$failed foto(s) no se pudieron abrir.", warning = true)
            Note("Tus fotos originales no cambian. Las copias salen sin la ubicación donde se tomaron.")
        }
    }
}

/** Firma dibujada con el dedo, exportada con fondo transparente para pegarla en documentos. */
@Composable
fun SignatureScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var strokes by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
    var live by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var ink by rememberSaveable { mutableIntStateOf(0) }
    var width by rememberSaveable { mutableFloatStateOf(4f) }
    val colors = listOf(Color(0xFF101A3A), Color(0xFF1C3FAA), Color(0xFF000000))
    val density = androidx.compose.ui.platform.LocalDensity.current
    fun render(): ByteArray? {
        val points = strokes.flatten()
        if (points.isEmpty()) return null
        val pen = with(density) { width.dp.toPx() }
        val margin = pen * 3
        val left = points.minOf { it.x } - margin; val top = points.minOf { it.y } - margin
        val w = points.maxOf { it.x } + margin - left; val h = points.maxOf { it.y } + margin - top
        val scale = (1600f / max(w, h)).coerceIn(1f, 3f)
        val image = Bitmap.createBitmap((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(image)
        canvas.scale(scale, scale); canvas.translate(-left, -top)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = colors[ink].toArgb(); style = android.graphics.Paint.Style.STROKE; strokeWidth = pen
            strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND
        }
        strokes.forEach { canvas.drawPath(curve(it).asAndroidPath(), paint) }
        return ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray().also { image.recycle() }
    }
    fun share(bytes: ByteArray) = scope.launch {
        val file = File(context.shareFolder(), "firma.png")
        withContext(Dispatchers.IO) { file.writeBytes(bytes) }
        context.shareFile(file, "image/png")
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp), Arrangement.spacedBy(14.dp)) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(26.dp)).background(Color.White)) {
            if (strokes.isEmpty() && live.isEmpty()) Text("Firma aquí con el dedo", Modifier.align(Alignment.Center), color = Color(0xFF7D88AE), style = MaterialTheme.typography.titleLarge)
            Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    live = listOf(down.position)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (change.positionChange() != Offset.Zero) { live = live + change.position; change.consume() }
                    }
                    strokes = strokes + listOf(live)
                    live = emptyList()
                }
            }) {
                drawLine(Color(0xFFD5DBEC), Offset(size.width * .08f, size.height * .72f), Offset(size.width * .92f, size.height * .72f), 2f)
                (strokes + listOf(live)).filter { it.isNotEmpty() }.forEach {
                    drawPath(curve(it), colors[ink], style = Stroke(width.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            colors.forEachIndexed { index, color ->
                Box(Modifier.size(38.dp).clip(CircleShape).background(color)
                    .border(3.dp, if (index == ink) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape).clickable(onClickLabel = "Elegir tinta") { ink = index })
            }
            Slider(width, { width = it }, Modifier.weight(1f), valueRange = 2f..10f)
            IconAction(Ph.arrowUUpLeft, "Deshacer trazo", filled = true, enabled = strokes.isNotEmpty()) { strokes = strokes.dropLast(1) }
            IconAction(Ph.trash, "Borrar todo", filled = true, enabled = strokes.isNotEmpty()) { strokes = emptyList() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MainButton("Guardar", Modifier.weight(1f), Ph.downloadSimple, enabled = strokes.isNotEmpty()) {
                render()?.let { if (context.saveImage("Firma-${System.currentTimeMillis()}.png", "image/png", it)) context.say("Guardada en tu galería") else share(it) }
            }
            SoftButton("Compartir", Modifier.weight(1f).height(54.dp), Ph.shareNetwork, enabled = strokes.isNotEmpty()) { render()?.let { share(it) } }
        }
        Note("Es una imagen con fondo transparente. No es una firma digital con validez de RENIEC.")
    }
}

/** Une los puntos con curvas para que el trazo no se vea quebrado. */
private fun curve(points: List<Offset>): Path = Path().apply {
    val first = points.first()
    moveTo(first.x, first.y)
    if (points.size == 1) { lineTo(first.x + .1f, first.y); return@apply }
    for (i in 1 until points.size) {
        val a = points[i - 1]; val b = points[i]
        quadraticTo(a.x, a.y, (a.x + b.x) / 2, (a.y + b.y) / 2)
    }
    lineTo(points.last().x, points.last().y)
}
