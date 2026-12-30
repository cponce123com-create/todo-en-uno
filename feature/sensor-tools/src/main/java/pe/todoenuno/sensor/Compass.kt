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
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Escucha un sensor mientras la pantalla está visible. Devuelve falso si el teléfono no lo tiene. */
@Composable
internal fun sensorAvailable(vararg types: Int, onValues: (SensorEvent) -> Unit): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val sensors = remember(manager) { types.map { manager.getDefaultSensor(it) } }
    val current by rememberUpdatedState(onValues)
    DisposableEffect(manager) {
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) = current(event)
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensors.all { it != null }) sensors.forEach { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        onDispose { manager.unregisterListener(listener) }
    }
    return sensors.all { it != null }
}

internal fun cardinal(degrees: Float): String {
    val sectors = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")
    return sectors[((degrees + 22.5f) / 45f).toInt().mod(8)]
}
private val names = mapOf("N" to "Norte", "NE" to "Noreste", "E" to "Este", "SE" to "Sureste",
    "S" to "Sur", "SO" to "Suroeste", "O" to "Oeste", "NO" to "Noroeste")

/**
 * Ángulo en pantalla (horario, 0 = arriba) donde debe dibujarse un rumbo cuando el teléfono
 * apunta a [azimuth]. Mirando al este, el norte queda a la izquierda.
 */
internal fun dialAngle(bearing: Float, azimuth: Float): Float = (bearing - azimuth).mod(360f)

@Composable
fun CompassScreen() {
    val context = LocalContext.current
    val hasRotation = remember(context) {
        (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager).getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null
    }
    var x by remember { mutableFloatStateOf(1f) }
    var y by remember { mutableFloatStateOf(0f) }
    var weak by remember { mutableStateOf(false) }
    val matrix = remember { FloatArray(9) }
    val angles = remember { FloatArray(3) }
    val gravity = remember { FloatArray(3) }
    val magnetic = remember { FloatArray(3) }
    fun smooth() {
        SensorManager.getOrientation(matrix, angles)
        // Se promedia el vector, no el ángulo: así no da una vuelta entera al cruzar el norte.
        x = x * .82f + cos(angles[0]) * .18f
        y = y * .82f + sin(angles[0]) * .18f
    }
    val available = if (hasRotation) sensorAvailable(Sensor.TYPE_ROTATION_VECTOR) { event ->
        SensorManager.getRotationMatrixFromVector(matrix, event.values)
        weak = event.accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW || event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE
        smooth()
    } else sensorAvailable(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_MAGNETIC_FIELD) { event ->
        event.values.copyInto(if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) gravity else magnetic, endIndex = 3)
        if (SensorManager.getRotationMatrix(matrix, null, gravity, magnetic)) smooth()
    }
    val azimuth = Math.toDegrees(atan2(y, x).toDouble()).toFloat().mod(360f)
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    KeepScreenOn()
    ToolColumn(centered = true) {
        if (!available) { EmptyState(Ph.compass, "Tu teléfono no tiene brújula", "Le falta el sensor magnético."); return@ToolColumn }
        val short = cardinal(azimuth)
        Readout("${azimuth.roundToInt() % 360}°", size = 60.sp)
        Text(names.getValue(short), style = MaterialTheme.typography.titleLarge, color = scheme.primary)
        Canvas(Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f).padding(8.dp)) {
            val radius = size.minDimension / 2
            drawCircle(scheme.surfaceContainer, radius)
            drawCircle(scheme.outlineVariant, radius, style = Stroke(2.dp.toPx()))
            rotate(-azimuth) {
                for (mark in 0 until 360 step 5) rotate(mark.toFloat()) {
                    val main = mark % 30 == 0
                    drawLine(if (main) scheme.onSurface else scheme.outline.copy(alpha = .5f), Offset(center.x, 14.dp.toPx()),
                        Offset(center.x, (if (main) 28 else 21).dp.toPx()), (if (main) 2.5f else 1.5f).dp.toPx(), StrokeCap.Round)
                }
                val half = 13.dp.toPx(); val tip = radius * .58f
                drawPath(Path().apply { moveTo(center.x, center.y - tip); lineTo(center.x + half, center.y); lineTo(center.x - half, center.y); close() }, Color(0xFFE5404E))
                drawPath(Path().apply { moveTo(center.x, center.y + tip); lineTo(center.x + half, center.y); lineTo(center.x - half, center.y); close() }, scheme.outline)
                drawCircle(scheme.surfaceContainer, 6.dp.toPx())
            }
            listOf("N" to 0f, "E" to 90f, "S" to 180f, "O" to 270f).forEach { (letter, bearing) ->
                val angle = Math.toRadians(dialAngle(bearing, azimuth).toDouble())
                val text = measurer.measure(letter, TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Bold, fontSize = 22.sp,
                    color = if (letter == "N") Color(0xFFE5404E) else scheme.onSurface))
                val at = center + Offset(sin(angle).toFloat(), -cos(angle).toFloat()) * (radius - 48.dp.toPx())
                drawText(text, topLeft = at - Offset(text.size.width / 2f, text.size.height / 2f))
            }
            // Marca fija: hacia dónde apunta la parte superior del teléfono.
            drawPath(Path().apply { moveTo(center.x, 12.dp.toPx()); lineTo(center.x - 11.dp.toPx(), -6.dp.toPx()); lineTo(center.x + 11.dp.toPx(), -6.dp.toPx()); close() }, scheme.primary)
        }
        Note(if (weak) "Señal débil: mueve el teléfono dibujando un ocho y aléjalo de metales."
            else "Mantén el teléfono plano. Los metales y las fundas con imán alteran la lectura.", warning = weak)
    }
}

