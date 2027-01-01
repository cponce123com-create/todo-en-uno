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
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.tan

// ---------- Carrera ----------

private class Mood(val high: Color, val low: Color, val far: Color, val near: Color, val grassA: Color, val grassB: Color, val sun: Color, val haze: Color)
private val Moods = listOf(
    Mood(Color(0xFF3C2A78), Color(0xFFFF9A62), Color(0xFF9A4674), Color(0xFF55295F), Color(0xFF3F8C5D), Color(0xFF378154), Color(0xFFFFE39A), Color(0xFFE58A6B)),
    Mood(Color(0xFF2F86D8), Color(0xFFBFE7F7), Color(0xFF7FA9C9), Color(0xFF4C8A78), Color(0xFF6DB854), Color(0xFF62AD4B), Color(0xFFFFFBE0), Color(0xFFB7DDEA)),
    Mood(Color(0xFF070B22), Color(0xFF2C3470), Color(0xFF262B58), Color(0xFF161A3A), Color(0xFF1E4A44), Color(0xFF1A423D), Color(0xFFF1F3FF), Color(0xFF2A3168)),
)
private val CarTints = listOf(Color(0xFF3F7DF0), Gold, Mint, Color(0xFFE9EDF7), Color(0xFFB06BFF))

@Composable
internal fun RaceScreen(play: Play) {
    val sparks = remember { Sparks() }
    val ink = rememberInk()
    var game by remember { mutableStateOf<RaceGame?>(null) }
    val keys = remember { IntArray(2) }
    val road = remember { Road() }
    var nitro by remember { mutableIntStateOf(100) }
    fun steer() { game?.steer = (keys[1] - keys[0]).toFloat() }
    GameLoop(play) { dt ->
        val g = game ?: return@GameLoop
        g.step(dt); sparks.step(dt)
        g.events.forEach { e ->
            play.react(e)
            when (e.kind) { GameEvent.Kind.HURT -> sparks.jolt(1.6f); GameEvent.Kind.SPECIAL -> sparks.say("¡Control! +tiempo", 0f, 0f, Gold); GameEvent.Kind.PICKUP -> sparks.say("Adelantado +50", 0f, 0f, Color.White); else -> Unit }
        }
        g.events.clear()
        play.score = g.score; play.lives = g.time.toInt(); play.level = (g.speed / RaceGame.MAX * 220).toInt(); nitro = (g.nitro * 20).toInt() * 5
        if (g.over) play.finish(false, "Se acabó el tiempo", "${g.score} puntos · ${g.passed} autos · ${"%.1f".format(g.distance / RaceGame.SEGMENT / 100)} km")
    }
    GameStage(play, { game = RaceGame(); keys.fill(0); play.score = 0; play.lives = 42; sparks.clear() },
        hud = { HudStat("Tiempo") { "${play.lives}" }; HudStat("Puntos") { "${play.score}" }; HudStat("km/h") { "${play.level}" } },
        left = {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                HoldButton(Ph.arrowLeft, "Girar a la izquierda", play.running, size = 88.dp) { keys[0] = if (it) 1 else 0; steer() }
                HoldButton(Ph.arrowRight, "Girar a la derecha", play.running, size = 88.dp) { keys[1] = if (it) 1 else 0; steer() }
            }
        },
        right = {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                HoldButton(Ph.arrowDown, "Freno", play.running, size = 70.dp, label = "Freno") { game?.braking = it }
                HoldButton(Ph.lightning, "Turbo", play.running, size = 92.dp, color = if (nitro >= 15) play.info.accent else Color(0xFF7A6E5A), ink = play.info.ink, label = "Turbo $nitro %") { game?.boosting = it }
            }
        }) {
        Canvas(Modifier.fillMaxSize()) {
            play.frame
            val g = game ?: return@Canvas
            val jolt = sparks.offset * (size.height / 260f)
            withTransform({ translate(jolt.x, jolt.y) }) { with(road) { draw(g, play.frame) } }
            val y = size.height * .3f
            if (g.countdown > 0) write(ink, "${kotlin.math.ceil(g.countdown).toInt()}", size.width / 2, size.height * .36f, size.height * .3f, Color.White)
            withTransform({ translate(size.width / 2, y); scale(size.height / 100f, size.height / 100f, Offset.Zero) }) { with(sparks) { draw(ink, 7f) } }
        }
    }
}

