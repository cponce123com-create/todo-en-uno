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
import kotlin.math.abs
import kotlin.math.sin

/** Mide el tablero para crear el mundo con la proporción exacta de la pantalla. */
@Stable
internal class Area { var size by mutableStateOf(IntSize(360, 560)); val ratio get() = size.height / size.width.coerceAtLeast(1).toFloat() }
internal fun Modifier.measured(area: Area) = onSizeChanged { if (it.width > 0 && it.height > 0) area.size = it }

// ---------- Serpiente ----------

@Composable
internal fun SnakeScreen(play: Play) {
    val area = remember { Area() }
    val sparks = remember { Sparks() }
    val ink = rememberInk()
    var wrap by remember { mutableStateOf(play.store.option("snake", 0) == 1) }
    var game by remember { mutableStateOf<SnakeGame?>(null) }
    val timer = remember { FloatArray(2) }
    var turbo by remember { mutableStateOf(false) }
    fun turn(direction: Direction) { if (play.running && game?.turn(direction) == true) play.play(Sound.TICK) }
    GameLoop(play) { dt ->
        val g = game ?: return@GameLoop
        timer[0] += dt; timer[1] += dt
        sparks.step(dt)
        val wait = g.interval * if (turbo) .5f else 1f
        if (timer[0] >= wait) {
            timer[0] = (timer[0] - wait).coerceAtMost(wait)
            val gained = g.step()
            if (gained > 0) {
                val head = g.body.first()
                sparks.burst(head.x + .5f, head.y + .5f, if (gained > 10) Gold else Coral, 12, 6f, .16f)
                sparks.say("+$gained", head.x + .5f, head.y - .2f, if (gained > 10) Gold else Color.White)
                play.play(if (gained > 10) Sound.LEVEL else Sound.PICKUP); play.tap()
                play.score = g.score
            }
            if (g.over) { if (g.lost) { sparks.jolt(.25f); play.play(Sound.HURT) }; play.finish(g.won, if (g.won) "¡Llenaste el tablero!" else "Fin de la partida", "${g.score} puntos · ${g.eaten} ${if (g.eaten == 1) "manzana" else "manzanas"}") }
        }
    }
    GameStage(play, {
        val columns = 14
        game = SnakeGame(columns, (columns * area.ratio).toInt().coerceIn(12, 28), wrap)
        timer.fill(0f); play.score = 0; sparks.clear()
    }, hud = { HudStat("Puntos") { "${play.score}" }; HudStat("Récord") { "${maxOf(play.best, play.score)}" } },
        options = { MenuChoice(play, listOf(false, true), wrap, { if (it) "Sin paredes" else "Con paredes" }) { wrap = it; play.store.setOption("snake", if (it) 1 else 0) } },
        left = { DirectionPad(play) { turn(it) } },
        right = { HoldButton(Ph.lightning, "Turbo", play.running, size = 92.dp, color = play.info.accent, ink = play.info.ink, label = "Turbo") { turbo = it } }) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 6.dp).measured(area).swipes(play.running) { turn(it) }) {
            play.frame
            val g = game ?: return@Canvas
            world(g.height.toFloat(), g.width.toFloat(), sparks.offset) {
                roundRect(Color(0xFF0A2A26), -.15f, -.15f, g.width + .3f, g.height + .3f, .6f)
                for (x in 0 until g.width) for (y in 0 until g.height) if ((x + y) % 2 == 0) drawRect(Color.White.copy(alpha = .035f), Offset(x.toFloat(), y.toFloat()), Size(1f, 1f))
                drawRoundRect(if (g.wrap) Mint.copy(alpha = .25f) else Mint.copy(alpha = .8f), Offset(-.15f, -.15f), Size(g.width + .3f, g.height + .3f), CornerRadius(.6f), style = Stroke(if (g.wrap) .06f else .14f))
                val beat = 1f + sin(timer[1] * 5f) * .07f
                val fx = g.food.x + .5f; val fy = g.food.y + .5f
                drawCircle(Coral.copy(alpha = .2f), .62f * beat, Offset(fx, fy))
                drawCircle(Coral, .38f * beat, Offset(fx, fy + .03f)); drawCircle(Color.White.copy(alpha = .6f), .09f, Offset(fx - .14f, fy - .12f))
                drawLine(Mint, Offset(fx, fy - .32f), Offset(fx + .17f, fy - .5f), .1f, StrokeCap.Round)
                g.bonus?.let { star(Gold, it.x + .5f, it.y + .5f, .55f * beat, timer[1] * 2f); write(ink, "${20 + g.bonusSteps}", it.x + .5f, it.y - .35f, .6f, Gold) }
                val t = (timer[0] / (g.interval * if (turbo) .5f else 1f)).coerceIn(0f, 1f)
                snake(g, t)
                with(sparks) { draw(ink, .9f) }
            }
        }
    }
}
internal fun DrawScope.write(ink: Ink, text: String, x: Float, y: Float, size: Float, color: Color) = with(ink) { write(text, x, y, size, color) }

