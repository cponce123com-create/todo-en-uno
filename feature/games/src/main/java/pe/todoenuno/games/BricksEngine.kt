package pe.todoenuno.games

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Algo que la pantalla debe mostrar o hacer sonar: los motores no conocen ni el dibujo ni el audio. */
data class GameEvent(val kind: Kind, val x: Float = 0f, val y: Float = 0f, val tint: Int = 0) {
    enum class Kind { TICK, BOUNCE, HIT, BREAK, PICKUP, SHOOT, HURT, LEVEL, SPECIAL, GOAL, JUMP }
}

/** Rompebloques. El mundo mide 100 de ancho; el alto depende de la pantalla. */
class BricksGame(val height: Float, private val random: Random = Random.Default) {
    class Ball(var x: Float, var y: Float, var vx: Float, var vy: Float)
    class Brick(val x: Float, val y: Float, val tint: Int, var hits: Int, val power: Power?)
    class Drop(val x: Float, var y: Float, val power: Power)
    enum class Power { WIDE, MULTI, SLOW, LASER, LIFE }

    val balls = mutableListOf<Ball>()
    val bricks = mutableListOf<Brick>()
    val drops = mutableListOf<Drop>()
    val shots = mutableListOf<GridShot>()
    class GridShot(val x: Float, var y: Float)
    val events = mutableListOf<GameEvent>()
    var paddle = 50f
        private set
    var held = true
        private set
    var level = 1
        private set
    var lives = 3
        private set
    var score = 0
        private set
    var wide = 0f
        private set
    var slow = 0f
        private set
    var laser = 0f
        private set
    private var cooldown = 0f
    private var combo = 0
    /** -1, 0 o 1 mientras se mantiene una flecha. */
    var push = 0
    val over get() = lives <= 0
    val paddleY get() = height - 7f
    val half get() = if (wide > 0) 15f else 10f
    private val speed get() = (84f + level * 5f + if (bricks.size < 5) 14f else 0f).coerceAtMost(132f) * if (slow > 0) .66f else 1f

    init { build() }

    private fun build() {
        bricks.clear(); drops.clear(); shots.clear()
        val rows = (3 + level).coerceAtMost(8)
        for (row in 0 until rows) for (column in 0 until COLUMNS) {
            val middle = abs(column - (COLUMNS - 1) / 2f)
            val there = when ((level - 1) % 6) {
                0 -> true
                1 -> (row + column) % 2 == 0
                2 -> middle <= row + .5f
                3 -> column % 3 != 2
                4 -> row % 2 == 0 || column == 0 || column == COLUMNS - 1
                else -> middle + abs(row - rows / 2f) <= rows / 2f + .6f
            }
            if (!there) continue
            val strong = when { level >= 4 && row == 0 -> 3; level >= 2 && row < 2 -> 2; else -> 1 }
            bricks += Brick(LEFT + column * (BRICK_W + GAP), TOP + row * (BRICK_H + GAP), row % 6, strong,
                if (random.nextInt(7) == 0) Power.entries[if (random.nextInt(6) == 0) 4 else random.nextInt(4)] else null)
        }
        hold()
    }

    private fun hold() {
        balls.clear()
        balls += Ball(paddle, paddleY - R, 0f, 0f)
        held = true
        combo = 0
    }

    fun moveTo(x: Float) {
        paddle = x.coerceIn(half, 100f - half)
        if (held) balls.first().x = paddle
    }

    /** Lanza la bola; con el láser activo, dispara. */
    fun act() {
        if (over) return
        if (held) {
            val angle = (-.5f + random.nextFloat()) * .9f
            balls.first().apply { vx = sin(angle) * speed; vy = -cos(angle) * speed }
            held = false
            events += GameEvent(GameEvent.Kind.BOUNCE, paddle, paddleY)
        } else if (laser > 0 && cooldown <= 0) {
            shots += GridShot(paddle - half + 1.5f, paddleY - 2f)
            shots += GridShot(paddle + half - 1.5f, paddleY - 2f)
            cooldown = .28f
            events += GameEvent(GameEvent.Kind.SHOOT, paddle, paddleY)
        }
    }

    private fun strike(brick: Brick, x: Float, y: Float) {
        brick.hits--
        if (brick.hits > 0) { events += GameEvent(GameEvent.Kind.HIT, x, y, brick.tint); return }
        bricks.remove(brick)
        combo++
        score += 10 * (1 + combo / 5)
        events += GameEvent(GameEvent.Kind.BREAK, brick.x + BRICK_W / 2, brick.y + BRICK_H / 2, brick.tint)
        brick.power?.let { drops += Drop(brick.x + BRICK_W / 2, brick.y, it) }
    }