/** Dibuja la carretera tramo a tramo, desde el más cercano al horizonte, y después los objetos de lejos a cerca. */
private class Road {
    private val xs = FloatArray(VIEW + 1); private val ys = FloatArray(VIEW + 1); private val ws = FloatArray(VIEW + 1); private val clip = FloatArray(VIEW + 1)
    private val quad = Path()

    private fun DrawScope.strip(color: Color, x1: Float, y1: Float, w1: Float, x2: Float, y2: Float, w2: Float) {
        quad.rewind()
        quad.moveTo(x1 - w1, y1); quad.lineTo(x2 - w2, y2); quad.lineTo(x2 + w2, y2); quad.lineTo(x1 + w1, y1); quad.close()
        drawPath(quad, color)
    }

    fun DrawScope.draw(g: RaceGame, frame: Int) {
        val mood = Moods[g.checkpoints % Moods.size]
        val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(0f to mood.high, .62f to mood.low), Offset(-20f, -20f), Size(w + 40f, h + 40f))
        val horizon = h * .5f
        drawCircle(mood.sun.copy(alpha = .25f), h * .2f, Offset(w * .7f - g.heading * w * .006f % w, horizon - h * .17f)); drawCircle(mood.sun, h * .13f, Offset(w * .7f - g.heading * w * .006f % w, horizon - h * .17f))
        ridge(mood.far, horizon + h * .1f, h * .36f, h * .42f, g.heading * h * .03f, w, 3, g.checkpoints % 3 == 1)
        ridge(mood.near, horizon + h * .12f, h * .2f, h * .3f, g.heading * h * .07f, w, 7)
        drawRect(mood.grassB, Offset(-20f, horizon + h * .08f), Size(w + 40f, h))

        val base = g.segment(g.z)
        val inside = (g.z.mod(RaceGame.TRACK) - base * RaceGame.SEGMENT) / RaceGame.SEGMENT
        val camera = g.heightAt(g.z + RaceGame.AHEAD) + CAMERA
        var x = 0f
        var dx = -g.curve[base] * inside
        for (n in 0..VIEW) {
            val i = (base + n) % RaceGame.SEGMENTS
            val depth = ((n - inside) * RaceGame.SEGMENT).coerceAtLeast(NEAR)
            val scale = LENS / depth
            xs[n] = w / 2 + (x - g.x * HALF) * scale * h / 2
            ys[n] = horizon - (g.hill[i] - camera) * scale * h / 2
            ws[n] = HALF * scale * h / 2
            dx += g.curve[i]
            x += dx
        }
        var top = h + 20f
        var from = 0
        for (n in 0 until VIEW) {
            clip[n] = top
            val y2 = ys[n + 1]
            // Detrás de una cuesta no se ve nada; a lo lejos, los tramos de menos de un píxel se juntan en uno.
            if (y2 >= top) { from = n + 1; continue }
            if (top - y2 < 1.5f && n < VIEW - 1) continue
            val a = from; val y1 = ys[a]
            from = n + 1
            val i = base + n
            val band = (i / 3) % 2 == 0
            val fog = (n / VIEW.toFloat()).let { it * it * .8f }
            fun mist(c: Color) = lerp(c, mood.haze, fog)
            drawRect(mist(if (band) mood.grassA else mood.grassB), Offset(-20f, y2), Size(w + 40f, maxOf(y1, top) - y2 + 1f))
            strip(mist(if (band) Color(0xFFE9EDF7) else Color(0xFFD9363E)), xs[a], y1 + 1f, ws[a] * 1.13f, xs[n + 1], y2, ws[n + 1] * 1.13f)
            strip(mist(if (band) Color(0xFF4A4860) else Color(0xFF454359)), xs[a], y1 + 1f, ws[a], xs[n + 1], y2, ws[n + 1])
            if (band && n < 110) for (lane in listOf(-.33f, .33f)) strip(mist(Color.White), xs[a] + ws[a] * lane, y1, ws[a] * .018f, xs[n + 1] + ws[n + 1] * lane, y2, ws[n + 1] * .018f)
            if (i % RaceGame.CHECKPOINT in 0..1 && (i > 1 || g.distance > RaceGame.TRACK / 2)) strip(Color.White, xs[a], y1, ws[a], xs[n + 1], y2, ws[n + 1])
            top = y2
        }
        clip[VIEW] = top

