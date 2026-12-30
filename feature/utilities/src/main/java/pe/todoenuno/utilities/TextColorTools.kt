package pe.todoenuno.utilities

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
import android.content.ClipboardManager
import android.content.Context
import java.text.Normalizer
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object TextTransformer {
    private val spanish = Locale.forLanguageTag("es-PE")
    fun removeDuplicateSpaces(value: String) = value.replace(Regex("[ \\t]+"), " ").trim()
    fun words(value: String): Int = value.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
    fun upper(value: String) = value.uppercase(spanish)
    fun lower(value: String) = value.lowercase(spanish)
    fun sentence(value: String) = Regex("(^|[.!?…]\\s+|\\n\\s*)([¿¡\"«(]*)(\\p{L})").replace(lower(value)) {
        it.groupValues[1] + it.groupValues[2] + it.groupValues[3].uppercase(spanish)
    }
    fun title(value: String) = Regex("(^|\\s)([¿¡\"«(]*)(\\p{L})").replace(lower(value)) {
        it.groupValues[1] + it.groupValues[2] + it.groupValues[3].uppercase(spanish)
    }
    /** Quita tildes y diéresis pero respeta la eñe. */
    fun plain(value: String) = Normalizer.normalize(value.replace("ñ", "\u0001").replace("Ñ", "\u0002"), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").replace("\u0001", "ñ").replace("\u0002", "Ñ")
    fun noBlankLines(value: String) = value.lines().filter { it.isNotBlank() }.joinToString("\n")
    fun sorted(value: String) = value.lines().sortedBy { plain(it).lowercase(spanish) }.joinToString("\n")
    fun unique(value: String) = value.lines().distinct().joinToString("\n")
}

@Composable
fun TextToolsScreen() {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    var previous by remember { mutableStateOf<String?>(null) }
    fun transform(change: (String) -> String) { previous = text; text = change(text) }
    val actions = listOf<Pair<String, (String) -> String>>(
        "MAYÚSCULAS" to TextTransformer::upper, "minúsculas" to TextTransformer::lower,
        "Tipo oración" to TextTransformer::sentence, "Tipo Título" to TextTransformer::title,
        "Sin tildes" to TextTransformer::plain, "Quitar espacios de más" to TextTransformer::removeDuplicateSpaces,
        "Quitar líneas vacías" to TextTransformer::noBlankLines, "Ordenar A–Z" to TextTransformer::sorted,
        "Quitar repetidas" to TextTransformer::unique)
    ToolColumn {
        Field(text, { text = it.take(30000) }, "Escribe o pega tu texto", singleLine = false, minLines = 7, maxLines = 14)
        val words = TextTransformer.words(text)
        StatGrid(listOf(
            Triple(Ph.textAa, "Palabras", "$words"),
            Triple(Ph.textT, "Caracteres", "${text.length}"),
            Triple(Ph.clock, "Lectura", if (words == 0) "0 min" else "${max(1, (words / 220f).roundToInt())} min"),
        ), columns = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconAction(Ph.notebook, "Pegar", filled = true) {
                val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
                clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.let { pasted ->
                    transform { (it + pasted).take(30000) }
                }
            }
            IconAction(Ph.arrowUUpLeft, "Deshacer", filled = true, enabled = previous != null) {
                previous?.let { text = it; previous = null }
            }
            IconAction(Ph.trash, "Borrar todo", filled = true, enabled = text.isNotEmpty()) { transform { "" } }
            Spacer(Modifier.weight(1f))
            IconAction(Ph.shareNetwork, "Compartir", filled = true, enabled = text.isNotEmpty()) { context.shareText(text) }
            MainButton("Copiar", Modifier.height(48.dp), Ph.copy, enabled = text.isNotEmpty()) { context.copyText("Texto", text) }
        }
        SectionTitle("Transformar")
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            actions.forEach { (label, change) -> SoftButton(label, enabled = text.isNotBlank()) { transform(change) } }
        }
    }
}