private fun DrawScope.snake(g: SnakeGame, t: Float) {
    fun center(p: GridPoint) = Offset(p.x + .5f, p.y + .5f)
    // Entre casillas contiguas se une con una línea; al cruzar un borde, cada mitad sale por su lado.
    fun link(from: GridPoint, to: GridPoint, color: Color, width: Float, share: Float = 1f) {
        val dx = to.x - from.x; val dy = to.y - from.y
        if (abs(dx) + abs(dy) <= 1) drawLine(color, center(from), center(from) + Offset(dx * share, dy * share), width, StrokeCap.Round)
        else {
            val step = Offset(if (dx == 0) 0f else if (dx > 0) -1f else 1f, if (dy == 0) 0f else if (dy > 0) -1f else 1f)
            drawLine(color, center(from), center(from) + step * share, width, StrokeCap.Round)
            drawLine(color, center(to) - step, center(to) - step * (1f - share), width, StrokeCap.Round)
        }
    }
    val body = g.body
    clipRect(0f, 0f, g.width.toFloat(), g.height.toFloat()) {
        for (pass in 0..1) {
            val grow = if (pass == 0) .16f else 0f
            for (i in body.size - 1 downTo 1) {
                val along = i / body.size.toFloat()
                val color = if (pass == 0) Color(0xFF12704A) else lerp(Mint, Color(0xFF2BA56B), along)
                val width = .74f - along * .2f + grow
                if (i == 1) link(body[1], body[0], color, width, t) else link(body[i], body[i - 1], color, width)
            }
            // La cola se recoge mientras la cabeza avanza.
            val last = body.last()
            if (g.released != last) link(last, g.released, if (pass == 0) Color(0xFF12704A) else Color(0xFF2BA56B), .54f + grow, 1f - t)
        }
        val neck = body[1]; val head = body[0]
        val d = Offset(g.direction.dx.toFloat(), g.direction.dy.toFloat())
        val at = center(head) - d * (1f - t)
        drawCircle(Color(0xFF12704A), .52f, at); drawCircle(if (g.lost) Color(0xFF9FB7A8) else Mint, .45f, at)
        val across = Offset(-d.y, d.x)
        for (side in listOf(-1f, 1f)) {
            val eye = at + d * .14f + across * (.2f * side)
            drawCircle(Color.White, .15f, eye); drawCircle(Night, .08f, eye + d * .05f)
        }
        if (neck == head) return@clipRect
    }
}

// ---------- Rompebloques ----------

