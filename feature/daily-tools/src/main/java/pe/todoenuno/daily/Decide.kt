package pe.todoenuno.daily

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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import java.security.SecureRandom
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Azar sin sesgo, separado de la pantalla. */
object Luck {
    private val random = SecureRandom()
    fun between(from: Int, to: Int): Int = minOf(from, to) + random.nextInt(maxOf(from, to) - minOf(from, to) + 1)
    fun names(text: String): List<String> = text.lines().flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }
    fun <T> draw(items: List<T>, count: Int): List<T> {
        val pool = items.toMutableList()
        return List(count.coerceIn(0, items.size)) { pool.removeAt(random.nextInt(pool.size)) }
    }
}

private enum class Game(val title: String, val icon: Int) {
    COIN("Moneda", Ph.coins), DICE("Dados", Ph.diceFive), NUMBER("Número", Ph.shuffle), NAMES("Sorteo", Ph.usersThree)
}

@Composable
fun DecideScreen() {
    var game by rememberSaveable { mutableStateOf(Game.COIN) }
    ToolColumn {
        Picker(Game.entries, game, label = { it.title }, icon = { it.icon }) { game = it }
        when (game) {
            Game.COIN -> Coin()
            Game.DICE -> Dice()
            Game.NUMBER -> NumberDraw()
            Game.NAMES -> Names()
        }
    }
}

@Composable
private fun ColumnScope.Coin() {
    val scope = rememberCoroutineScope()
    val turn = remember { Animatable(0f) }
    var heads by remember { mutableStateOf<Boolean?>(null) }
    var next by remember { mutableStateOf(true) }
    var count by remember { mutableStateOf(0 to 0) }
    val moving = turn.isRunning
    Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 20.dp).size(230.dp).graphicsLayer { rotationY = turn.value; cameraDistance = 14 * density }
        .clip(CircleShape).background(Brush.linearGradient(listOf(Tone.AMBER.from, Tone.AMBER.to)))
        .clickable(enabled = !moving, onClickLabel = "Lanzar") {
            scope.launch {
                next = Luck.between(0, 1) == 1
                turn.snapTo(0f); turn.animateTo(1800f, tween(1100))
                heads = next
                count = if (next) count.first + 1 to count.second else count.first to count.second + 1
            }
        }.border(8.dp, Color(0x40FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
        Text(when { moving -> ""; heads == null -> "Toca"; heads == true -> "Cara"; else -> "Sello" }, fontSize = 48.sp, fontWeight = FontWeight.Bold, color = Tone.AMBER.ink)
    }
    Text("Cara ${count.first} · Sello ${count.second}", Modifier.align(Alignment.CenterHorizontally), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ColumnScope.Dice() {
    val scope = rememberCoroutineScope()
    var amount by rememberSaveable { mutableIntStateOf(2) }
    var values by remember { mutableStateOf(listOf(5, 3)) }
    var rolling by remember { mutableStateOf(false) }
    val faces = listOf(Ph.diceOne, Ph.diceTwo, Ph.diceThree, Ph.diceFour, Ph.diceFive, Ph.diceSix)
    Picker(listOf(1, 2, 3, 4, 5, 6), amount, label = { if (it == 1) "1 dado" else "$it dados" }) { amount = it; values = List(it) { Luck.between(1, 6) } }
    Panel(padding = 20.dp) {
        values.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                row.forEach { Ico(faces[it - 1], size = 88.dp, tint = MaterialTheme.colorScheme.primary, description = "$it") }
            }
        }
        Text("Suma: ${values.sum()}", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall)
    }
    MainButton("Lanzar", Modifier.fillMaxWidth(), Ph.diceFive, enabled = !rolling) {
        scope.launch {
            rolling = true
            repeat(9) { values = List(amount) { Luck.between(1, 6) }; delay(70) }
            rolling = false
        }
    }
}

@Composable
private fun ColumnScope.NumberDraw() {
    var from by rememberSaveable { mutableStateOf("1") }
    var to by rememberSaveable { mutableStateOf("100") }
    var result by rememberSaveable { mutableStateOf<Int?>(null) }
    val a = from.toIntOrNull(); val b = to.toIntOrNull()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(from, { from = it.filter(Char::isDigit).take(7) }, "Desde", Modifier.weight(1f), KeyboardType.Number)
        Field(to, { to = it.filter(Char::isDigit).take(7) }, "Hasta", Modifier.weight(1f), KeyboardType.Number)
    }
    Readout(result?.toString() ?: "?", Modifier.align(Alignment.CenterHorizontally).padding(vertical = 28.dp), size = 84.sp, color = MaterialTheme.colorScheme.primary)
    MainButton("Sacar número", Modifier.fillMaxWidth(), Ph.shuffle, enabled = a != null && b != null) { if (a != null && b != null) result = Luck.between(a, b) }
}

@Composable
private fun ColumnScope.Names() {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    var winners by rememberSaveable { mutableIntStateOf(1) }
    var result by remember { mutableStateOf<List<String>>(emptyList()) }
    val names = Luck.names(text)
    Field(text, { text = it.take(20000) }, "Un nombre por línea", singleLine = false, minLines = 5, maxLines = 10)
    Picker(listOf(1, 2, 3, 5, 10), winners, label = { if (it == 1) "1 ganador" else "$it ganadores" }) { winners = it }
    MainButton(if (names.isEmpty()) "Sortear" else "Sortear entre ${names.size}", Modifier.fillMaxWidth(), Ph.shuffle, enabled = names.size >= 2) { result = Luck.draw(names, winners) }
    if (result.isNotEmpty()) {
        Panel(color = MaterialTheme.colorScheme.primaryContainer) {
            result.forEachIndexed { index, name -> Text(if (result.size == 1) name else "${index + 1}. $name", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer) }
        }
        SoftButton("Compartir resultado", Modifier.fillMaxWidth(), Ph.shareNetwork) { context.shareText("Resultado del sorteo entre ${names.size}:\n" + result.joinToString("\n")) }
    }
}
