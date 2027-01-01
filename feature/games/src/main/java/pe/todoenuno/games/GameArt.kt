package pe.todoenuno.games

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import pe.todoenuno.design.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val Mint = Color(0xFF5BE38C)
internal val Gold = Color(0xFFFFCF4A)
internal val Coral = Color(0xFFFF6B7D)
internal val Sky = Color(0xFF6FD6FF)
internal val Lilac = Color(0xFFB99DFF)
internal val Tangerine = Color(0xFFFF9F52)
internal val Blue = Color(0xFF5B8CFF)
internal val Night = Color(0xFF0B1020)
/** Seis colores bien distintos entre sí para bloques y piezas. */
internal val Pieces = listOf(Coral, Tangerine, Gold, Mint, Sky, Lilac)

internal fun DrawScope.roundRect(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) =
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r))

internal fun polygon(vararg p: Float) = Path().apply {
    moveTo(p[0], p[1])
    for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1])
    close()
}

/** Bloque con luz arriba y sombra abajo. */
internal fun DrawScope.brick(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) {
    roundRect(lerp(color, Color.Black, .32f), x, y, w, h, r)
    roundRect(color, x, y, w, h * .88f, r)
    roundRect(Color.White.copy(alpha = .3f), x + w * .1f, y + h * .1f, w * .8f, h * .16f, r * .5f)
}

internal fun DrawScope.star(color: Color, x: Float, y: Float, r: Float, turn: Float = 0f) {
    val path = Path()
    for (i in 0 until 10) {
        val a = turn + i * PI.toFloat() / 5 - PI.toFloat() / 2
        val d = if (i % 2 == 0) r else r * .48f
        if (i == 0) path.moveTo(x + cos(a) * d, y + sin(a) * d) else path.lineTo(x + cos(a) * d, y + sin(a) * d)
    }
    path.close()
    drawPath(path, color)
}

internal fun DrawScope.coin(x: Float, y: Float, r: Float, turn: Float = 0f) {
    val squeeze = .35f + .65f * kotlin.math.abs(cos(turn))
    drawOval(Color(0xFFD98E00), Offset(x - r * squeeze, y - r), Size(r * 2 * squeeze, r * 2))
    drawOval(Gold, Offset(x - r * .8f * squeeze, y - r * .8f), Size(r * 1.6f * squeeze, r * 1.6f))
    drawOval(Color.White.copy(alpha = .55f), Offset(x - r * .45f * squeeze, y - r * .55f), Size(r * .35f * squeeze, r * .7f))
}

/** Nave del jugador; [r] es media envergadura. */
internal fun DrawScope.ship(x: Float, y: Float, r: Float, tilt: Float = 0f, flame: Float = 1f) {
    withTransform({ translate(x, y); rotate(tilt * 14f, Offset.Zero); scale(r * (1f - kotlin.math.abs(tilt) * .18f), r, Offset.Zero) }) {
        drawOval(Color(0xFFFFB13B), Offset(-.2f, .5f), Size(.4f, .55f + .35f * flame))
        drawOval(Color.White, Offset(-.1f, .55f), Size(.2f, .3f + .2f * flame))
        drawPath(polygon(-1f, .62f, -.3f, -.15f, 0f, .2f, .3f, -.15f, 1f, .62f, .34f, .56f, 0f, .72f, -.34f, .56f), Color(0xFF3F7DF0))
        drawPath(polygon(-1f, .62f, -.3f, -.15f, -.26f, .3f), Color(0xFF7DB4FF))
        drawPath(polygon(0f, -1.15f, .34f, .1f, .24f, .68f, -.24f, .68f, -.34f, .1f), Color(0xFFE9F2FF))
        drawPath(polygon(0f, -1.15f, .34f, .1f, .24f, .68f, 0f, .68f), Color(0xFFB9CDEE))
        drawOval(Color(0xFF15306E), Offset(-.15f, -.42f), Size(.3f, .52f))
        drawOval(Sky, Offset(-.1f, -.36f), Size(.14f, .26f))
        roundRect(Coral, -1.02f, .3f, .1f, .42f, .05f)
        roundRect(Coral, .92f, .3f, .1f, .42f, .05f)
    }
}

