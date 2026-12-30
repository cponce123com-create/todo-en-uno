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
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ColorMatrix as NativeColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix as NativeMatrix
import android.graphics.Paint as NativePaint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ScanLook(val title: String) { DOCUMENT("Documento"), COLOR("Color"), GRAY("Grises") }

/** Esquinas en proporción 0–1: superior izquierda, superior derecha, inferior derecha, inferior izquierda. */
data class Quad(val points: List<Pair<Float, Float>>) {
    /** Verdadero si el contorno es convexo y con área suficiente; si no, la corrección saldría deformada. */
    fun usable(): Boolean {
        val turns = points.indices.map { i ->
            val a = points[i]; val b = points[(i + 1) % 4]; val c = points[(i + 2) % 4]
            (b.first - a.first) * (c.second - b.second) - (b.second - a.second) * (c.first - b.first)
        }
        return turns.all { it > .002f }
    }
    companion object {
        val START = Quad(listOf(.08f to .08f, .92f to .08f, .92f to .92f, .08f to .92f))
    }
}

object DocumentScan {
    /** Recorta por las cuatro esquinas y corrige la perspectiva, como si se hubiera tomado de frente. */
    fun flatten(source: Bitmap, quad: Quad, look: ScanLook): Bitmap {
        val p = quad.points.map { (x, y) -> x * source.width to y * source.height }
        fun gap(a: Int, b: Int) = hypot(p[a].first - p[b].first, p[a].second - p[b].second)
        val width = maxOf(gap(0, 1), gap(3, 2)).roundToInt().coerceIn(50, 2400)
        val height = maxOf(gap(0, 3), gap(1, 2)).roundToInt().coerceIn(50, 3200)
        val matrix = NativeMatrix()
        check(matrix.setPolyToPoly(p.flatMap { listOf(it.first, it.second) }.toFloatArray(), 0,
            floatArrayOf(0f, 0f, width.toFloat(), 0f, width.toFloat(), height.toFloat(), 0f, height.toFloat()), 0, 4)) { "Ajusta mejor las esquinas" }
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(result)
        canvas.drawColor(android.graphics.Color.WHITE)
        val paint = NativePaint(NativePaint.ANTI_ALIAS_FLAG or NativePaint.FILTER_BITMAP_FLAG)
        if (look == ScanLook.GRAY) paint.colorFilter = ColorMatrixColorFilter(NativeColorMatrix().apply { setSaturation(0f) })
        canvas.drawBitmap(source, matrix, paint)
        if (look == ScanLook.DOCUMENT) whiten(result)
        return result
    }

    /**
     * Blanquea el papel aunque tenga sombras: compara cada punto con el brillo del papel a su alrededor,
     * estimado sobre una rejilla.
     */
    private fun whiten(image: Bitmap) {
        val w = image.width; val h = image.height
        val pixels = IntArray(w * h)
        image.getPixels(pixels, 0, w, 0, 0, w, h)
        val cell = maxOf(24, maxOf(w, h) / 40)
        val columns = (w + cell - 1) / cell; val rows = (h + cell - 1) / cell
        val paper = FloatArray(columns * rows)
        for (r in 0 until rows) for (c in 0 until columns) {
            val histogram = IntArray(256); var count = 0
            for (y in r * cell until min(h, (r + 1) * cell) step 2) for (x in c * cell until min(w, (c + 1) * cell) step 2) {
                histogram[light(pixels[y * w + x])]++; count++
            }
            var left = count / 10; var level = 255
            while (level > 0 && left >= histogram[level]) { left -= histogram[level]; level-- }
            paper[r * columns + c] = level.toFloat()
        }
        // Una celda llena de tinta no debe pasar por papel oscuro: hereda de sus vecinas más claras.
        val smooth = FloatArray(paper.size) { i ->
            val r = i / columns; val c = i % columns
            var best = 0f
            for (dr in -1..1) for (dc in -1..1) if (r + dr in 0 until rows && c + dc in 0 until columns)
                best = maxOf(best, paper[(r + dr) * columns + c + dc])
            maxOf(best, 60f)
        }
        for (y in 0 until h) {
            val fy = (y.toFloat() / cell - .5f).coerceIn(0f, rows - 1f); val r0 = fy.toInt(); val r1 = min(rows - 1, r0 + 1); val ty = fy - r0
            for (x in 0 until w) {
                val fx = (x.toFloat() / cell - .5f).coerceIn(0f, columns - 1f); val c0 = fx.toInt(); val c1 = min(columns - 1, c0 + 1); val tx = fx - c0
                val top = smooth[r0 * columns + c0] * (1 - tx) + smooth[r0 * columns + c1] * tx
                val bottom = smooth[r1 * columns + c0] * (1 - tx) + smooth[r1 * columns + c1] * tx
                val base = top * (1 - ty) + bottom * ty
                val color = pixels[y * w + x]
                fun fix(channel: Int) = (((channel / base) - .28f) / .60f * 255f).coerceIn(0f, 255f).toInt()
                pixels[y * w + x] = (0xFF shl 24) or (fix((color shr 16) and 255) shl 16) or (fix((color shr 8) and 255) shl 8) or fix(color and 255)
            }
        }
        image.setPixels(pixels, 0, w, 0, 0, w, h)
    }
    private fun light(color: Int) = (((color shr 16) and 255) * 77 + ((color shr 8) and 255) * 150 + (color and 255) * 29) shr 8