@Composable
internal fun BricksScreen(play: Play) {
    val area = remember { Area() }
    val sparks = remember { Sparks() }
    val ink = rememberInk()
    var game by remember { mutableStateOf<BricksGame?>(null) }
    var held by remember { mutableStateOf(true) }
    var laser by remember { mutableStateOf(false) }
    val trail = remember { ArrayDeque<Offset>() }
    val push = remember { IntArray(2) }
    fun steer() { game?.push = push[1] - push[0] }
    GameLoop(play) { dt ->
        val g = game ?: return@GameLoop
        g.step(dt); sparks.step(dt)
        g.balls.forEach { trail.addLast(Offset(it.x, it.y)) }
        while (trail.size > 14 * g.balls.size.coerceAtLeast(1)) trail.removeFirst()
        g.events.forEach { e ->
            play.react(e)
            when (e.kind) {
                GameEvent.Kind.BREAK -> sparks.burst(e.x, e.y, Pieces[e.tint], 9)
                GameEvent.Kind.HURT -> { sparks.jolt(); trail.clear() }
                GameEvent.Kind.LEVEL -> { sparks.say("Nivel ${g.level}", 50f, e.y, Gold); trail.clear() }
                GameEvent.Kind.PICKUP -> sparks.burst(e.x, e.y, Gold, 14)
                else -> Unit
            }
        }
        g.events.clear()
        play.score = g.score; play.lives = g.lives; play.level = g.level; held = g.held; laser = g.laser > 0
        if (g.over) play.finish(false, "Fin de la partida", "${g.score} puntos · nivel ${g.level}")
    }
    GameStage(play, { game = BricksGame(100f * area.ratio.coerceIn(.95f, 2.2f)).also { play.lives = it.lives }; play.score = 0; play.level = 1; push.fill(0); trail.clear(); sparks.clear() },
        hud = { HudStat("Nivel") { "${play.level}" }; HudStat("Puntos") { "${play.score}" }; HudLives(play) },
        left = {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                HoldButton(Ph.arrowLeft, "Mover a la izquierda", play.running) { push[0] = if (it) 1 else 0; steer() }
                HoldButton(Ph.arrowRight, "Mover a la derecha", play.running) { push[1] = if (it) 1 else 0; steer() }
            }
        },
        right = { TapButton(if (laser && !held) Ph.lightning else Ph.arrowUp, if (laser && !held) "Disparar láser" else "Lanzar la bola", play.running && (held || laser), size = 92.dp, color = play.info.accent, ink = play.info.ink, repeat = 120) { game?.act() } }) {
        Canvas(Modifier.fillMaxSize().measured(area).drags(play.running, { tap -> if (tap) game?.act() }) { _, delta -> game?.let { it.moveTo(it.paddle + delta.x / size.width * 125f) } }) {
            play.frame
            val g = game ?: return@Canvas
            world(g.height, shift = sparks.offset) {
                g.bricks.forEach { b ->
                    brick(Pieces[b.tint], b.x, b.y, BricksGame.BRICK_W, BricksGame.BRICK_H, 1.2f)
                    if (b.hits > 1) drawRoundRect(Color.White.copy(alpha = if (b.hits > 2) .95f else .55f), Offset(b.x + .5f, b.y + .5f), Size(BricksGame.BRICK_W - 1f, BricksGame.BRICK_H - 1.4f), CornerRadius(.9f), style = Stroke(.5f))
                }
                trail.forEachIndexed { i, p -> val k = i / trail.size.toFloat(); drawCircle(Color.White.copy(alpha = k * .22f), BricksGame.R * k, p) }
                g.shots.forEach { drawLine(Coral, Offset(it.x, it.y), Offset(it.x, it.y + 4f), .9f, StrokeCap.Round) }
                g.drops.forEach { gift(ink, it.power, it.x, it.y) }
                val w = g.half * 2
                roundRect(Color(0xFFC23E88), g.paddle - g.half, g.paddleY, w, BricksGame.PADDLE_H, 1.4f)
                roundRect(play.info.accent, g.paddle - g.half, g.paddleY, w, BricksGame.PADDLE_H * .75f, 1.1f)
                if (g.laser > 0) for (side in listOf(-1, 1)) roundRect(Coral, g.paddle + side * (g.half - 1.5f) - .8f, g.paddleY - 1.6f, 1.6f, 2.4f, .4f)
                g.balls.forEach { drawCircle(Color.White.copy(alpha = .2f), BricksGame.R * 1.7f, Offset(it.x, it.y)); drawCircle(if (g.slow > 0) Sky else Color.White, BricksGame.R, Offset(it.x, it.y)) }
                if (g.held && play.running) write(ink, "Toca para lanzar", 50f, g.paddleY - 18f, 5f, Color.White.copy(alpha = .8f))
                with(sparks) { draw(ink) }
            }
        }
    }
}