/** Auto visto desde atrás. [w] es el ancho y [bottom] la línea de las ruedas. */
internal fun DrawScope.drawCar(x: Float, bottom: Float, w: Float, color: Color, lean: Float = 0f, braking: Boolean = false, flame: Float = 0f) {
    withTransform({ translate(x, bottom); rotate(lean * 3f, Offset.Zero); scale(w, w, Offset.Zero) }) {
        drawOval(Color.Black.copy(alpha = .35f), Offset(-.56f, -.05f), Size(1.12f, .12f))
        roundRect(Color(0xFF15161F), -.47f, -.19f, .17f, .2f, .04f)
        roundRect(Color(0xFF15161F), .3f, -.19f, .17f, .2f, .04f)
        if (flame > 0) for (side in listOf(-.18f, .18f)) {
            drawOval(Color(0xFFFF8A2B), Offset(side - .07f, -.16f), Size(.14f, .2f + .16f * flame))
            drawOval(Color(0xFFFFF1B0), Offset(side - .035f, -.14f), Size(.07f, .12f + .08f * flame))
        }
        drawPath(polygon(-.3f + lean * .05f, -.68f, .3f + lean * .05f, -.68f, .4f, -.38f, -.4f, -.38f), lerp(color, Color.Black, .25f))
        drawPath(polygon(-.25f + lean * .05f, -.64f, .25f + lean * .05f, -.64f, .33f, -.41f, -.33f, -.41f), Color(0xFF1B2A4A))
        drawPath(polygon(-.25f + lean * .05f, -.64f, -.05f, -.64f, -.16f, -.41f, -.33f, -.41f), Color(0xFF5A79B5))
        roundRect(color, -.5f, -.42f, 1f, .3f, .09f)
        roundRect(Color.White.copy(alpha = .22f), -.46f, -.41f, .92f, .07f, .035f)
        roundRect(lerp(color, Color.Black, .55f), -.44f, -.17f, .88f, .08f, .03f)
        val lamp = if (braking) Color(0xFFFF3B3B) else Color(0xFFB3202C)
        roundRect(lamp, -.45f, -.33f, .18f, .09f, .03f)
        roundRect(lamp, .27f, -.33f, .18f, .09f, .03f)
        roundRect(Color(0xFFF2F4FA), -.12f, -.27f, .24f, .09f, .02f)
    }
}

/** La llama mira a la derecha; [x] es su borde izquierdo y [ground] la línea de las patas. Mide 17 × 19. */
internal fun DrawScope.llama(x: Float, ground: Float, run: Float, low: Boolean = false, air: Boolean = false) {
    val wool = Color(0xFFFFF4E0); val shade = Color(0xFFE3CDA8); val dark = Color(0xFF5B3A24)
    withTransform({ translate(x, ground + if (air) 0f else -kotlin.math.abs(sin(run)) * .7f) }) {
        val hip = if (low) -3.6f else -6.5f
        fun leg(at: Float, phase: Float, color: Color) {
            val swing = if (air) (if (at > 6) 2.6f else -2.6f) else sin(run + phase) * 2.5f
            val lift = if (air) -1.4f else -maxOf(0f, cos(run + phase)) * 1.3f
            drawLine(color, Offset(at, hip), Offset(at + swing, lift - .9f), 1.5f, StrokeCap.Round)
            drawLine(dark, Offset(at + swing, lift - .9f), Offset(at + swing + .5f, lift - .6f), 1.5f, StrokeCap.Round)
        }
        leg(3.4f, 2.6f, shade); leg(10.4f, 5.4f, shade)
        drawCircle(shade, 1.5f, Offset(.6f, hip - 4.2f))
        roundRect(wool, .6f, hip - 6f, 12f, 6.8f, 3.2f)
        leg(2.6f, 0f, wool); leg(9.6f, 3.1f, wool)
        // Manta andina sobre el lomo.
        roundRect(Color(0xFFD7263D), 3.2f, hip - 6.5f, 5.6f, 5.2f, 1f)
        roundRect(Gold, 3.2f, hip - 5.2f, 5.6f, .8f, 0f)
        roundRect(Color(0xFF1FA87A), 3.2f, hip - 3.9f, 5.6f, .8f, 0f)
        roundRect(Color(0xFF2E6BE6), 3.2f, hip - 2.6f, 5.6f, .7f, 0f)
        val headX = if (low) 15.2f else 13.6f
        val headY = if (low) hip - 5.4f else hip - 11.2f
        drawLine(wool, Offset(11f, hip - 3.8f), Offset(headX - .4f, headY + .6f), 3.3f, StrokeCap.Round)
        drawLine(Color(0xFFE84393), Offset(11.6f, hip - 5.4f).let { if (low) Offset(12.6f, hip - 5.6f) else it }, if (low) Offset(13f, hip - 3.1f) else Offset(13.9f, hip - 6.2f), .9f, StrokeCap.Round)
        drawPath(polygon(headX - 1.5f, headY - 1.4f, headX - 1.1f, headY - 4f, headX - .3f, headY - 1.5f), shade)
        drawPath(polygon(headX - .3f, headY - 1.4f, headX + .4f, headY - 3.9f, headX + .9f, headY - 1.4f), wool)
        roundRect(wool, headX - 2f, headY - 1.8f, 4.1f, 3.7f, 1.7f)
        roundRect(wool, headX + .2f, headY - .7f, 3.9f, 2.5f, 1.2f)
        drawCircle(dark, .42f, Offset(headX + .7f, headY - .5f))
        drawCircle(dark, .3f, Offset(headX + 3.7f, headY + .1f))
    }
}