/** Inclinación con el teléfono echado: positiva hacia la derecha y hacia arriba. */
internal fun tilt(x: Float, y: Float, z: Float): Pair<Float, Float> =
    Math.toDegrees(atan2(x.toDouble(), hypot(y.toDouble(), z.toDouble()))).toFloat() to
        Math.toDegrees(atan2(y.toDouble(), hypot(x.toDouble(), z.toDouble()))).toFloat()

@Composable
fun LevelScreen() {
    var x by remember { mutableFloatStateOf(0f) }
    var y by remember { mutableFloatStateOf(0f) }
    var z by remember { mutableFloatStateOf(9.8f) }
    var zeroX by rememberSaveable { mutableFloatStateOf(0f) }
    var zeroY by rememberSaveable { mutableFloatStateOf(0f) }
    val available = sensorAvailable(Sensor.TYPE_ACCELEROMETER) {
        x = x * .85f + it.values[0] * .15f; y = y * .85f + it.values[1] * .15f; z = z * .85f + it.values[2] * .15f
    }
    val flat = abs(z) > hypot(x, y)
    val (rawX, rawY) = tilt(x, y, z)
    val tiltX = rawX - zeroX; val tiltY = rawY - zeroY
    // De canto se mide el giro respecto al lado más cercano al suelo.
    val roll = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat()
    val edge = (roll + 45f).mod(90f) - 45f
    val angle = if (flat) hypot(tiltX, tiltY) else abs(edge)
    val level = angle < .6f
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(level) { if (level && available) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    val scheme = MaterialTheme.colorScheme
    val color = if (level) Tone.GREEN.readable() else scheme.primary
    KeepScreenOn()
    ToolColumn(centered = true, spacing = 18.dp) {
        if (!available) { EmptyState(Ph.angle, "Tu teléfono no tiene acelerómetro"); return@ToolColumn }
        Readout("%.1f°".format(Locale.ROOT, angle), size = 60.sp, color = color)
        Text(if (level) "Nivelado" else if (flat) "Apoyado sobre una superficie" else "Apoyado de canto",
            style = MaterialTheme.typography.titleMedium)
        Canvas(Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f)) {
            val radius = size.minDimension / 2
            drawCircle(scheme.surfaceContainer, radius)
            drawCircle(scheme.outlineVariant, radius - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            if (flat) {
                drawLine(scheme.outlineVariant, Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), 2f)
                drawLine(scheme.outlineVariant, Offset(center.x, center.y - radius), Offset(center.x, center.y + radius), 2f)
                val bubble = radius * .17f
                drawCircle(color, bubble * 1.25f, style = Stroke(3.dp.toPx()))
                drawCircle(scheme.outlineVariant, radius * .6f, style = Stroke(2f))
                val length = hypot(tiltX, tiltY).coerceAtLeast(.001f)
                val reach = (length / 20f).coerceAtMost(1f) * (radius - bubble)
                // La burbuja sube al lado más alto; en pantalla, «arriba» es Y negativa.
                drawCircle(color, bubble, center + Offset(tiltX / length * reach, -tiltY / length * reach))
            } else rotate(roll) {
                clipCircle(radius - 3.dp.toPx()) {
                    drawRect(color.copy(alpha = .22f), Offset(0f, center.y), Size(size.width, size.height))
                    drawLine(color, Offset(0f, center.y), Offset(size.width, center.y), 4.dp.toPx())
                }
            }
        }
        if (flat) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton("Usar como cero", icon = Ph.target) { zeroX = rawX; zeroY = rawY }
            if (zeroX != 0f || zeroY != 0f) SoftButton("Restablecer", icon = Ph.arrowCounterClockwise) { zeroX = 0f; zeroY = 0f }
        }
        Note("Si la cámara sobresale, usa una funda o ponlo a cero sobre una mesa pareja.")
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.clipCircle(
    radius: Float, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    val path = Path().apply { addOval(Rect(center, radius)) }
    drawContext.canvas.save()
    drawContext.canvas.clipPath(path)
    block()
    drawContext.canvas.restore()
}

@Composable
fun MagneticFieldScreen() {
    var strength by remember { mutableFloatStateOf(0f) }
    var base by remember { mutableStateOf<Float?>(null) }
    var peak by remember { mutableFloatStateOf(0f) }
    val available = sensorAvailable(Sensor.TYPE_MAGNETIC_FIELD) { event ->
        val (x, y, z) = event.values
        val now = sqrt(x * x + y * y + z * z)
        strength = if (strength == 0f) now else strength * .7f + now * .3f
        peak = maxOf(peak, strength)
    }
    val change = base?.let { abs(strength - it) }
    val haptic = LocalHapticFeedback.current
    val strong = (change ?: 0f) > 25f
    LaunchedEffect(strong) { if (strong) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    ToolColumn(centered = true, spacing = 18.dp) {
        if (!available) { EmptyState(Ph.magnet, "Tu teléfono no tiene sensor magnético"); return@ToolColumn }
        Gauge((change?.div(100f) ?: (strength / 200f)), Modifier.fillMaxWidth().height(290.dp),
            color = if (strong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Readout("${(change ?: strength).roundToInt()}", size = 68.sp)
                Text(if (change == null) "microteslas (µT)" else "µT de cambio", color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (change != null) Text(if (strong) "¡Metal o imán cerca!" else "Nada cerca", style = MaterialTheme.typography.titleMedium)
            }
        }
        StatGrid(listOf(Triple(Ph.pulse, "Ahora", "${strength.roundToInt()} µT"), Triple(Ph.arrowUp, "Máximo", "${peak.roundToInt()} µT")))
        if (base == null) MainButton("Buscar metales", Modifier.fillMaxWidth(), Ph.magnet, enabled = strength > 0f) { base = strength; peak = strength }
        else SoftButton("Volver a medir desde aquí", Modifier.fillMaxWidth(), Ph.arrowsClockwise) { base = strength; peak = strength }
        Note("Acerca despacio la parte superior del teléfono. Solo reacciona a hierro, acero e imanes, a pocos centímetros. No uses el resultado para decidir dónde perforar.")
    }
}