private fun DrawScope.gift(ink: Ink, power: BricksGame.Power, x: Float, y: Float) {
    val (color, text) = when (power) {
        BricksGame.Power.WIDE -> Mint to "↔"; BricksGame.Power.MULTI -> Gold to "3"; BricksGame.Power.SLOW -> Sky to "S"
        BricksGame.Power.LASER -> Coral to "L"; BricksGame.Power.LIFE -> Color(0xFFFF8AC9) to "+1"
    }
    roundRect(color.copy(alpha = .3f), x - 5.4f, y - 3.4f, 10.8f, 6.8f, 3.4f)
    roundRect(color, x - 4.6f, y - 2.6f, 9.2f, 5.2f, 2.6f)
    write(ink, text, x, y, 3.9f, Night)
}

// ---------- Nave espacial ----------

@Composable
internal fun ShipScreen(play: Play) {
    val area = remember { Area() }
    val sparks = remember { Sparks() }
    val ink = rememberInk()
    var game by remember { mutableStateOf<ShipGame?>(null) }
    var bombs by remember { mutableIntStateOf(0) }
    val clock = remember { FloatArray(2) }
    val fire = remember { BooleanArray(2) }
    GameLoop(play) { dt ->
        val g = game ?: return@GameLoop
        clock[0] += dt; clock[1] = (clock[1] - dt * 2.4f).coerceAtLeast(0f)
        g.step(dt); sparks.step(dt)
        g.events.forEach { e ->
            play.react(e)
            when (e.kind) {
                GameEvent.Kind.BREAK -> { val big = e.tint == ShipGame.Foe.BOSS.ordinal; sparks.burst(e.x, e.y, FoeTint[e.tint], if (big) 60 else 16, if (big) 70f else 40f); sparks.burst(e.x, e.y, Gold, 8, 24f); if (big) sparks.jolt(1.6f) }
                GameEvent.Kind.HIT -> sparks.burst(e.x, e.y, Gold, 3, 16f, .8f)
                GameEvent.Kind.HURT -> { sparks.burst(e.x, e.y, Sky, 26, 50f); sparks.jolt(1.4f) }
                GameEvent.Kind.SPECIAL -> { clock[1] = 1f; sparks.jolt(1.2f) }
                GameEvent.Kind.LEVEL -> sparks.say(if (g.wave % 5 == 0) "¡Jefe!" else "Oleada ${g.wave}", 50f, e.y * .6f, if (g.wave % 5 == 0) Coral else Gold)
                else -> Unit
            }
        }
        g.events.clear()
        play.score = g.score; play.lives = g.lives; play.level = g.wave; bombs = g.bombs
        if (g.over) play.finish(false, "Misión terminada", "${g.score} puntos · oleada ${g.wave}")
    }
    fun trigger() { game?.firing = fire[0] || fire[1] }
    GameStage(play, { game = ShipGame(100f * area.ratio.coerceIn(.95f, 2.2f)).also { play.lives = it.lives; bombs = it.bombs }; play.score = 0; play.level = 1; sparks.clear(); clock.fill(0f); fire.fill(false) },
        hud = { HudStat("Oleada") { "${play.level}" }; HudStat("Puntos") { "${play.score}" }; HudLives(play) },
        left = { ThumbStick(play) { x, y -> game?.apply { stickX = x; stickY = y } } },
        right = {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TapButton(Ph.bomb, "Bomba", play.running && bombs > 0, size = 66.dp, badge = "$bombs") { game?.bomb() }
                HoldButton(Ph.crosshairSimple, "Fuego", play.running, size = 96.dp, color = Coral, label = "Fuego") { fire[0] = it; trigger() }
            }
        },
        backdrop = {
            play.frame
            for (i in 0 until 70) {
                val depth = 1 + i % 3
                val y = ((i * 127 + 31) % 991 / 991f + clock[0] * .03f * depth) % 1f
                drawCircle(Color.White.copy(alpha = .18f + .2f * depth), depth * .7.dp.toPx(), Offset((i * 73 + 19) % 997 / 997f * size.width, y * size.height))
            }
        }) {
        Canvas(Modifier.fillMaxSize().measured(area).drags(play.running, { fire[1] = false; trigger() }) { _, delta ->
            fire[1] = true; trigger()
            game?.drag(delta.x / size.width * 112f, delta.y / size.width * 112f)
        }) {
            play.frame
            val g = game ?: return@Canvas
            world(g.height, shift = sparks.offset) {
                g.gifts.forEach { present ->
                    val (color, text) = when (present.gift) { ShipGame.Gift.WEAPON -> Gold to "ARMA"; ShipGame.Gift.SHIELD -> Sky to "ESC"; ShipGame.Gift.BOMB -> Coral to "BOM"; ShipGame.Gift.LIFE -> Color(0xFFFF8AC9) to "+1" }
                    drawCircle(color.copy(alpha = .28f), 6.4f + sin(clock[0] * 6f) * .5f, Offset(present.x, present.y)); drawCircle(color, 5f, Offset(present.x, present.y))
                    write(ink, text, present.x, present.y, if (text.length > 2) 2.9f else 4.4f, Night)
                }
                g.shots.forEach { drawLine(Gold.copy(alpha = .35f), Offset(it.x, it.y + 5f), Offset(it.x, it.y), 1.8f, StrokeCap.Round); drawLine(Color(0xFFFFF3C4), Offset(it.x, it.y + 2.4f), Offset(it.x, it.y), .9f, StrokeCap.Round) }
                g.enemies.forEach { foe(it.foe, it.x, it.y, it.foe.radius, it.flash) }
                g.foeShots.forEach { drawCircle(Coral.copy(alpha = .35f), 2.1f, Offset(it.x, it.y)); drawCircle(Color(0xFFFFD9DE), 1.1f, Offset(it.x, it.y)) }
                if (!g.over && (g.safe <= 0 || (g.safe * 12).toInt() % 2 == 0)) ship(g.x, g.y, 5.4f, g.tilt, .5f + .5f * abs(sin(clock[0] * 26f)))
                if (g.shield > 0) drawCircle(Sky.copy(alpha = if (g.shield < 2.5f && (g.shield * 6).toInt() % 2 == 0) .2f else .7f), 8.2f, Offset(g.x, g.y), style = Stroke(.8f))
                if (clock[1] > 0) drawCircle(Color.White.copy(alpha = clock[1] * .5f), (1f - clock[1]) * 130f, Offset(g.x, g.y), style = Stroke(6f))
                g.boss?.let { roundRect(Color.White.copy(alpha = .2f), 12f, 3f, 76f, 2.4f, 1.2f); roundRect(Coral, 12f, 3f, 76f * (it.health / (it.foe.health + g.wave * 5f)).coerceIn(0f, 1f), 2.4f, 1.2f) }
                with(sparks) { draw(ink, 8f) }
            }
        }
    }
}