        val near = g.cars.mapNotNull { car -> g.gap(car.z).let { gap -> val depth = gap + RaceGame.AHEAD; if (depth > NEAR * 1.2f && depth < (VIEW - 2) * RaceGame.SEGMENT) car to depth else null } }.sortedByDescending { it.second }
        var next = 0
        for (n in VIEW - 2 downTo 1) {
            val i = (base + n) % RaceGame.SEGMENTS
            while (next < near.size && (near[next].second / RaceGame.SEGMENT + inside).toInt() >= n) {
                val (car, depth) = near[next++]
                val at = (depth / RaceGame.SEGMENT + inside).coerceIn(0f, VIEW - 1f)
                val a = at.toInt(); val t = at - a
                val cy = ys[a] + (ys[a + 1] - ys[a]) * t; val cw = ws[a] + (ws[a + 1] - ws[a]) * t; val cx = xs[a] + (xs[a + 1] - xs[a]) * t
                clipRect(-20f, -20f, w + 20f, clip[a].coerceAtLeast(0f) + 1f) { drawCar(cx + car.x * cw, cy, cw * .36f, CarTints[car.tint]) }
            }
            if (i % 9 == 0 && n in 4..129) {
                val side = if (i % 18 == 0) -1f else 1f
                val r = ws[n]
                val cx = xs[n] + side * r * (1.5f + (i * 7 % 5) * .22f)
                val tall = r * (.75f + (i * 13 % 7) * .09f)
                if (cx > -r && cx < w + r && tall > 2f) clipRect(-20f, -20f, w + 20f, clip[n].coerceAtLeast(0f) + 1f) { roadside(i, cx, ys[n], tall, mood, n / VIEW.toFloat()) }
            }
            if (i % RaceGame.CHECKPOINT == 0 && (i > 0 || g.distance > RaceGame.TRACK / 2)) clipRect(-20f, -20f, w + 20f, clip[n].coerceAtLeast(0f) + 1f) {
                val r = ws[n]; val y = ys[n]
                for (side in listOf(-1.2f, 1.2f)) drawRect(Color(0xFFE9EDF7), Offset(xs[n] + side * r - r * .035f, y - r * 1.15f), Size(r * .07f, r * 1.15f))
                drawRect(Color(0xFFD9363E), Offset(xs[n] - r * 1.25f, y - r * 1.35f), Size(r * 2.5f, r * .3f))
                for (k in 0 until 10) drawRect(Color.White, Offset(xs[n] - r * 1.25f + k * r * .25f, y - r * (if (k % 2 == 0) 1.35f else 1.2f)), Size(r * .25f, r * .15f))
            }
        }
        // El jugador siempre va en el mismo lugar de la pantalla.
        val share = g.speed / RaceGame.MAX
        val shake = if (abs(g.x) > 1.05f && share > .05f) sin(frame * 1.9f) * h * .006f else sin(frame * .9f) * h * .0012f * share
        drawCar(w / 2, h * .955f + shake, h * .36f, Color(0xFFE8304A), g.lean * share.coerceAtMost(1f), g.braking, if (g.burning) .6f + .4f * abs(sin(frame * .9f)) else 0f)
    }

    private fun DrawScope.roadside(i: Int, x: Float, y: Float, tall: Float, mood: Mood, far: Float) {
        val fog = far * far * .8f
        fun mist(c: Color) = lerp(c, mood.haze, fog)
        when (i / 9 % 4) {
            0, 2 -> {
                drawRect(mist(Color(0xFF6B4A35)), Offset(x - tall * .04f, y - tall * .35f), Size(tall * .08f, tall * .35f))
                drawPath(polygon(x, y - tall * 1.3f, x - tall * .3f, y - tall * .3f, x + tall * .3f, y - tall * .3f), mist(Color(0xFF1E6B4B)))
                drawPath(polygon(x, y - tall * 1.3f, x - tall * .3f, y - tall * .3f, x - tall * .04f, y - tall * .3f), mist(Color(0xFF2F8A61)))
            }
            1 -> { drawCircle(mist(Color(0xFF2E7D4F)), tall * .2f, Offset(x - tall * .14f, y - tall * .14f)); drawCircle(mist(Color(0xFF3C9A63)), tall * .24f, Offset(x + tall * .1f, y - tall * .18f)) }
            else -> cactus(x, y, tall * .7f)
        }
    }

    companion object {
        const val VIEW = 150
        const val CAMERA = 1050f
        const val HALF = 2100f
        const val NEAR = 260f
        val LENS = 1f / tan(Math.toRadians(50.0)).toFloat()
    }
}

