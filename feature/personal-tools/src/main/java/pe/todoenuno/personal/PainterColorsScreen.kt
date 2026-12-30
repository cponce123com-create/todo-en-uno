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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.util.Locale
import kotlin.math.roundToInt

data class Pigment(val name:String,val rgb:Int)
object PainterPalette {
    val colors=listOf(
        Pigment("Rojo",0xFFE53935.toInt()),Pigment("Amarillo",0xFFFFD839.toInt()),
        Pigment("Azul",0xFF2254BC.toInt()),Pigment("Blanco",0xFFFFFFFF.toInt()),
        Pigment("Negro",0xFF222222.toInt()),Pigment("Verde",0xFF2A9D5A.toInt()),
        Pigment("Naranja",0xFFFF8C24.toInt()),Pigment("Violeta",0xFF873CB4.toInt()),
        Pigment("Cian",0xFF1AC5C9.toInt()),Pigment("Magenta",0xFFE42C91.toInt())
    )
    fun mix(a:Pigment,b:Pigment,ratio:Float):Int {
        val t=ratio.coerceIn(0f,1f)
        fun component(rgb:Int,shift:Int)=(rgb shr shift) and 0xFF
        // Es una mezcla de pantalla orientativa, no una reproducción de pigmentos reales.
        val r=(component(a.rgb,16)*(1-t)+component(b.rgb,16)*t).roundToInt()
        val g=(component(a.rgb,8)*(1-t)+component(b.rgb,8)*t).roundToInt()
        val blue=(component(a.rgb,0)*(1-t)+component(b.rgb,0)*t).roundToInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or blue
    }
    fun hex(value:Int)=String.format(Locale.ROOT,"#%06X",value and 0xFFFFFF)
}

@Composable
private fun Swatches(title: String, selected: Pigment, onSelect: (Pigment) -> Unit) {
    Panel {
        Text("$title: ${selected.name}", style = MaterialTheme.typography.titleMedium)
        PainterPalette.colors.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                row.forEach { pigment ->
                    val on = pigment == selected
                    Box(Modifier.size(50.dp).clip(CircleShape)
                        .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .padding(if (on) 6.dp else 3.dp).clip(CircleShape).background(Color(pigment.rgb))
                        .clickable { onSelect(pigment) }.semantics { contentDescription = pigment.name })
                }
            }
        }
    }
}

@Composable
fun PainterColorsScreen() {
    val context = LocalContext.current
    var first by remember { mutableStateOf(PainterPalette.colors[0]) }
    var second by remember { mutableStateOf(PainterPalette.colors[1]) }
    var ratio by rememberSaveable { mutableFloatStateOf(.5f) }
    val result = PainterPalette.mix(first, second, ratio)
    ToolColumn {
        Row(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(26.dp)).clickable { context.copyText("Color", PainterPalette.hex(result)) }) {
            Box(Modifier.weight(1f).fillMaxHeight().background(Color(first.rgb)))
            Box(Modifier.weight(2.4f).fillMaxHeight().background(Color(result)), Alignment.Center) {
                Text(PainterPalette.hex(result), fontFamily = Digits, fontSize = 24.sp,
                    color = if (Color(result).luminance() > .4f) Color.Black else Color.White)
            }
            Box(Modifier.weight(1f).fillMaxHeight().background(Color(second.rgb)))
        }
        val part = (ratio * 100).roundToInt()
        Text("${100 - part} % ${first.name.lowercase()} y $part % ${second.name.lowercase()}", style = MaterialTheme.typography.titleMedium)
        Slider(ratio, { ratio = it })
        Swatches("Color A", first) { first = it }
        Swatches("Color B", second) { second = it }
        Note("Es una mezcla de pantalla. La pintura real se comporta distinto (azul con amarillo da verde): prueba antes una muestra.")
    }
}
