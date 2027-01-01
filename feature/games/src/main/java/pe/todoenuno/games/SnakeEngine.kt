package pe.todoenuno.games

import kotlin.random.Random

data class GridPoint(val x: Int, val y: Int)

enum class Direction(val dx: Int, val dy: Int) {
    UP(0, -1), DOWN(0, 1), LEFT(-1, 0), RIGHT(1, 0);

    fun opposite(other: Direction) = dx == -other.dx && dy == -other.dy
}

/** Serpiente sobre una cuadrícula. [wrap] hace que los bordes conecten con el lado contrario. */
class SnakeGame(val width: Int, val height: Int, val wrap: Boolean, private val random: Random = Random.Default) {
    val body = ArrayDeque<GridPoint>()
    private val turns = ArrayDeque<Direction>()
    var direction = Direction.RIGHT
        private set
    /** Casilla que la cola acaba de soltar: permite dibujar el avance sin saltos. */
    var released: GridPoint
        private set
    var food: GridPoint
        private set
    var bonus: GridPoint? = null
        private set
    var bonusSteps = 0
        private set
    var score = 0
        private set
    var eaten = 0
        private set
    var lost = false
        private set
    var won = false
        private set
    val over get() = lost || won

    init {
        val y = height / 2
        for (x in 4 downTo 2) body.addLast(GridPoint(x, y))
        released = GridPoint(1, y)
        food = GridPoint((width * 2 / 3).coerceAtLeast(6), y)
    }

    /** Segundos por casilla: acelera poco a poco hasta un mínimo jugable. */
    val interval get() = (.19f - eaten * .0028f).coerceAtLeast(.085f)

    /** Guarda hasta dos giros, para que dos toques rápidos seguidos no se pierdan. */
    fun turn(next: Direction): Boolean {
        val last = turns.lastOrNull() ?: direction
        if (over || turns.size >= 2 || next == last || next.opposite(last)) return false
        turns.addLast(next)
        return true
    }

    private fun free(): GridPoint? {
        val taken = body.toHashSet().apply { add(food); bonus?.let(::add) }
        val open = (0 until width * height).map { GridPoint(it % width, it / width) }.filter { it !in taken }
        return if (open.isEmpty()) null else open[random.nextInt(open.size)]
    }

    /** Avanza una casilla. Devuelve los puntos ganados en este paso. */
    fun step(): Int {
        if (over) return 0
        turns.removeFirstOrNull()?.let { direction = it }
        var next = GridPoint(body.first().x + direction.dx, body.first().y + direction.dy)
        if (wrap) next = GridPoint(next.x.mod(width), next.y.mod(height))
        val grows = next == food
        if (next.x !in 0 until width || next.y !in 0 until height || (next in body && (grows || next != body.last()))) {
            lost = true
            return 0
        }
        body.addFirst(next)
        var gained = 0
        if (grows) {
            released = body.last()
            eaten++
            gained = 10
            val spot = free()
            if (spot == null) won = true else food = spot
            if (eaten % 5 == 0 && !won) { bonus = free(); bonusSteps = (width + height) }
        } else released = body.removeLast()
        if (next == bonus) { gained += 20 + bonusSteps; bonus = null }
        else if (bonus != null && --bonusSteps <= 0) bonus = null
        score += gained
        return gained
    }
}
