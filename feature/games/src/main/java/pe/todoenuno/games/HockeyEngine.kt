package pe.todoenuno.games

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** Hockey de mesa: uno contra el teléfono o dos personas en la misma pantalla. */
class HockeyGame(val height: Float, val rival: Rival, private val random: Random = Random.Default) {
    enum class Rival(val title: String, val speed: Float, val sight: Float) { EASY("Fácil", 62f, .5f), MEDIUM("Medio", 105f, .62f), HARD("Difícil", 165f, .8f), FRIEND("2 jugadores", 0f, 0f) }
    class Disc(var x: Float, var y: Float, val r: Float) { var vx = 0f; var vy = 0f; var toX = x; var toY = y }

    val puck = Disc(50f, height / 2, PUCK)
    /** 0 juega abajo; 1 juega arriba. */
    val mallets = listOf(Disc(50f, height * .82f, MALLET), Disc(50f, height * .18f, MALLET))
    val goals = IntArray(2)
    val events = mutableListOf<GameEvent>()
    var pause = 1f
        private set
    private var stuck = 0f
    private var stuckX = 0f
    private var stuckY = 0f
    private var aim = 0f
    val over get() = goals.any { it >= TARGET }

    fun aim(player: Int, x: Float, y: Float) {
        val disc = mallets[player]
        disc.toX = x.coerceIn(MALLET, 100f - MALLET)
        disc.toY = if (player == 0) y.coerceIn(height / 2 + MALLET, height - MALLET) else y.coerceIn(MALLET, height / 2 - MALLET)
    }

    private fun serve(toward: Int) {
        puck.x = 50f; puck.y = height / 2 + if (toward == 0) 14f else -14f
        puck.vx = 0f; puck.vy = 0f
        pause = .9f
        stuck = 0f
        aim = (random.nextFloat() - .5f) * 20f
    }

    private fun think() {
        val disc = mallets[1]
        val near = puck.y < height * rival.sight
        when {
            near && puck.y > disc.y + 2f && puck.vy < 90f -> aim(1, puck.x + aim * .3f, (puck.y - 1f).coerceAtMost(height * .42f))
            near && puck.y <= disc.y + 2f -> aim(1, if (puck.x < 50) puck.x + 14f else puck.x - 14f, puck.y - MALLET - PUCK)
            else -> aim(1, 50f + (puck.x - 50f) * .45f + aim * .4f, height * .13f)
        }
    }

    fun step(dt: Float) {
        if (over) return
        if (rival != Rival.FRIEND) think()
        mallets.forEachIndexed { i, disc ->
            val limit = (if (i == 1 && rival != Rival.FRIEND) rival.speed else 420f) * dt
            val dx = disc.toX - disc.x; val dy = disc.toY - disc.y
            val length = hypot(dx, dy)
            val k = if (length > limit) limit / length else 1f
            disc.vx = dx * k / dt.coerceAtLeast(.001f); disc.vy = dy * k / dt.coerceAtLeast(.001f)
            disc.x += dx * k; disc.y += dy * k
        }
        if (pause > 0) { pause -= dt; return }
        val steps = 1 + (hypot(puck.vx, puck.vy) * dt / 2f).toInt()
        val touched = BooleanArray(2)
        repeat(steps) {
            puck.x += puck.vx * dt / steps; puck.y += puck.vy * dt / steps
            val mouth = abs(puck.x - 50f) < GOAL - PUCK * .4f
            if (puck.x < PUCK || puck.x > 100 - PUCK) {
                puck.x = puck.x.coerceIn(PUCK, 100f - PUCK)
                puck.vx = -puck.vx * .92f
                events += GameEvent(GameEvent.Kind.BOUNCE, puck.x, puck.y)
            }
            if (!mouth && (puck.y < PUCK || puck.y > height - PUCK)) {
                puck.y = puck.y.coerceIn(PUCK, height - PUCK)
                puck.vy = -puck.vy * .92f
                events += GameEvent(GameEvent.Kind.BOUNCE, puck.x, puck.y)
            }
            if (puck.y < -PUCK || puck.y > height + PUCK) {
                val scorer = if (puck.y < 0) 0 else 1
                goals[scorer]++
                events += GameEvent(GameEvent.Kind.GOAL, puck.x, puck.y.coerceIn(0f, height), scorer)
                serve(1 - scorer)
                return
            }
            mallets.forEachIndexed { i, disc ->
                val dx = puck.x - disc.x; val dy = puck.y - disc.y
                val length = hypot(dx, dy)
                if (length < MALLET + PUCK) {
                    touched[i] = true
                    val nx = if (length > .01f) dx / length else 0f
                    val ny = if (length > .01f) dy / length else if (disc === mallets[0]) -1f else 1f
                    puck.x = (disc.x + nx * (MALLET + PUCK + .05f)).coerceIn(PUCK, 100f - PUCK)
                    puck.y = disc.y + ny * (MALLET + PUCK + .05f)
                    if (abs(puck.x - 50f) >= GOAL - PUCK * .4f) puck.y = puck.y.coerceIn(PUCK, height - PUCK)
                    val closing = (puck.vx - disc.vx) * nx + (puck.vy - disc.vy) * ny
                    if (closing < 0) {
                        puck.vx -= 1.75f * closing * nx; puck.vy -= 1.75f * closing * ny
                        events += GameEvent(GameEvent.Kind.HIT, puck.x - nx * PUCK, puck.y - ny * PUCK)
                    }
                }
            }
        }
        // Apretado entre los dos mazos, el disco sale disparado hacia un lado en vez de trabarse.
        if (touched.all { it }) {
            val side = if (puck.x > 50f) -1 else 1
            puck.x += side * 3f; puck.vx = side * 150f; puck.vy *= .2f
        }
        val now = hypot(puck.vx, puck.vy)
        if (now > TOP) { puck.vx *= TOP / now; puck.vy *= TOP / now }
        val drag = (1f - .22f * dt)
        puck.vx *= drag; puck.vy *= drag
        // Si el disco no sale del mismo sitio, se vuelve a sacar.
        if (hypot(puck.x - stuckX, puck.y - stuckY) > 3f) { stuck = 0f; stuckX = puck.x; stuckY = puck.y } else stuck += dt
        if (stuck > 3.5f) serve(if (puck.y > height / 2) 0 else 1)
    }

    companion object { const val PUCK = 5.5f; const val MALLET = 9f; const val GOAL = 20f; const val TARGET = 7; const val TOP = 240f }
}