private val FoeTint = listOf(Mint, Lilac, Tangerine, Color(0xFF8FA3C8), Coral)

internal fun DrawScope.foe(kind: ShipGame.Foe, x: Float, y: Float, r: Float, flash: Float) = withTransform({ translate(x, y); scale(r, r, Offset.Zero) }) {
    val tint = if (flash > 0) Color.White else FoeTint[kind.ordinal]
    val dark = lerp(tint, Color.Black, .45f)
    when (kind) {
        ShipGame.Foe.DRONE -> {
            drawPath(polygon(-1f, -.5f, -.35f, -.3f, 0f, 1f, .35f, -.3f, 1f, -.5f, .4f, -.9f, -.4f, -.9f), dark)
            drawOval(tint, Offset(-.5f, -.85f), Size(1f, 1.3f)); drawOval(Night, Offset(-.24f, -.35f), Size(.48f, .4f)); drawCircle(Color.White, .09f, Offset(-.08f, -.2f))
        }
        ShipGame.Foe.WAVER -> {
            drawOval(dark, Offset(-1f, -.25f), Size(2f, .85f)); drawOval(tint, Offset(-1f, -.35f), Size(2f, .75f)); drawOval(Color(0xFFD7F4FF), Offset(-.5f, -.85f), Size(1f, .95f))
            for (i in -1..1) drawCircle(Gold, .1f, Offset(i * .6f, .12f))
        }
        ShipGame.Foe.GUNNER -> {
            drawPath(polygon(-1f, -.8f, -.5f, -.2f, -.55f, .8f, -.95f, .5f), dark); drawPath(polygon(1f, -.8f, .5f, -.2f, .55f, .8f, .95f, .5f), dark)
            drawPath(polygon(0f, 1f, -.55f, .1f, -.4f, -.9f, .4f, -.9f, .55f, .1f), tint); drawCircle(Night, .24f, Offset(0f, 0f)); drawCircle(Coral, .13f, Offset(0f, 0f))
        }
        ShipGame.Foe.TANK -> {
            roundRect(dark, -1f, -.8f, 2f, 1.6f, .3f); roundRect(tint, -.75f, -.9f, 1.5f, 1.6f, .3f); roundRect(dark, -.6f, .5f, .28f, .6f, .1f); roundRect(dark, .32f, .5f, .28f, .6f, .1f)
            roundRect(Night, -.45f, -.4f, .9f, .35f, .17f); drawCircle(Coral, .1f, Offset(-.2f, -.22f)); drawCircle(Coral, .1f, Offset(.2f, -.22f))
        }
        ShipGame.Foe.BOSS -> {
            drawPath(polygon(-1.2f, -.3f, -.5f, -.75f, .5f, -.75f, 1.2f, -.3f, .95f, .5f, .6f, .1f, .35f, .85f, 0f, .45f, -.35f, .85f, -.6f, .1f, -.95f, .5f), dark)
            drawOval(tint, Offset(-.7f, -.8f), Size(1.4f, 1.25f)); drawOval(Night, Offset(-.45f, -.4f), Size(.9f, .5f))
            drawCircle(Gold, .15f, Offset(-.2f, -.15f)); drawCircle(Gold, .15f, Offset(.2f, -.15f)); drawCircle(Night, .06f, Offset(-.2f, -.13f)); drawCircle(Night, .06f, Offset(.2f, -.13f))
        }
    }
}

