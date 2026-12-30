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
import android.media.AudioManager
import android.media.ToneGenerator
import java.util.Locale
import kotlinx.coroutines.delay

object MorseCodec {
    private val table = ("A.- B-... C-.-. D-.. E. F..-. G--. H.... I.. J.--- K-.- L.-.. M-- N-. O--- P.--. Q--.- R.-. S... T- " +
        "U..- V...- W.-- X-..- Y-.-- Z--.. 0----- 1.---- 2..--- 3...-- 4....- 5..... 6-.... 7--... 8---.. 9----. " +
        "Ñ--.-- ..-.-.- ,--..-- ?..--.. !-.-.-- /-..-. @.--.-. :---... =-...- +.-.-. \".-..-. '.----. (-.--. )-.--.-")
        .split(' ').associate { it.first() to it.drop(1) } + ('-' to "-....-")
    private val back = table.entries.associate { it.value to it.key }

    fun encode(input: String): String = input.trim().uppercase(Locale.ROOT).split(Regex("\\s+")).joinToString(" / ") { word ->
        word.mapNotNull { char ->
            table[char] ?: table[when (char) { 'Á' -> 'A'; 'É' -> 'E'; 'Í' -> 'I'; 'Ó' -> 'O'; 'Ú', 'Ü' -> 'U'; else -> char }]
        }.joinToString(" ")
    }
    fun decode(input: String): String = input.trim().split(Regex("\\s*/\\s*")).joinToString(" ") { word ->
        word.split(Regex("\\s+")).mapNotNull { back[it] }.joinToString("")
    }
}

@Composable
fun MorseToolsScreen() {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("HOLA") }
    var morse by rememberSaveable { mutableStateOf(MorseCodec.encode("HOLA")) }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull()
        try {
            val unit = 90L
            for (sign in morse) when (sign) {
                '.', '-' -> {
                    val length = if (sign == '.') unit else unit * 3
                    tone?.startTone(ToneGenerator.TONE_DTMF_1, length.toInt())
                    delay(length + unit)
                }
                ' ' -> delay(unit * 2)
                else -> delay(unit * 2)
            }
        } finally {
            tone?.release()
            playing = false
        }
    }
    ToolColumn {
        Field(text, { text = it.take(500); morse = MorseCodec.encode(text) }, "Texto", singleLine = false, minLines = 2)
        Ico(Ph.swap, Modifier.align(Alignment.CenterHorizontally).rotate(90f), 28.dp, MaterialTheme.colorScheme.primary)
        Field(morse, { morse = it.take(3000).replace('·', '.').replace('−', '-').replace('—', '-'); text = MorseCodec.decode(morse) },
            "Morse", singleLine = false, minLines = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MainButton(if (playing) "Parar" else "Escuchar", Modifier.weight(1f), if (playing) Ph.stop else Ph.play,
                enabled = morse.isNotBlank()) { playing = !playing }
            SoftButton("Copiar", Modifier.weight(1f).height(54.dp), Ph.copy) { context.copyText("Morse", morse) }
        }
        Note("Un espacio separa letras; una barra (/) separa palabras.")
    }
}
