package pe.todoenuno.camera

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
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors

/** Qué contiene un código y qué se puede hacer con él. Nada se abre sin que la persona lo toque. */
sealed interface Scanned {
    data class Link(val url: String) : Scanned
    data class Wifi(val name: String, val key: String) : Scanned
    data class Phone(val number: String) : Scanned
    data class Plain(val text: String) : Scanned

    companion object {
        fun read(raw: String): Scanned {
            val text = raw.trim()
            return when {
                Regex("^https?://\\S+$", RegexOption.IGNORE_CASE).matches(text) -> Link(text)
                text.startsWith("WIFI:", true) -> {
                    val fields = Regex("([A-Z]+):((?:\\\\.|[^;\\\\])*);").findAll(text.substring(5))
                        .associate { it.groupValues[1] to it.groupValues[2].replace(Regex("\\\\(.)"), "$1") }
                    Wifi(fields["S"].orEmpty(), fields["P"].orEmpty())
                }
                text.startsWith("tel:", true) -> Phone(text.substring(4))
                else -> Plain(text)
            }
        }
    }
}

@Composable
fun CameraToolScreen(mode: String) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var failed by remember { mutableStateOf(false) }
    var result by rememberSaveable { mutableStateOf<String?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var zoom by remember { mutableFloatStateOf(if (mode == "magnifier") .4f else 0f) }
    var torch by remember { mutableStateOf(false) }
    var frozen by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    val view = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    DisposableEffect(allowed, owner) {
        if (!allowed) return@DisposableEffect onDispose {}
        val future = ProcessCameraProvider.getInstance(context)
        val executor = Executors.newSingleThreadExecutor()
        var provider: ProcessCameraProvider? = null
        var disposed = false
        future.addListener({
            if (!disposed) runCatching {
                val ready = future.get()
                provider = ready
                val selector = if (mode == "mirror") CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val preview = Preview.Builder().build().apply { setSurfaceProvider(view.surfaceProvider) }
                ready.unbindAll()
                camera = if (mode == "qrscan") {
                    val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                    val reader = MultiFormatReader()
                    var last = 0L
                    var turned = false
                    analysis.setAnalyzer(executor) { proxy ->
                        try {
                            if (result == null && SystemClock.elapsedRealtime() - last > 120L) {
                                last = SystemClock.elapsedRealtime()
                                // Los códigos de barras solo se leen si cruzan la imagen a lo ancho.
                                turned = !turned
                                scan(proxy, reader, turned)?.let { text ->
                                    ContextCompat.getMainExecutor(context).execute { if (result == null) result = text }
                                }
                            }
                        } catch (_: Exception) {
                        } finally { proxy.close() }
                    }
                    ready.bindToLifecycle(owner, selector, preview, analysis)
                } else ready.bindToLifecycle(owner, selector, preview)
                camera?.cameraControl?.setLinearZoom(zoom)
                failed = false
            }.onFailure { failed = true }
        }, ContextCompat.getMainExecutor(context))
        onDispose { disposed = true; provider?.unbindAll(); executor.shutdown() }
    }
    LaunchedEffect(result) { if (result != null) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    if (!allowed) {
        ToolColumn(centered = true) {
            PermissionCard(Ph.camera, when (mode) {
                "mirror" -> "El espejo usa la cámara frontal. No toma ni guarda fotos."
                "magnifier" -> "La lupa usa la cámara trasera. No toma ni guarda fotos."
                else -> "La cámara lee el código aquí mismo, sin enviarlo a ningún lado."
            }, "Permitir cámara") { request.launch(Manifest.permission.CAMERA) }
        }
        return
    }
    KeepScreenOn()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp), Arrangement.spacedBy(14.dp)) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(28.dp)).background(Color.Black)) {
            AndroidView({ view }, Modifier.fillMaxSize())
            frozen?.let { Image(it.asImageBitmap(), "Imagen congelada", Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
            if (mode == "qrscan" && result == null) Canvas(Modifier.fillMaxSize()) {
                val side = size.minDimension * .68f
                val corner = Offset(center.x - side / 2, center.y - side / 2)
                val arm = side * .17f
                val stroke = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                listOf(1f to 1f, -1f to 1f, 1f to -1f, -1f to -1f).forEach { (sx, sy) ->
                    val at = Offset(if (sx > 0) corner.x else corner.x + side, if (sy > 0) corner.y else corner.y + side)
                    drawPath(Path().apply { moveTo(at.x, at.y + arm * sy); lineTo(at.x, at.y); lineTo(at.x + arm * sx, at.y) }, Color.White, style = stroke)
                }
            }
            if (failed) Text("No se pudo iniciar la cámara. Cierra otras apps que la estén usando.",
                Modifier.align(Alignment.Center).padding(24.dp), color = Color.White, textAlign = TextAlign.Center)
        }
        val found = result
        if (found != null) ScanResult(found) { result = null }
        else {
            if (mode == "qrscan") Text("Apunta a un código QR o de barras", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (camera?.cameraInfo?.hasFlashUnit() == true) IconAction(Ph.flashlight, if (torch) "Apagar luz" else "Encender luz", filled = true,
                    tint = if (torch) Tone.AMBER.readable() else MaterialTheme.colorScheme.onSurface) { torch = !torch; camera?.cameraControl?.enableTorch(torch) }
                if (mode != "qrscan") IconAction(if (frozen == null) Ph.pause else Ph.play, if (frozen == null) "Congelar imagen" else "Continuar", filled = true) {
                    frozen = if (frozen == null) view.bitmap else null
                }
                Ico(Ph.magnifyingGlassPlus, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(zoom, { zoom = it; camera?.cameraControl?.setLinearZoom(it) }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ScanResult(text: String, again: () -> Unit) {
    val context = LocalContext.current
    Panel {
        when (val content = Scanned.read(text)) {
            is Scanned.Link -> {
                Text(Uri.parse(content.url).host ?: "Enlace", style = MaterialTheme.typography.titleLarge)
                Text(content.url, maxLines = 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MainButton("Abrir enlace", Modifier.fillMaxWidth(), Ph.linkSimple) { context.openUrl(content.url) }
                Note("Ábrelo solo si confías en quien puso el código.")
            }
            is Scanned.Wifi -> {
                Text("Red Wi-Fi: ${content.name}", style = MaterialTheme.typography.titleLarge)
                if (content.key.isNotEmpty()) MainButton("Copiar clave y abrir Wi-Fi", Modifier.fillMaxWidth(), Ph.wifiHigh) {
                    context.copyText("Clave Wi-Fi", content.key, sensitive = true)
                    context.launch(Intent(Settings.ACTION_WIFI_SETTINGS))
                }
            }
            is Scanned.Phone -> {
                Text(content.number, style = MaterialTheme.typography.titleLarge)
                MainButton("Marcar", Modifier.fillMaxWidth(), Ph.phone) { context.launch(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", content.number, null))) }
            }
            is Scanned.Plain -> Text(content.text, Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState()), style = MaterialTheme.typography.titleMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconAction(Ph.copy, "Copiar", filled = true) { context.copyText("Código", text) }
            IconAction(Ph.shareNetwork, "Compartir", filled = true) { context.shareText(text) }
            SoftButton("Escanear otro", Modifier.weight(1f), Ph.scan, onClick = again)
        }
    }
}

private fun scan(proxy: ImageProxy, reader: MultiFormatReader, turned: Boolean): String? {
    val plane = proxy.planes.firstOrNull() ?: return null
    val w = proxy.width; val h = proxy.height
    val buffer = plane.buffer; val stride = plane.rowStride; val step = plane.pixelStride
    val bytes = ByteArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
        val from = y * stride + x * step
        if (from < buffer.limit()) bytes[if (turned) x * h + (h - 1 - y) else y * w + x] = buffer.get(from)
    }
    val source = if (turned) PlanarYUVLuminanceSource(bytes, h, w, 0, 0, h, w, false) else PlanarYUVLuminanceSource(bytes, w, h, 0, 0, w, h, false)
    return try { reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text } catch (_: NotFoundException) { null } finally { reader.reset() }
}