object ColorCodec {
    fun hex(r: Int, g: Int, b: Int): String =
        "#%02X%02X%02X".format(Locale.ROOT, r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
    fun parse(s: String): Triple<Int, Int, Int>? {
        if (!Regex("^#?[0-9a-fA-F]{6}$").matches(s.trim())) return null
        val value = s.trim().removePrefix("#").toInt(16)
        return Triple((value shr 16) and 255, (value shr 8) and 255, value and 255)
    }
    /** Matiz 0–360, saturación y luz 0–100. */
    fun hsl(r: Int, g: Int, b: Int): Triple<Int, Int, Int> {
        val red = r / 255.0; val green = g / 255.0; val blue = b / 255.0
        val high = max(red, max(green, blue)); val low = min(red, min(green, blue)); val delta = high - low
        val light = (high + low) / 2
        val saturation = if (delta == 0.0) 0.0 else delta / (1 - kotlin.math.abs(2 * light - 1))
        val hue = 60 * when {
            delta == 0.0 -> 0.0
            high == red -> ((green - blue) / delta).mod(6.0)
            high == green -> (blue - red) / delta + 2
            else -> (red - green) / delta + 4
        }
        return Triple(hue.roundToInt() % 360, (saturation * 100).roundToInt(), (light * 100).roundToInt())
    }
}

@Composable
fun ColorToolsScreen() {
    val context = LocalContext.current
    var red by rememberSaveable { mutableIntStateOf(47) }
    var green by rememberSaveable { mutableIntStateOf(107) }
    var blue by rememberSaveable { mutableIntStateOf(255) }
    val hex = ColorCodec.hex(red, green, blue)
    var typed by rememberSaveable { mutableStateOf(hex) }
    val color = Color(red, green, blue)
    val (h, s, l) = ColorCodec.hsl(red, green, blue)
    fun set(value: Color) {
        red = (value.red * 255).roundToInt(); green = (value.green * 255).roundToInt(); blue = (value.blue * 255).roundToInt()
        typed = ColorCodec.hex(red, green, blue)
    }
    ToolColumn {
        val ink = if (color.luminance() > .4f) Color.Black else Color.White
        Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(26.dp)).background(color)
            .clickable { context.copyText("Color", hex) }, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(hex, fontFamily = Digits, fontSize = 32.sp, color = ink)
                Text("Toca para copiar", color = ink.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall)
            }
        }
        Panel(spacing = 2.dp) {
            listOf(Triple("Rojo", red, Color(0xFFE5484D)), Triple("Verde", green, Color(0xFF30A46C)),
                Triple("Azul", blue, Color(0xFF3E63DD))).forEachIndexed { index, (name, value, tint) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(name, Modifier.width(48.dp))
                    Slider(value.toFloat(), {
                        when (index) { 0 -> red = it.roundToInt(); 1 -> green = it.roundToInt(); else -> blue = it.roundToInt() }
                        typed = ColorCodec.hex(red, green, blue)
                    }, Modifier.weight(1f), valueRange = 0f..255f,
                        colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint))
                    Text("$value", Modifier.width(34.dp), fontFamily = Digits, textAlign = TextAlign.End)
                }
            }
        }
        Field(typed, { input ->
            typed = input.take(7)
            ColorCodec.parse(typed)?.let { (r, g, b) -> red = r; green = g; blue = b }
        }, "Código HEX", error = ColorCodec.parse(typed) == null)
        StatGrid(listOf(Triple(Ph.palette, "RGB", "$red, $green, $blue"), Triple(Ph.circleHalf, "HSL", "$h°, $s %, $l %")))
        SectionTitle("Combina con")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30f, 60f, 120f, 180f, 240f, 330f).forEach { shift ->
                val match = Color.hsl((h + shift) % 360f, s / 100f, l / 100f)
                Box(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(14.dp)).background(match).clickable { set(match) })
            }
        }
    }
}