// ---------- Hockey de mesa ----------

@Composable
internal fun HockeyScreen(play: Play) {
    val area = remember { Area() }
    val sparks = remember { Sparks() }
    val ink = rememberInk()
    var rival by remember { mutableStateOf(HockeyGame.Rival.entries[play.store.option("hockey", 0).coerceIn(0, 3)]) }
    var game by remember { mutableStateOf<HockeyGame?>(null) }
    val goals = remember { mutableStateListOf(0, 0) }
    val best = "hockey_${rival.name}"
    GameLoop(play) { dt ->
        val g = game ?: return@GameLoop
        g.step(dt); sparks.step(dt)
        g.events.forEach { e ->
            play.react(e)
            if (e.kind == GameEvent.Kind.HIT) sparks.burst(e.x, e.y, Color.White, 5, 26f, .9f)
            if (e.kind == GameEvent.Kind.GOAL) { sparks.burst(e.x, e.y, if (e.tint == 0) Blue else Coral, 50, 90f, 1.6f); sparks.jolt(1.3f); goals[0] = g.goals[0]; goals[1] = g.goals[1] }
        }
        g.events.clear()
        if (g.over) {
            val won = g.goals[0] > g.goals[1]
            val friends = g.rival == HockeyGame.Rival.FRIEND
            if (won && !friends) play.store.best(best, play.store.best(best) + 1)
            play.finish(won || friends, if (friends) (if (won) "¡Gana el jugador azul!" else "¡Gana el jugador rojo!") else if (won) "¡Ganaste!" else "Ganó el teléfono", "${g.goals[0]} a ${g.goals[1]}" + if (friends) "" else " · ${play.store.best(best)} victorias en ${rival.title.lowercase()}", null)
        }
    }
    GameStage(play, { game = HockeyGame(100f * area.ratio.coerceIn(1.1f, 2.2f), rival); goals[0] = 0; goals[1] = 0; sparks.clear() },
        hud = { HudStat(if (rival == HockeyGame.Rival.FRIEND) "Azul" else "Tú") { "${goals[0]}" }; HudStat(if (rival == HockeyGame.Rival.FRIEND) "Rojo" else "Rival") { "${goals[1]}" } },
        options = { MenuChoice(play, HockeyGame.Rival.entries, rival, { it.title }) { rival = it; play.store.setOption("hockey", it.ordinal) } }) {
        Canvas(Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, bottom = 10.dp).measured(area).pointerInput(play.running) {
            // Cada dedo mueve el mazo de la mitad en la que empezó.
            if (play.running) awaitPointerEventScope {
                val owner = HashMap<PointerId, Int>()
                while (true) awaitPointerEvent().changes.forEach { change ->
                    val g = game ?: return@forEach
                    val scale = minOf(size.width / 100f, size.height / g.height)
                    val x = (change.position.x - (size.width - 100f * scale) / 2) / scale
                    val y = (change.position.y - (size.height - g.height * scale) / 2) / scale
                    if (!change.pressed) { owner.remove(change.id); return@forEach }
                    val player = owner.getOrPut(change.id) { if (g.rival == HockeyGame.Rival.FRIEND && y < g.height / 2) 1 else 0 }
                    g.aim(player, x, if (player == 0) y - 4f else y + 4f)
                    change.consume()
                }
            }
        }) {
            play.frame
            val g = game ?: return@Canvas
            val h = g.height
            world(h, shift = sparks.offset) {
                roundRect(Color(0xFFEAF5FF), 0f, 0f, 100f, h, 7f)
                drawLine(Coral.copy(alpha = .8f), Offset(0f, h / 2), Offset(100f, h / 2), 1.1f)
                drawCircle(Blue.copy(alpha = .7f), 15f, Offset(50f, h / 2), style = Stroke(1.1f)); drawCircle(Blue.copy(alpha = .7f), 1.5f, Offset(50f, h / 2))
                for ((y, color) in listOf(0f to Coral, h to Blue)) {
                    drawArc(color.copy(alpha = .22f), if (y == 0f) 0f else 180f, 180f, true, Offset(50f - 24f, y - 24f), Size(48f, 48f))
                    roundRect(color, 50f - HockeyGame.GOAL, y - 1.4f, HockeyGame.GOAL * 2, 2.8f, 1.4f)
                }
                drawRoundRect(Color(0xFF9CC3E6), Offset(0f, 0f), Size(100f, h), CornerRadius(7f), style = Stroke(1f))
                write(ink, "${goals[1]}", 91f, h / 2 - 8f, 11f, Coral.copy(alpha = .55f)); write(ink, "${goals[0]}", 91f, h / 2 + 8.5f, 11f, Blue.copy(alpha = .6f))
                puck(g.puck.x, g.puck.y, HockeyGame.PUCK)
                mallet(g.mallets[1].x, g.mallets[1].y, HockeyGame.MALLET, Color(0xFFE5344F)); mallet(g.mallets[0].x, g.mallets[0].y, HockeyGame.MALLET, Color(0xFF2C7BE5))
                with(sparks) { draw(ink) }
            }
        }
    }
}

internal fun DrawScope.mallet(x: Float, y: Float, r: Float, color: Color) {
    drawCircle(Color.Black.copy(alpha = .18f), r, Offset(x, y + r * .14f)); drawCircle(lerp(color, Color.Black, .2f), r, Offset(x, y)); drawCircle(color, r * .86f, Offset(x, y))
    drawCircle(lerp(color, Color.Black, .25f), r * .5f, Offset(x, y)); drawCircle(lerp(color, Color.White, .25f), r * .42f, Offset(x, y - r * .05f))
}
internal fun DrawScope.puck(x: Float, y: Float, r: Float) {
    drawCircle(Color.Black.copy(alpha = .2f), r, Offset(x, y + r * .16f)); drawCircle(Color(0xFF20253A), r, Offset(x, y)); drawCircle(Color(0xFF454D70), r * .68f, Offset(x, y), style = Stroke(r * .16f))
}