    fun writePdf(pages: List<File>, out: OutputStream) {
        val pdf = PdfDocument()
        try {
            pages.forEachIndexed { index, file ->
                val image = checkNotNull(android.graphics.BitmapFactory.decodeFile(file.path)) { "Falta una página" }
                // A4 en la orientación que mejor le quede a la página.
                val (w, h) = if (image.width > image.height) 842 to 595 else 595 to 842
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(w, h, index + 1).create())
                val scale = min((w - 24f) / image.width, (h - 24f) / image.height)
                val left = (w - image.width * scale) / 2; val top = (h - image.height * scale) / 2
                page.canvas.drawBitmap(image, null, android.graphics.RectF(left, top, left + image.width * scale, top + image.height * scale),
                    NativePaint(NativePaint.FILTER_BITMAP_FLAG))
                pdf.finishPage(page)
                image.recycle()
            }
            pdf.writeTo(out)
        } finally { pdf.close() }
    }
}

@Composable
fun DocumentScannerScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folder = remember(context) { File(context.cacheDir, "escaner").apply { mkdirs() } }
    var pages by remember { mutableStateOf(folder.listFiles().orEmpty().filter { it.name.startsWith("pagina") }.sortedBy { it.name }) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var quad by remember { mutableStateOf(Quad.START) }
    var look by rememberSaveable { mutableStateOf(ScanLook.DOCUMENT) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var shotPath by rememberSaveable { mutableStateOf<String?>(null) }
    fun work(block: suspend () -> Unit) {
        busy = true; error = null
        scope.launch {
            try { block() } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = failure.message ?: "Algo salió mal"
            } catch (_: OutOfMemoryError) { error = "La foto es demasiado grande para este teléfono" } finally { busy = false }
        }
    }
    fun load(uri: Uri) = work {
        photo = withContext(Dispatchers.IO) { Photos.read(context, uri, 2400) }
        quad = Quad.START
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::load) }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        shotPath?.let { if (ok) load(Uri.fromFile(File(it))) }
    }
    fun shoot() {
        val file = File(context.shareFolder(), "toma.jpg").apply { delete() }
        shotPath = file.path
        runCatching { take.launch(FileProvider.getUriForFile(context, "${context.packageName}.compartir", file)) }
            .onFailure { error = "No se encontró una aplicación de cámara" }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) shoot() else error = "Sin permiso de cámara puedes elegir una foto de tu galería."
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) work {
            withContext(Dispatchers.IO) { checkNotNull(context.contentResolver.openOutputStream(uri)).use { DocumentScan.writePdf(pages, it) } }
            context.say("PDF guardado")
        }
    }
    val source = photo
    BackHandler(source != null) { photo = null }
    if (source != null) Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        Text("Lleva cada punto a una esquina de la hoja", style = MaterialTheme.typography.titleMedium)
        CornerEditor(source, quad, Modifier.fillMaxWidth().weight(1f)) { quad = it }
        Picker(ScanLook.entries, look, centered = true, label = { it.title }) { look = it }
        if (!quad.usable()) Note("Las esquinas se cruzan. Sepáralas para continuar.", warning = true)
        error?.let { Note(it, warning = true) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton("Cancelar", Modifier.weight(1f).height(54.dp)) { photo = null }
            MainButton(if (busy) "Procesando…" else "Agregar", Modifier.weight(1f), Ph.check, enabled = !busy && quad.usable()) {
                work {
                    val file = File(folder, "pagina_${System.currentTimeMillis()}.jpg")
                    withContext(Dispatchers.Default) {
                        val flat = DocumentScan.flatten(source, quad, look)
                        file.outputStream().use { flat.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                        flat.recycle()
                    }
                    pages = pages + file
                    photo = null
                }
            }
        }
    } else ToolColumn {
        if (pages.isEmpty()) EmptyState(Ph.files, "Escanea recibos, contratos o tareas", "Endereza la hoja, limpia las sombras y crea un PDF.")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MainButton(if (pages.isEmpty()) "Tomar foto" else "Otra página", Modifier.weight(1f), Ph.camera, enabled = !busy) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) shoot()
                else camera.launch(Manifest.permission.CAMERA)
            }
            SoftButton("Galería", Modifier.weight(1f).height(54.dp), Ph.image, enabled = !busy) {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Note(it, warning = true) }
        pages.forEachIndexed { index, file ->
            Panel(padding = 10.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val thumb by produceState<Bitmap?>(null, file) {
                        value = withContext(Dispatchers.IO) { runCatching { Photos.read(context, Uri.fromFile(file), 260) }.getOrNull() }
                    }
                    Box(Modifier.size(64.dp, 84.dp).clip(RoundedCornerShape(10.dp)).background(Color.White)) {
                        thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    }
                    Text("Página ${index + 1}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    IconAction(Ph.arrowUp, "Subir página ${index + 1}", enabled = index > 0) {
                        pages = pages.toMutableList().apply { add(index - 1, removeAt(index)) }
                    }
                    IconAction(Ph.trash, "Borrar página ${index + 1}") { file.delete(); pages = pages - file }
                }
            }
        }
        if (pages.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MainButton("Guardar PDF", Modifier.weight(1f), Ph.filePdf, enabled = !busy) { save.launch("Documento.pdf") }
                SoftButton("Compartir", Modifier.weight(1f).height(54.dp), Ph.shareNetwork, enabled = !busy) {
                    work {
                        val file = File(context.shareFolder(), "Documento.pdf")
                        withContext(Dispatchers.IO) { file.outputStream().use { DocumentScan.writePdf(pages, it) } }
                        context.shareFile(file, "application/pdf")
                    }
                }
            }
            TextButton({ pages.forEach { it.delete() }; pages = emptyList() }) { Text("Empezar otro documento") }
        }
    }
}

