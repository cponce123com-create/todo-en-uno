package pe.todoenuno.design

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Familia de color. [from]/[to] pintan las fichas de los iconos; [light] y [dark] son las variantes
 * legibles como texto o botón sobre fondo claro y oscuro. [ink] es el color del dibujo sobre la ficha.
 */
enum class Tone(
    val title: String,
    val from: Color,
    val to: Color,
    val light: Color,
    val dark: Color,
    val ink: Color = Color.White,
) {
    BLUE("Azul", Color(0xFF4F8BFF), Color(0xFF2456E6), Color(0xFF2456E6), Color(0xFF8FB4FF)),
    VIOLET("Violeta", Color(0xFF9B7BFF), Color(0xFF6B3FE0), Color(0xFF6B3FE0), Color(0xFFBBA4FF)),
    CYAN("Celeste", Color(0xFF22C3E6), Color(0xFF0A7FB0), Color(0xFF0A6E93), Color(0xFF6FD9F2)),
    GREEN("Verde", Color(0xFF2FCB8A), Color(0xFF0B8A5C), Color(0xFF0B7A52), Color(0xFF6FE0B0)),
    PINK("Rosa", Color(0xFFFF6FA8), Color(0xFFD92F78), Color(0xFFC02468), Color(0xFFFF9DC4)),
    ORANGE("Naranja", Color(0xFFFF9A45), Color(0xFFE5590A), Color(0xFFB04A06), Color(0xFFFFBD85)),
    AMBER("Ámbar", Color(0xFFFFCB45), Color(0xFFF5A100), Color(0xFF8A5700), Color(0xFFFFD36B), Color(0xFF4A2C00)),
    RED("Rojo", Color(0xFFFF6B6B), Color(0xFFD62B39), Color(0xFFC4252F), Color(0xFFFF9C9C)),
    SLATE("Gris azulado", Color(0xFF7D8CB0), Color(0xFF4B5A80), Color(0xFF4B5A80), Color(0xFFB4C0DE)),
    INDIGO("Índigo", Color(0xFF7A86FF), Color(0xFF4450D6), Color(0xFF4450D6), Color(0xFFAAB2FF)),
    LIME("Lima", Color(0xFFC3E455), Color(0xFF8FBF1F), Color(0xFF4F750A), Color(0xFFC4E577), Color(0xFF26380A)),
    CLAY("Arcilla", Color(0xFFDDA070), Color(0xFFA3603A), Color(0xFF8A5030), Color(0xFFE8BF9C)),
}

enum class ThemeMode(val title: String) { SYSTEM("Automático"), LIGHT("Claro"), DARK("Oscuro") }

/** Preferencias de apariencia, observables por Compose. */
object Appearance {
    private const val FILE = "apariencia"
    val accents = listOf(Tone.BLUE, Tone.VIOLET, Tone.CYAN, Tone.GREEN, Tone.PINK, Tone.ORANGE)

    var mode by mutableStateOf(ThemeMode.SYSTEM)
        private set
    var accent by mutableStateOf(Tone.BLUE)
        private set

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        mode = ThemeMode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: ThemeMode.SYSTEM
        accent = accents.firstOrNull { it.name == prefs.getString("accent", null) } ?: Tone.BLUE
    }

    fun choose(context: Context, newMode: ThemeMode = mode, newAccent: Tone = accent) {
        mode = newMode
        accent = newAccent
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("mode", newMode.name).putString("accent", newAccent.name).apply()
    }
}

val LocalDark = staticCompositionLocalOf { false }

/**
 * Relleno de botones cuando el color legible como texto no luce como relleno: el ámbar y el lima
 * tendrían que oscurecerse hasta parecer marrón u oliva.
 */
private val LocalFill = staticCompositionLocalOf<Pair<Color, Color>?> { null }

val accentFill: Color @Composable get() = LocalFill.current?.first ?: MaterialTheme.colorScheme.primary
val onAccentFill: Color @Composable get() = LocalFill.current?.second ?: MaterialTheme.colorScheme.onPrimary

val Outfit = FontFamily(
    Font(R.font.outfit_regular, FontWeight.Normal),
    Font(R.font.outfit_medium, FontWeight.Medium),
    Font(R.font.outfit_semibold, FontWeight.SemiBold),
    Font(R.font.outfit_bold, FontWeight.Bold),
)

/** Cifras de ancho fijo: las lecturas no saltan cuando cambian los números. */
val Digits = FontFamily(Font(R.font.mono_medium, FontWeight.Medium))

private val NightInk = Color(0xFF0C1122)
private val DayInk = Color(0xFF131A33)

