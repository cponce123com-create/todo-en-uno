package pe.todoenuno.games

import kotlin.random.Random

/** La llama corre sola; el jugador salta y se agacha. El suelo está en y = 0 y hacia arriba es positivo. */
class LlamaGame(val width: Float, private val random: Random = Random.Default) {
    enum class Block(val w: Float, val h: Float, val from: Float) { ROCK(10f, 9f, 0f), CACTUS(7f, 15f, 0f), FENCE(20f, 9f, 0f), CONDOR(15f, 8f, 13f) }
    class Obstacle(val block: Block, var x: Float) { var hit = false }
    class Coin(var x: Float, val y: Float)

    val obstacles = mutableListOf<Obstacle>()
    val coins = mutableListOf<Coin>()
    val events = mutableListOf<GameEvent>()
    var y = 0f
        private set
    private var vy = 0f
    private var jumps = 0
    var jumpHeld = false
        private set
    var crouching = false
    var traveled = 0f
        private set
    var purse = 0
        private set
    var lives = 3
        private set
    var safe = 0f
        private set
    private var next = 70f
    val over get() = lives <= 0
    val grounded get() = y <= 0f
    val speed get() = (68f + traveled * .012f).coerceAtMost(158f)
    val score get() = (traveled / 10).toInt() + purse * 10
    val low get() = crouching && grounded
    val tall get() = if (low) 10.5f else 19f

    fun jump() {
        if (over || jumps >= 2) return
        vy = if (jumps == 0) 128f else 112f
        jumps++
        y = y.coerceAtLeast(.01f)
        jumpHeld = true
        events += GameEvent(GameEvent.Kind.JUMP, X, y)
    }
    fun releaseJump() { jumpHeld = false }

    private fun spawn() {
        val block = when (random.nextInt(10)) { in 0..3 -> Block.ROCK; in 4..5 -> Block.CACTUS; in 6..7 -> if (traveled > 900) Block.FENCE else Block.ROCK; else -> if (traveled > 450) Block.CONDOR else Block.CACTUS }
        val at = width + 20f
        obstacles += Obstacle(block, at)
        if (random.nextInt(5) < 3) {
            if (block == Block.CONDOR) for (i in 0..3) coins += Coin(at - 6f + i * 8f, 5f)
            else for (i in -2..2) coins += Coin(at + block.w / 2 + i * 8f, 32f - i * i * 3.2f)
        }
        next = speed * (.9f + random.nextFloat() * .75f) + block.w
    }

    fun step(dt: Float) {
        if (over) return
        safe = (safe - dt).coerceAtLeast(0f)
        val move = speed * dt
        traveled += move
        next -= move
        if (next <= 0) spawn()
        if (!grounded || vy > 0) {
            // Mantener pulsado alarga el salto; agacharse en el aire hace bajar más rápido.
            val pull = when { crouching -> 820f; vy > 0 && jumpHeld -> 300f; else -> 430f }
            vy -= pull * dt
            y += vy * dt
            if (y <= 0f) { y = 0f; vy = 0f; jumps = 0; events += GameEvent(GameEvent.Kind.TICK, X, 0f) }
        }
        obstacles.forEach { it.x -= move }
        coins.forEach { it.x -= move }
        obstacles.removeAll { it.x + it.block.w < -10f }
        coins.removeAll { it.x < -10f }
        val taken = coins.filter { it.x in X - 3f..X + WIDTH + 2f && it.y in y - 3f..y + tall + 4f }
        if (taken.isNotEmpty()) {
            coins.removeAll(taken)
            purse += taken.size
            taken.forEach { events += GameEvent(GameEvent.Kind.PICKUP, it.x, it.y) }
        }
        obstacles.firstOrNull { o ->
            !o.hit && safe <= 0 && o.x + o.block.w - 1.5f > X + 2f && o.x + 1.5f < X + WIDTH - 2f &&
                y < o.block.from + o.block.h - 1f && y + tall > o.block.from + 1f
        }?.let { it.hit = true; lives--; safe = 1.8f; events += GameEvent(GameEvent.Kind.HURT, X + WIDTH / 2, y + 8f) }
    }

    companion object { const val X = 54f; const val WIDTH = 17f }
}