internal fun DrawScope.cactus(x: Float, ground: Float, h: Float) {
    val green = Color(0xFF2E9E62); val light = Color(0xFF57C888)
    val w = h * .22f
    drawLine(green, Offset(x, ground), Offset(x, ground - h + w / 2), w, StrokeCap.Round)
    drawLine(green, Offset(x, ground - h * .36f), Offset(x - w * 1.25f, ground - h * .36f), w * .72f, StrokeCap.Round)
    drawLine(green, Offset(x - w * 1.25f, ground - h * .36f), Offset(x - w * 1.25f, ground - h * .64f), w * .72f, StrokeCap.Round)
    drawLine(green, Offset(x, ground - h * .5f), Offset(x + w * 1.25f, ground - h * .5f), w * .72f, StrokeCap.Round)
    drawLine(green, Offset(x + w * 1.25f, ground - h * .5f), Offset(x + w * 1.25f, ground - h * .8f), w * .72f, StrokeCap.Round)
    drawLine(light, Offset(x - w * .18f, ground - h * .08f), Offset(x - w * .18f, ground - h * .9f), w * .14f, StrokeCap.Round)
    drawCircle(Color(0xFFFF7EB0), w * .36f, Offset(x, ground - h - w * .05f))
}

internal fun DrawScope.rock(x: Float, ground: Float, w: Float, h: Float) {
    drawPath(polygon(x, ground, x + w * .1f, ground - h * .6f, x + w * .4f, ground - h, x + w * .78f, ground - h * .8f, x + w, ground), Color(0xFF7A6E86))
    drawPath(polygon(x + w * .1f, ground - h * .6f, x + w * .4f, ground - h, x + w * .5f, ground - h * .45f, x + w * .2f, ground - h * .2f), Color(0xFFA99DB6))
}

/** Cóndor: cuerpo oscuro, collar blanco y alas que baten con [flap]. */
internal fun DrawScope.condor(x: Float, y: Float, flap: Float) {
    val ink = Color(0xFF232033)
    val up = sin(flap) * 5f
    drawPath(polygon(x + 4f, y + 3.4f, x + 7.5f, y - up, x + 11f, y + 3.4f), Color(0xFF3B364F))
    roundRect(ink, x + 1.5f, y + 2.2f, 11.5f, 3.8f, 1.9f)
    drawPath(polygon(x + 11.5f, y + 3f, x + 15.5f, y + 1.9f, x + 15.5f, y + 5.4f), ink)
    drawCircle(Color.White, 1.4f, Offset(x + 2.6f, y + 3.5f))
    drawCircle(Color(0xFFD65A4A), 1.3f, Offset(x + 1.2f, y + 3.1f))
    drawPath(polygon(x + .4f, y + 2.6f, x - 1.3f, y + 3.9f, x + .6f, y + 4f), Gold)
    drawPath(polygon(x + 4.6f, y + 3.8f, x + 9.8f, y + 3.8f, x + 8.6f, y + 3.8f + up * 1.25f), ink)
}