private val lightBase = lightColorScheme(
    background = Color(0xFFF3F5FB), onBackground = DayInk,
    surface = Color(0xFFF3F5FB), onSurface = DayInk,
    surfaceVariant = Color(0xFFE6EAF6), onSurfaceVariant = Color(0xFF55608A),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFEBEFF9),
    surfaceContainerHighest = Color(0xFFE0E6F5), surfaceTint = Color.Transparent,
    outline = Color(0xFF7D88AE), outlineVariant = Color(0xFFDCE2F1),
    error = Color(0xFFC4252F), onError = Color.White,
    errorContainer = Color(0xFFFFE2E2), onErrorContainer = Color(0xFF7A0F18),
    inverseSurface = DayInk, inverseOnSurface = Color(0xFFF3F5FB),
)

private val darkBase = darkColorScheme(
    background = NightInk, onBackground = Color(0xFFEAEEFB),
    surface = NightInk, onSurface = Color(0xFFEAEEFB),
    surfaceVariant = Color(0xFF232C4A), onSurfaceVariant = Color(0xFFA2ADD0),
    surfaceContainerLowest = Color(0xFF090D1A), surfaceContainerLow = Color(0xFF151C33),
    surfaceContainer = Color(0xFF151C33), surfaceContainerHigh = Color(0xFF1F2843),
    surfaceContainerHighest = Color(0xFF2A3454), surfaceTint = Color.Transparent,
    outline = Color(0xFF6A76A0), outlineVariant = Color(0xFF28324F),
    error = Color(0xFFFF9C9C), onError = Color(0xFF4A060C),
    errorContainer = Color(0xFF5A1820), onErrorContainer = Color(0xFFFFDADA),
    inverseSurface = Color(0xFFEAEEFB), inverseOnSurface = NightInk,
)

private fun ColorScheme.tinted(tone: Tone, dark: Boolean): ColorScheme {
    val main = if (dark) tone.dark else tone.light
    val container = if (dark) lerp(tone.to, NightInk, .62f) else lerp(tone.light, Color.White, .87f)
    val onContainer = if (dark) lerp(tone.dark, Color.White, .55f) else lerp(tone.light, Color.Black, .35f)
    val onMain = if (dark) NightInk else Color.White
    return copy(
        primary = main, onPrimary = onMain, primaryContainer = container, onPrimaryContainer = onContainer,
        secondary = main, onSecondary = onMain, secondaryContainer = container, onSecondaryContainer = onContainer,
        tertiary = main, onTertiary = onMain,
        tertiaryContainer = if (dark) Color(0xFF1F2843) else Color(0xFFEBEFF9),
        onTertiaryContainer = onSurface, inversePrimary = if (dark) tone.light else tone.dark,
    )
}

private val typography = Typography().run {
    fun TextStyle.o(weight: FontWeight = fontWeight ?: FontWeight.Normal) =
        copy(fontFamily = Outfit, fontWeight = weight, letterSpacing = 0.sp)
    Typography(
        displayLarge = displayLarge.o(FontWeight.SemiBold), displayMedium = displayMedium.o(FontWeight.SemiBold),
        displaySmall = displaySmall.o(FontWeight.SemiBold), headlineLarge = headlineLarge.o(FontWeight.SemiBold),
        headlineMedium = headlineMedium.o(FontWeight.SemiBold), headlineSmall = headlineSmall.o(FontWeight.SemiBold),
        titleLarge = titleLarge.o(FontWeight.SemiBold), titleMedium = titleMedium.o(FontWeight.SemiBold),
        titleSmall = titleSmall.o(FontWeight.SemiBold), bodyLarge = bodyLarge.o(), bodyMedium = bodyMedium.o(),
        bodySmall = bodySmall.o(), labelLarge = labelLarge.o(FontWeight.Medium),
        labelMedium = labelMedium.o(FontWeight.Medium), labelSmall = labelSmall.o(FontWeight.Medium),
    )
}

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun isDarkNow(): Boolean = when (Appearance.mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun TodoTheme(dark: Boolean = isDarkNow(), accent: Tone = Appearance.accent, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(
            colorScheme = (if (dark) darkBase else lightBase).tinted(accent, dark),
            typography = typography, shapes = shapes, content = content,
        )
    }
}

/** Dentro de una herramienta, el acento pasa a ser el color de su categoría. */
@Composable
fun ToneTheme(tone: Tone, content: @Composable () -> Unit) {
    val fill = if (!LocalDark.current && tone.ink != Color.White) tone.from to tone.ink else null
    CompositionLocalProvider(LocalFill provides fill) {
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme.tinted(tone, LocalDark.current),
            typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, content = content,
        )
    }
}

@Composable
fun Tone.readable(): Color = if (LocalDark.current) dark else light