    private fun collect(power: Power) {
        when (power) {
            Power.WIDE -> wide = 14f
            Power.SLOW -> slow = 9f
            Power.LASER -> laser = 9f
            Power.LIFE -> lives = (lives + 1).coerceAtMost(5)
            Power.MULTI -> if (!held) balls.toList().forEach { ball ->
                if (balls.size < 9) for (turn in listOf(-.45f, .45f)) balls += Ball(ball.x, ball.y,
                    ball.vx * cos(turn) - ball.vy * sin(turn), ball.vx * sin(turn) + ball.vy * cos(turn))
            }
        }
        score += 25
        events += GameEvent(GameEvent.Kind.PICKUP, paddle, paddleY)
    }

    private fun move(ball: Ball, dt: Float) {
        // Se ajusta a la velocidad del nivel y se evita que rebote para siempre casi en horizontal.
        val now = hypot(ball.vx, ball.vy).coerceAtLeast(1f)
        ball.vx *= speed / now; ball.vy *= speed / now
        if (abs(ball.vy) < speed * .22f) {
            ball.vy = speed * .22f * if (ball.vy < 0) -1 else 1
            ball.vx = sqrt(speed * speed - ball.vy * ball.vy) * if (ball.vx < 0) -1 else 1
        }
        val steps = (speed * dt / (R * .6f)).toInt() + 1
        repeat(steps) {
            val fromX = ball.x
            ball.x += ball.vx * dt / steps
            ball.y += ball.vy * dt / steps
            if (ball.x < R) { ball.x = R; ball.vx = abs(ball.vx); events += GameEvent(GameEvent.Kind.TICK) }
            if (ball.x > 100 - R) { ball.x = 100 - R; ball.vx = -abs(ball.vx); events += GameEvent(GameEvent.Kind.TICK) }
            if (ball.y < R) { ball.y = R; ball.vy = abs(ball.vy); events += GameEvent(GameEvent.Kind.TICK) }
            if (ball.vy > 0 && ball.y + R >= paddleY && ball.y - R <= paddleY + PADDLE_H && abs(ball.x - paddle) <= half + R) {
                val lean = ((ball.x - paddle) / half).coerceIn(-1f, 1f) * 1.05f
                ball.vx = sin(lean) * speed; ball.vy = -cos(lean) * speed
                ball.y = paddleY - R
                combo = 0
                events += GameEvent(GameEvent.Kind.BOUNCE, ball.x, paddleY)
            }
            val brick = bricks.firstOrNull { ball.x + R > it.x && ball.x - R < it.x + BRICK_W && ball.y + R > it.y && ball.y - R < it.y + BRICK_H }
            if (brick != null) {
                if (fromX + R <= brick.x || fromX - R >= brick.x + BRICK_W) {
                    ball.vx = abs(ball.vx) * if (ball.x < brick.x + BRICK_W / 2) -1 else 1
                } else ball.vy = abs(ball.vy) * if (ball.y < brick.y + BRICK_H / 2) -1 else 1
                strike(brick, ball.x, ball.y)
            }
        }
    }

    fun step(dt: Float) {
        if (over) return
        wide = (wide - dt).coerceAtLeast(0f); slow = (slow - dt).coerceAtLeast(0f)
        laser = (laser - dt).coerceAtLeast(0f); cooldown -= dt
        if (push != 0) moveTo(paddle + push * 125f * dt) else moveTo(paddle)
        if (!held) balls.toList().forEach { move(it, dt) }
        balls.removeAll { it.y > height + 4f }
        shots.forEach { it.y -= 150f * dt }
        shots.toList().forEach { shot ->
            val brick = bricks.firstOrNull { shot.x in it.x..it.x + BRICK_W && shot.y in it.y..it.y + BRICK_H + 3f }
            if (brick != null) { strike(brick, shot.x, shot.y); shots.remove(shot) } else if (shot.y < 0) shots.remove(shot)
        }
        drops.forEach { it.y += 32f * dt }
        drops.toList().forEach { drop ->
            if (drop.y + 2f >= paddleY && drop.y - 2f <= paddleY + PADDLE_H && abs(drop.x - paddle) <= half + 3f) { drops.remove(drop); collect(drop.power) }
            else if (drop.y > height + 4f) drops.remove(drop)
        }
        if (bricks.isEmpty()) {
            score += 100 * level
            level++
            events += GameEvent(GameEvent.Kind.LEVEL, 50f, height / 2)
            build()
        } else if (balls.isEmpty()) {
            lives--
            wide = 0f; slow = 0f; laser = 0f
            drops.clear()
            events += GameEvent(GameEvent.Kind.HURT, paddle, paddleY)
            if (!over) hold()
        }
    }

    companion object {
        const val R = 1.7f
        const val COLUMNS = 8
        const val GAP = 1.2f
        const val LEFT = 2.2f
        const val BRICK_W = (100f - LEFT * 2 - GAP * (COLUMNS - 1)) / COLUMNS
        const val BRICK_H = 5.4f
        const val TOP = 8f
        const val PADDLE_H = 2.8f
    }
}