/** Cordillera que se desplaza y se repite; [seed] cambia la silueta. */
internal fun DrawScope.ridge(color: Color, base: Float, peak: Float, step: Float, shift: Float, width: Float, seed: Int, snow: Boolean = false) {
    val first = kotlin.math.floor(shift / step).toInt() - 1
    val path = Path()
    val caps = Path()
    fun top(i: Int) = peak * (.55f + .45f * (((i * 37 + seed * 53) % 11 + 11) % 11) / 10f)
    var i = first
    path.moveTo(i * step - shift, base)
    while (i * step - shift < width + step) {
        val x = i * step - shift
        val h = top(i)
        path.lineTo(x + step * .5f, base - h)
        path.lineTo(x + step, base - h * .32f)
        if (snow && h > peak * .7f) {
            val k = .26f
            caps.moveTo(x + step * .5f, base - h)
            caps.lineTo(x + step * (.5f - .5f * k), base - h + h * .6f * k)
            caps.lineTo(x + step * .47f, base - h + h * .12f)
            caps.lineTo(x + step * .53f, base - h + h * .2f)
            caps.lineTo(x + step * (.5f + .5f * k), base - h + h * .68f * k)
            caps.close()
        }
        i++
    }
    path.lineTo(width + step * 2, base)
    path.close()
    drawPath(path, color)
    if (snow) drawPath(caps, Color.White.copy(alpha = .9f))
}

internal fun DrawScope.mine(x: Float, y: Float, r: Float) {
    for (i in 0 until 8) {
        val a = i * PI.toFloat() / 4
        drawLine(Color(0xFF1B2030), Offset(x, y), Offset(x + cos(a) * r, y + sin(a) * r), r * .22f, StrokeCap.Round)
    }
    drawCircle(Color(0xFF1B2030), r * .72f, Offset(x, y))
    drawCircle(Color.White.copy(alpha = .75f), r * .16f, Offset(x - r * .25f, y - r * .25f))
}

internal fun DrawScope.flagMark(x: Float, y: Float, r: Float) {
    drawLine(Color.White, Offset(x - r * .3f, y - r * .75f), Offset(x - r * .3f, y + r * .8f), r * .18f, StrokeCap.Round)
    drawPath(polygon(x - r * .25f, y - r * .8f, x + r * .7f, y - r * .35f, x - r * .25f, y + r * .1f), Coral)
}

/** Palo de la baraja centrado en (x, y), de altura aproximada 2r. */
internal fun DrawScope.suit(suit: Int, x: Float, y: Float, r: Float, color: Color) = withTransform({ translate(x, y); scale(r, r, Offset.Zero) }) {
    when (suit) {
        3 -> drawPath(polygon(0f, -1f, .72f, 0f, 0f, 1f, -.72f, 0f), color)
        1 -> drawPath(Path().apply {
            moveTo(0f, .95f)
            cubicTo(-1.5f, -.1f, -.85f, -1.15f, 0f, -.42f)
            cubicTo(.85f, -1.15f, 1.5f, -.1f, 0f, .95f)
            close()
        }, color)
        0 -> {
            drawPath(Path().apply {
                moveTo(0f, -1f)
                cubicTo(1.5f, .05f, .85f, 1.05f, 0f, .4f)
                cubicTo(-.85f, 1.05f, -1.5f, .05f, 0f, -1f)
                close()
            }, color)
            drawPath(polygon(0f, .2f, .34f, 1f, -.34f, 1f), color)
        }
        else -> {
            drawCircle(color, .44f, Offset(0f, -.5f))
            drawCircle(color, .44f, Offset(-.48f, .2f))
            drawCircle(color, .44f, Offset(.48f, .2f))
            drawPath(polygon(0f, -.1f, .32f, 1f, -.32f, 1f), color)
        }
    }
}

private val BlockArt = listOf(0 to 3, 1 to 3, 2 to 3, 0 to 2, 3 to 3, 4 to 3, 4 to 2, 3 to 2)

/** Portada dibujada de cada juego, sobre un lienzo de 125 × 100. */
@Composable
internal fun GameCover(info: GameInfo, modifier: Modifier = Modifier, rise: Float = .5f) {
    val ink = rememberInk()
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(lerp(info.sky, Color.White, .12f), info.ground)))
        val scale = maxOf(size.width / 125f, size.height / 100f)
        withTransform({ translate((size.width - 125 * scale) / 2, (size.height - 100 * scale) * rise); scale(scale, scale, Offset.Zero) }) { cover(info.id, ink) }
    }
}

