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
import java.security.SecureRandom
import kotlin.math.log2

object PasswordFactory {
    private val random = SecureRandom()
    private const val LOWER = "abcdefghijkmnopqrstuvwxyz"
    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val DIGITS = "23456789"
    private const val SYMBOLS = "!@#%&*-_"

    private fun groups(symbols: Boolean) = listOf(LOWER, UPPER, DIGITS) + if (symbols) listOf(SYMBOLS) else emptyList()

    fun generate(length: Int, symbols: Boolean = true): String {
        require(length in 8..64)
        val groups = groups(symbols)
        val pool = groups.joinToString("")
        val chars = groups.map { it[random.nextInt(it.length)] }.toMutableList()
        while (chars.size < length) chars.add(pool[random.nextInt(pool.length)])
        for (i in chars.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val swap = chars[i]; chars[i] = chars[j]; chars[j] = swap
        }
        return chars.joinToString("")
    }

    fun pin(length: Int): String {
        require(length in 4..12)
        return (1..length).map { random.nextInt(10) }.joinToString("")
    }

    fun bits(length: Int, symbols: Boolean): Int = (length * log2(groups(symbols).sumOf { it.length }.toDouble())).toInt()
}

@Composable
fun PasswordGeneratorScreen() {
    val context = LocalContext.current
    var pin by rememberSaveable { mutableStateOf(false) }
    var length by rememberSaveable { mutableIntStateOf(18) }
    var digits by rememberSaveable { mutableIntStateOf(6) }
    var symbols by rememberSaveable { mutableStateOf(true) }
    var round by remember { mutableIntStateOf(0) }
    val password = remember(pin, length, digits, symbols, round) {
        if (pin) PasswordFactory.pin(digits) else PasswordFactory.generate(length, symbols)
    }
    ToolColumn {
        Picker(listOf(false, true), pin, label = { if (it) "PIN" else "Contraseña" },
            icon = { if (it) Ph.password else Ph.lockKey }) { pin = it }
        Panel(padding = 22.dp, spacing = 16.dp) {
            Text(password, Modifier.fillMaxWidth(), fontFamily = Digits, textAlign = TextAlign.Center,
                fontSize = if (password.length > 22) 20.sp else 26.sp, lineHeight = 34.sp)
            if (!pin) {
                val bits = PasswordFactory.bits(length, symbols)
                val (text, tone) = when {
                    bits < 60 -> "Aceptable" to Tone.AMBER
                    bits < 90 -> "Fuerte" to Tone.GREEN
                    else -> "Muy fuerte" to Tone.GREEN
                }
                LinearProgressIndicator({ (bits / 128f).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(8.dp),
                    color = tone.readable(), trackColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                Text(text, color = tone.readable(), style = MaterialTheme.typography.labelLarge)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MainButton("Copiar", Modifier.weight(1f), Ph.copy) { context.copyText("Contraseña", password, sensitive = true) }
            SoftButton("Otra", Modifier.weight(1f).height(54.dp), Ph.arrowsClockwise) { round++ }
        }
        Panel {
            val size = if (pin) digits else length
            Text(if (pin) "$size dígitos" else "$size caracteres", style = MaterialTheme.typography.titleMedium)
            Slider(size.toFloat(), { if (pin) digits = it.toInt() else length = it.toInt() },
                valueRange = if (pin) 4f..12f else 8f..40f, steps = if (pin) 7 else 31)
            if (!pin) SwitchRow("Incluir símbolos", symbols, detail = "! @ # % & * - _") { symbols = it }
        }
        Note("No se guarda en ningún lado. Cópiala antes de salir.")
    }
}