@Composable
private fun CornerEditor(image: Bitmap, quad: Quad, modifier: Modifier, onChange: (Quad) -> Unit) {
    val current by rememberUpdatedState(quad)
    val change by rememberUpdatedState(onChange)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val ratio = image.width.toFloat() / image.height
        val wide = maxWidth / maxHeight > ratio
        val shape = if (wide) Modifier.fillMaxHeight().aspectRatio(ratio, true) else Modifier.fillMaxWidth().aspectRatio(ratio)
        Box(shape) {
            Image(image.asImageBitmap(), "Foto por recortar", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            val accent = MaterialTheme.colorScheme.primary
            Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
                var held = -1
                detectDragGestures(onDragStart = { at ->
                    held = current.points.indices.minByOrNull { i ->
                        val (x, y) = current.points[i]
                        hypot(x * size.width - at.x, y * size.height - at.y)
                    } ?: -1
                }, onDragEnd = { held = -1 }) { event, drag ->
                    event.consume()
                    if (held >= 0) change(Quad(current.points.mapIndexed { i, (x, y) ->
                        if (i == held) (x + drag.x / size.width).coerceIn(0f, 1f) to (y + drag.y / size.height).coerceIn(0f, 1f) else x to y
                    }))
                }
            }) {
                val corners = quad.points.map { (x, y) -> Offset(x * size.width, y * size.height) }
                val outline = Path().apply { moveTo(corners[0].x, corners[0].y); corners.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                val shade = Path().apply { addRect(Rect(Offset.Zero, size)); addPath(outline); fillType = PathFillType.EvenOdd }
                drawPath(shade, Color.Black.copy(alpha = .45f))
                drawPath(outline, accent, style = Stroke(3.dp.toPx()))
                corners.forEach { drawCircle(Color.White, 13.dp.toPx(), it); drawCircle(accent, 9.dp.toPx(), it) }
            }
        }
    }
}