// ---------- Llama ----------

@Composable
internal fun LlamaScreen(play: Play) {
    val area = remember { Area() }
    val sparks = remember { Sparks() }
    val ink = rememberInk()
    var game by remember { mutableStateOf<LlamaGame?>(null) }
    val clock = remember { FloatArray(1) }
    var coins by remember { mutableIntStateOf(0) }
    GameLoop(play) { dt ->
        val g = game ?: return@GameLoop
        clock[0] += dt * g.speed / 7.5f
        g.step(dt); sparks.step(dt)
        g.events.forEach { e ->
            play.react(e)
            when (e.kind) { GameEvent.Kind.PICKUP -> sparks.burst(e.x, GROUND - e.y, Gold, 6, 22f, 1f); GameEvent.Kind.HURT -> { sparks.burst(e.x, GROUND - e.y, Color.White, 18, 46f); sparks.jolt(1.3f) }
                GameEvent.Kind.TICK -> sparks.burst(e.x + 8f, GROUND, Color(0xFFE8C48A), 5, 16f, 1f); else -> Unit }
        }
        g.events.clear()
        play.score = g.score; play.lives = g.lives; coins = g.purse
        if (g.over) play.finish(false, "¡Buena carrera!", "${g.score} puntos · ${(g.traveled / 10).toInt()} m · ${g.purse} monedas")
    }
    GameStage(play, { game = LlamaGame(100f / area.ratio.coerceIn(.3f, 1f)).also { play.lives = it.lives }; clock[0] = 0f; play.score = 0; coins = 0; sparks.clear() },
        hud = { HudStat("Puntos") { "${play.score}" }; HudStat("Monedas") { "$coins" }; HudLives(play) },
        left = { HoldButton(Ph.arrowDown, "Agacharse", play.running, size = 96.dp, label = "Agacharse") { game?.crouching = it } },
        right = { HoldButton(Ph.arrowUp, "Saltar", play.running, size = 108.dp, color = play.info.accent, ink = play.info.ink, label = "Saltar") { if (it) game?.jump() else game?.releaseJump() } }) {
        Canvas(Modifier.fillMaxSize().measured(area).pointerInput(play.running) {
            // Tocar en cualquier parte también salta; deslizar hacia abajo agacha.
            if (play.running) awaitEachGesture {
                val down = awaitFirstDown()
                game?.jump()
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    if (change.position.y - down.position.y > 40.dp.toPx()) game?.crouching = true
                }
                game?.releaseJump(); game?.crouching = false
            }
        }) {
            play.frame
            val g = game ?: return@Canvas
            val w = g.width
            // El día avanza con la distancia: mañana, tarde y noche.
            val day = (g.traveled / 2600f) % 3f
            val from = Skies[day.toInt()]; val to = Skies[(day.toInt() + 1) % 3]
            val mix = ((day % 1f) * 4f - 3f).coerceIn(0f, 1f)
            drawRect(Brush.verticalGradient(listOf(lerp(from.first, to.first, mix), lerp(from.second, to.second, mix))))
            world(100f, w, sparks.offset) {
                val far = g.traveled
                drawCircle(Color(0xFFFFF2BD), 8f, Offset(w * .78f, 24f))
                for (i in 0..4) { val x = ((i * 61f - far * .06f) % (w + 50f) + w + 50f) % (w + 50f) - 30f; val y = 15f + i * 13 % 20; drawCircle(Color.White.copy(alpha = .5f), 4.5f, Offset(x, y)); drawCircle(Color.White.copy(alpha = .5f), 6f, Offset(x + 6f, y - 2f)); drawCircle(Color.White.copy(alpha = .5f), 4f, Offset(x + 12f, y)) }
                ridge(Color(0xFF6FA3C4), GROUND + 2f, 50f, 54f, far * .1f, w, 2, true)
                ridge(Color(0xFF4D9383), GROUND + 2f, 27f, 38f, far * .24f, w, 5)
                drawRect(Color(0xFFC98F4E), Offset(-5f, GROUND), Size(w + 10f, 100f - GROUND + 8f))
                drawRect(Color(0xFF6FBD5B), Offset(-5f, GROUND - .8f), Size(w + 10f, 4f))
                for (i in 0..(w / 13f).toInt() + 1) { val x = i * 13f - far % 13f; drawOval(Color(0xFFB57B3E), Offset(x, GROUND + 7f + i * 5 % 9), Size(5f, 1.5f)); drawLine(Color(0xFF55A345), Offset(x + 6f, GROUND - .6f), Offset(x + 7f, GROUND - 2.6f), .7f, StrokeCap.Round) }
                g.coins.forEach { coin(it.x, GROUND - it.y, 2.8f, clock[0] * .35f) }
                g.obstacles.forEach { o ->
                    when (o.block) {
                        LlamaGame.Block.ROCK -> rock(o.x, GROUND + 1f, o.block.w, o.block.h + 1f)
                        LlamaGame.Block.CACTUS -> cactus(o.x + o.block.w / 2, GROUND + 1f, o.block.h)
                        LlamaGame.Block.FENCE -> { for (k in 0..3) roundRect(Color(0xFF8A5A34), o.x + k * 5.6f, GROUND - o.block.h, 2.4f, o.block.h + 1f, .8f); roundRect(Color(0xFFB07A48), o.x - .8f, GROUND - o.block.h * .8f, o.block.w + 1f, 1.9f, .6f); roundRect(Color(0xFFB07A48), o.x - .8f, GROUND - o.block.h * .4f, o.block.w + 1f, 1.9f, .6f) }
                        LlamaGame.Block.CONDOR -> condor(o.x, GROUND - o.block.from - o.block.h + 1f, clock[0] * .8f)
                    }
                }
                drawOval(Color.Black.copy(alpha = .18f), Offset(LlamaGame.X + 1f + g.y * .1f, GROUND - .6f), Size((14f - g.y * .2f).coerceAtLeast(4f), 2f))
                if (g.safe <= 0 || (g.safe * 11).toInt() % 2 == 0) llama(LlamaGame.X, GROUND - g.y, clock[0], g.low, !g.grounded)
                with(sparks) { draw(ink) }
            }
        }
    }
}
private const val GROUND = 74f
private val Skies = listOf(Color(0xFF2E8FD0) to Color(0xFFBDE9F2), Color(0xFF6A3E9C) to Color(0xFFFFB27A), Color(0xFF0E1540) to Color(0xFF4B5AA8))
