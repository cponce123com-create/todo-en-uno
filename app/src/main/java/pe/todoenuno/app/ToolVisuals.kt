package pe.todoenuno.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pe.todoenuno.catalog.ToolCategory
import pe.todoenuno.catalog.ToolDefinition
import pe.todoenuno.design.IconTile
import pe.todoenuno.design.Ph
import pe.todoenuno.design.Tone

/** Icono y color de cada herramienta. El color es el de su categoría, salvo donde ayuda a distinguirla. */
object ToolVisuals {
    private val icons = mapOf(
        "flashlight" to Ph.flashlight, "calculator" to Ph.calculator, "converter" to Ph.swap, "stopwatch" to Ph.timer,
        "countdown" to Ph.hourglassMedium, "worldclock" to Ph.globeHemisphereWest, "audio" to Ph.headphones,
        "compass" to Ph.compass, "level" to Ph.angle, "qr" to Ph.qrCode, "password" to Ph.password,
        "recorder" to Ph.microphone, "currency" to Ph.currencyCircleDollar, "gps" to Ph.mapPin, "ruler" to Ph.ruler,
        "pomodoro" to Ph.brain, "text" to Ph.textAa, "color" to Ph.palette, "finance" to Ph.handCoins,
        "morse" to Ph.broadcast, "device" to Ph.deviceMobile, "mirror" to Ph.userFocus, "magnifier" to Ph.magnifyingGlassPlus,
        "qrscan" to Ph.scan, "sound" to Ph.speakerHigh, "metronome" to Ph.metronome, "age" to Ph.cake, "bmi" to Ph.scales,
        "network" to Ph.wifiHigh, "solar" to Ph.sunHorizon, "magnetic" to Ph.magnet, "tuner" to Ph.guitar,
        "distance" to Ph.path, "periodic" to Ph.atom, "physics" to Ph.flask, "triangles" to Ph.triangle, "labels" to Ph.tag,
        "laserlevel" to Ph.crosshairSimple, "2048" to Ph.gridFour, "breakout" to Ph.wall, "race" to Ph.carProfile, "llama" to Ph.horse, "hockey" to Ph.hockey,
        "snake" to Ph.waveSine, "blocks" to Ph.puzzlePiece, "mines" to Ph.bomb, "sudoku" to Ph.gridNine, "solitaire" to Ph.spade, "four" to Ph.circlesFour, "shooter" to Ph.rocketLaunch, "photopdf" to Ph.filePdf,
        "earthquakes" to Ph.pulse, "idvault" to Ph.identificationCard, "notes" to Ph.notePencil, "bible" to Ph.bookOpenText,
        "paintmix" to Ph.paintBrush, "constitution" to Ph.scroll, "weather" to Ph.cloudSun, "paranormal" to Ph.ghost,
        "recipes" to Ph.cookingPot, "sos" to Ph.siren, "reminders" to Ph.bellRinging, "lists" to Ph.listChecks,
        "expenses" to Ph.wallet, "docscan" to Ph.files, "signature" to Ph.signature, "photoshrink" to Ph.fileImage,
        "speedometer" to Ph.gauge, "taxes" to Ph.receipt, "dates" to Ph.calendarDots, "readaloud" to Ph.megaphoneSimple,
        "decide" to Ph.diceFive,
    )
    private val tones = mapOf("sos" to Tone.RED, "lists" to Tone.GREEN, "reminders" to Tone.VIOLET, "weather" to Tone.BLUE,
        "constitution" to Tone.CLAY, "recipes" to Tone.ORANGE, "readaloud" to Tone.PINK)

    fun hasIcon(id: String) = id in icons
    fun icon(id: String): Int = icons[id] ?: Ph.squaresFour
    fun tone(tool: ToolDefinition): Tone = tones[tool.id] ?: tone(tool.category)
    fun tone(category: ToolCategory): Tone = when (category) {
        ToolCategory.RAPIDAS -> Tone.AMBER
        ToolCategory.CALCULO -> Tone.BLUE
        ToolCategory.TIEMPO -> Tone.VIOLET
        ToolCategory.SENSORES -> Tone.CYAN
        ToolCategory.PRODUCTIVIDAD -> Tone.INDIGO
        ToolCategory.MULTIMEDIA -> Tone.PINK
        ToolCategory.UBICACION -> Tone.ORANGE
        ToolCategory.FINANZAS -> Tone.GREEN
        ToolCategory.SISTEMA -> Tone.SLATE
        ToolCategory.EDUCACION -> Tone.LIME
        ToolCategory.JUEGOS -> Tone.RED
        ToolCategory.PERSONAL -> Tone.AMBER
        ToolCategory.LECTURA -> Tone.CLAY
        ToolCategory.PERU -> Tone.RED
        ToolCategory.PARANORMAL -> Tone.VIOLET
    }
    fun icon(category: ToolCategory): Int = when (category) {
        ToolCategory.RAPIDAS -> Ph.lightning
        ToolCategory.CALCULO -> Ph.calculator
        ToolCategory.TIEMPO -> Ph.timer
        ToolCategory.SENSORES -> Ph.compass
        ToolCategory.PRODUCTIVIDAD -> Ph.files
        ToolCategory.MULTIMEDIA -> Ph.headphones
        ToolCategory.UBICACION -> Ph.mapPin
        ToolCategory.FINANZAS -> Ph.wallet
        ToolCategory.SISTEMA -> Ph.deviceMobile
        ToolCategory.EDUCACION -> Ph.graduationCap
        ToolCategory.JUEGOS -> Ph.gameController
        ToolCategory.PERSONAL -> Ph.notePencil
        ToolCategory.LECTURA -> Ph.bookOpenText
        ToolCategory.PERU -> Ph.pulse
        ToolCategory.PARANORMAL -> Ph.ghost
    }
}

@Composable
fun ToolIcon(tool: ToolDefinition, modifier: Modifier = Modifier, size: Dp = 52.dp) =
    IconTile(ToolVisuals.icon(tool.id), ToolVisuals.tone(tool), modifier, size)