private fun DrawScope.cover(id: String, ink: Ink) {
    fun text(text: String, x: Float, y: Float, size: Float, color: Color) = with(ink) { write(text, x, y, size, color) }
    when (id) {
        "snake" -> {
            for (i in 0 until 9) for (j in 0 until 7) if ((i + j) % 2 == 0) drawRect(Color.White.copy(alpha = .05f), Offset(i * 15f - 5, j * 15f), Size(15f, 15f))
            val body = Path().apply { moveTo(18f, 78f); lineTo(18f, 48f); lineTo(48f, 48f); lineTo(48f, 74f); lineTo(80f, 74f); lineTo(80f, 38f) }
            drawPath(body, Color(0xFF1C8F5A), style = Stroke(15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(body, Mint, style = Stroke(11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(Mint, 10f, Offset(80f, 34f))
            for (side in listOf(-4f, 4f)) { drawCircle(Color.White, 3f, Offset(80f + side, 31f)); drawCircle(Night, 1.5f, Offset(80f + side, 30f)) }
            drawCircle(Coral, 7f, Offset(104f, 22f)); drawCircle(Color.White.copy(alpha = .6f), 1.8f, Offset(101.5f, 19.5f))
            drawLine(Color(0xFF2E9E62), Offset(104f, 15f), Offset(108f, 11f), 2f, StrokeCap.Round)
        }
        "breakout" -> {
            for (row in 0 until 3) for (i in 0 until 6) if (row * 6 + i != 14 && row * 6 + i != 15) brick(Pieces[(row * 2 + i) % 6], 7f + i * 18.8f, 14f + row * 12f, 17f, 10f, 2.6f)
            for (i in 1..5) drawCircle(Color.White.copy(alpha = .08f * (6 - i)), 4f - i * .4f, Offset(60f - i * 4f, 54f + i * 5f))
            drawCircle(Color.White, 4.6f, Offset(60f, 54f))
            roundRect(Color(0xFFD14B93), 30f, 84f, 42f, 8f, 4f); roundRect(Color(0xFFFF8AC9), 30f, 84f, 42f, 6f, 3f)
        }
        "shooter" -> {
            for (i in 0 until 34) drawCircle(Color.White.copy(alpha = if (i % 3 == 0) .8f else .35f), if (i % 5 == 0) .9f else .5f, Offset((i * 47 + 11) % 125f, (i * 31 + 7) % 100f))
            drawCircle(Color(0xFF7A4BD6), 17f, Offset(104f, 20f)); drawCircle(Color(0xFFA57BF2), 13f, Offset(100f, 16f))
            drawOval(Color(0xFFE5C8FF).copy(alpha = .7f), Offset(80f, 15f), Size(48f, 9f), style = Stroke(1.8f))
            for (x in listOf(36f, 60f)) drawLine(Gold, Offset(x, 40f), Offset(x, 30f), 2f, StrokeCap.Round)
            foe(ShipGame.Foe.WAVER, 34f, 18f, 8f, 0f); foe(ShipGame.Foe.GUNNER, 62f, 15f, 8f, 0f)
            ship(48f, 66f, 19f)
        }
        "race" -> {
            drawCircle(Color(0xFFFFE08A), 20f, Offset(62f, 42f))
            ridge(Color(0xFF8A3A6B), 52f, 26f, 34f, 10f, 125f, 3); ridge(Color(0xFF4A235E), 54f, 15f, 22f, 4f, 125f, 7)
            drawRect(Color(0xFF3A8F5E), Offset(0f, 53f), Size(125f, 47f))
            drawPath(polygon(56f, 53f, 69f, 53f, 122f, 100f, 3f, 100f), Color(0xFF3C3A52))
            for (i in 0..3) { val y = 57f + i * i * 4.2f; val h = 2f + i * 2.4f; drawPath(polygon(62.5f - .4f - i * .5f, y, 62.5f + .4f + i * .5f, y, 62.5f + .8f + i * .6f, y + h, 62.5f - .8f - i * .6f, y + h), Color.White) }
            drawCar(84f, 70f, 15f, Blue); drawCar(50f, 94f, 42f, Color(0xFFE8304A), -.6f)
        }
        "llama" -> {
            drawCircle(Color(0xFFFFF0B3), 11f, Offset(104f, 20f))
            ridge(Color(0xFF6CA7C9), 72f, 46f, 42f, 12f, 125f, 2, true); ridge(Color(0xFF3F8F7A), 76f, 20f, 30f, 6f, 125f, 5)
            drawRect(Color(0xFFD9A35B), Offset(0f, 76f), Size(125f, 24f)); drawRect(Color(0xFF6DBB5A), Offset(0f, 75f), Size(125f, 5f))
            withTransform({ translate(24f, 60f); scale(2.3f, 2.3f, Offset.Zero) }) { llama(0f, 0f, 0f, air = true) }
            cactus(92f, 78f, 26f); coin(84f, 30f, 5f); coin(70f, 16f, 5f)
        }
        "hockey" -> {
            roundRect(Color(0xFFE9F5FF), 12f, 8f, 101f, 84f, 14f)
            drawLine(Coral, Offset(62.5f, 8f), Offset(62.5f, 92f), 2f); drawCircle(Blue, 15f, Offset(62.5f, 50f), style = Stroke(2f))
            mallet(32f, 60f, 14f, Color(0xFF2C7BE5)); mallet(95f, 36f, 14f, Color(0xFFE5344F)); puck(64f, 46f, 7f)
        }
        "2048" -> {
            listOf(2, 64, 512, 2048).forEachIndexed { i, value ->
                val x = 22f + i % 2 * 42f; val y = 9f + i / 2 * 42f
                roundRect(tileColor(value), x, y, 39f, 39f, 7f)
                text("$value", x + 19.5f, y + 19.5f, if (value > 999) 14f else 17f, if (value < 8) Color(0xFF5A4030) else Color.White)
            }
        }
        "blocks" -> {
            for (i in 0 until 5) for (j in 0 until 4) roundRect(Color.White.copy(alpha = .07f), 13f + i * 20f, 10f + j * 20f, 18.4f, 18.4f, 4f)
            BlockArt.forEachIndexed { i, (x, y) -> brick(Pieces[if (i < 4) 4 else 0], 13f + x * 20f, 10f + y * 20f, 18.4f, 18.4f, 4f) }
            listOf(1 to 0, 2 to 0, 3 to 0, 2 to 1).forEach { (x, y) -> brick(Gold, 13f + x * 20f, 4f + y * 20f, 18.4f, 18.4f, 4f) }
        }
        "mines" -> for (i in 0 until 5) for (j in 0 until 4) {
            val x = 14f + i * 20f; val y = 10f + j * 20f
            val open = (i + j * 2) % 5 in 1..2
            if (open) { roundRect(Color(0xFFDDEBEE), x, y, 18.4f, 18.4f, 4f); text("${1 + (i * j) % 3}", x + 9.2f, y + 9.2f, 13f, MineInk[(i * j) % 3]) }
            else { brick(Color(0xFF4FA9B0), x, y, 18.4f, 18.4f, 4f); if (i == 2 && j == 1) flagMark(x + 9f, y + 9f, 7f); if (i == 3 && j == 3) mine(x + 9.2f, y + 9f, 7f) }
        }
        "sudoku" -> {
            roundRect(Color(0xFFF7F3FF), 22.5f, 10f, 80f, 80f, 6f)
            val digits = "530070600"
            for (i in 0..8) for (j in 0..8) { val d = digits[(i * 4 + j * 7) % 9]; if (d != '0') text("$d", 26.9f + i * 8.9f, 14.5f + j * 8.9f, 7f, if ((i + j) % 4 == 0) Color(0xFF7A4BE0) else Color(0xFF2A2440)) }
            for (i in 1..8) { val w = if (i % 3 == 0) 1f else .3f; val at = 22.5f + i * 8.9f; drawLine(Color(0xFF6E5FA0), Offset(at, 10f), Offset(at, 90f), w); drawLine(Color(0xFF6E5FA0), Offset(22.5f, at - 12.5f), Offset(102.5f, at - 12.5f), w) }
        }
        "solitaire" -> listOf(Triple(-15f, 13 + 11, 40f), Triple(0f, 12, 61.5f), Triple(15f, 39, 83f)).forEach { (turn, card, x) ->
            withTransform({ rotate(turn, Offset(x, 110f)); translate(x - 18f, 22f) }) { drawCard(ink, card, 0f, 0f, 38f, 54f) }
        }
        else -> {
            roundRect(Color(0xFF2E6BE6), 12f, 12f, 101f, 78f, 8f)
            for (i in 0 until 5) for (j in 0 until 4) {
                val tint = when { j == 3 && i == 0 || j == 2 && i == 1 || j == 1 && i == 2 || j == 0 && i == 3 -> Gold; j == 3 || j == 2 && i > 1 && i < 4 -> Coral; else -> null }
                val at = Offset(23f + i * 19.7f, 22f + j * 19f)
                if (tint == null) drawCircle(Color(0xFF12306F), 8f, at) else disc(at.x, at.y, 8f, tint)
            }
        }
    }
}
