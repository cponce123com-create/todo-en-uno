package pe.todoenuno.sensor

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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import java.util.Locale

/** Alto de una tarjeta bancaria o DNI electrónico (ISO/IEC 7810 ID-1), en milímetros. */
private const val CARD_MM = 53.98f

/** Regla vertical pegada al borde. Se calibra una vez con una tarjeta y queda guardada. */
@Composable
fun RulerScreen() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("ruler_calibration", Context.MODE_PRIVATE) }
    val ydpi = context.resources.displayMetrics.ydpi.takeIf { it > 0 } ?: 160f
    var factor by remember { mutableFloatStateOf(prefs.getFloat("factor_y", 1f).coerceIn(.6f, 1.5f)) }
    var calibrated by remember { mutableStateOf(prefs.contains("factor_y")) }
    var calibrating by rememberSaveable { mutableStateOf(false) }
    var inches by rememberSaveable { mutableStateOf(false) }
    val pxPerMm = ydpi / 25.4f * factor
    var mark by remember { mutableFloatStateOf(0f) }
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    if (calibrating) ToolColumn {
        Text("Coloca una tarjeta bancaria o tu DNI echado sobre el recuadro y ajusta hasta que el alto coincida.",
            style = MaterialTheme.typography.bodyLarge)
        Canvas(Modifier.fillMaxWidth().height(with(LocalDensity.current) { (CARD_MM * ydpi / 25.4f * 1.3f).toDp() })) {
            drawRoundRect(scheme.primaryContainer, Offset(0f, 0f), Size(size.width, CARD_MM * pxPerMm), CornerRadius(10.dp.toPx()))
            drawRoundRect(scheme.primary, Offset(0f, 0f), Size(size.width, CARD_MM * pxPerMm), CornerRadius(10.dp.toPx()), style = Stroke(2.dp.toPx()))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconAction(Ph.minus, "Más pequeño", filled = true) { factor = (factor - .002f).coerceAtLeast(.8f) }
            Slider(factor, { factor = it }, Modifier.weight(1f).padding(horizontal = 10.dp), valueRange = .8f..1.25f)
            IconAction(Ph.plus, "Más grande", filled = true) { factor = (factor + .002f).coerceAtMost(1.25f) }
        }
        MainButton("Listo, coincide", Modifier.fillMaxWidth(), Ph.check) {
            prefs.edit().putFloat("factor_y", factor).apply()
            calibrated = true; calibrating = false
        }
    } else Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize().onSizeChanged { if (mark == 0f) mark = it.height * .4f }.pointerInput(Unit) { detectTapGestures { mark = it.y } }
            .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume(); mark = change.position.y.coerceIn(0f, size.height.toFloat()) } }) {
            drawRect(scheme.surfaceContainer, Offset.Zero, Size(112.dp.toPx(), size.height))
            val step = if (inches) pxPerMm * 25.4f / 16 else pxPerMm
            val major = if (inches) 16 else 10
            for (i in 0..(size.height / step).toInt()) {
                val y = i * step
                val length = when { i % major == 0 -> 62.dp; i % (major / 2) == 0 -> 44.dp; else -> 26.dp }.toPx()
                drawLine(scheme.onSurface, Offset(0f, y), Offset(length, y), (if (i % major == 0) 2 else 1).dp.toPx())
                if (i % major == 0 && i > 0) {
                    val text = measurer.measure("${i / major}", TextStyle(fontFamily = Digits, fontSize = 18.sp, color = scheme.onSurface))
                    if (y + text.size.height / 2 < size.height) drawText(text, topLeft = Offset(68.dp.toPx(), y - text.size.height / 2f))
                }
            }
            drawLine(scheme.primary, Offset(0f, mark), Offset(size.width, mark), 2.dp.toPx())
            drawCircle(scheme.primary, 9.dp.toPx(), Offset(size.width - 26.dp.toPx(), mark))
        }
        Column(Modifier.align(Alignment.CenterEnd).fillMaxWidth(.62f).padding(end = 16.dp), Arrangement.spacedBy(12.dp),
            Alignment.CenterHorizontally) {
            val mm = mark / pxPerMm
            Panel {
                Readout(if (inches) "%.2f".format(Locale.ROOT, mm / 25.4f) else "%.1f".format(Locale.ROOT, mm / 10),
                    unit = if (inches) "pulg" else "cm", size = 44.sp)
                Text("Arrastra la línea hasta el borde del objeto", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Picker(listOf(false, true), inches, label = { if (it) "Pulgadas" else "cm" }) { inches = it }
            SoftButton("Calibrar con una tarjeta", Modifier.fillMaxWidth(), Ph.ruler) { calibrating = true }
            if (!calibrated) Note("Sin calibrar: la medida puede variar unos milímetros.", warning = true)
        }
    }
}
