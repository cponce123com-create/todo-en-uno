package pe.todoenuno.games

import kotlin.math.abs
import kotlin.random.Random

/** Buscaminas. Las minas se colocan tras el primer toque, que nunca pierde. */
class MinesGame(val width: Int, val height: Int, val mines: Int, private val random: Random = Random.Default) {
    val size = width * height
    val mine = BooleanArray(size)
    val open = BooleanArray(size)
    val flag = BooleanArray(size)
    var placed = false
        private set
    var exploded = -1
        private set
    val lost get() = exploded >= 0
    val won get() = placed && !lost && (0 until size).all { mine[it] != open[it] }
    val over get() = lost || won
    val flags get() = flag.count { it }

    fun around(i: Int): List<Int> = buildList {
        for (dy in -1..1) for (dx in -1..1) {
            val x = i % width + dx; val y = i / width + dy
            if ((dx != 0 || dy != 0) && x in 0 until width && y in 0 until height) add(y * width + x)
        }
    }
    fun number(i: Int) = around(i).count { mine[it] }

    private fun place(first: Int) {
        val safe = (0 until size).filter { abs(it % width - first % width) > 1 || abs(it / width - first / width) > 1 }
        safe.shuffled(random).take(mines).forEach { mine[it] = true }
        placed = true
    }

    fun toggleFlag(i: Int): Boolean {
        if (over || open[i]) return false
        flag[i] = !flag[i]
        return true
    }

    /** Abre una casilla. Sobre un número con sus banderas puestas, abre las vecinas. */
    fun dig(i: Int): Boolean {
        if (over || flag[i]) return false
        if (!placed) place(i)
        if (open[i]) {
            val near = around(i)
            val closed = near.filter { !open[it] && !flag[it] }
            if (closed.isEmpty() || near.count { flag[it] } != number(i)) return false
            closed.forEach { reveal(it) }
            return true
        }
        reveal(i)
        return true
    }

    private fun reveal(start: Int) {
        if (lost || open[start] || flag[start]) return
        open[start] = true
        if (mine[start]) { exploded = start; return }
        val queue = ArrayDeque(listOf(start))
        while (queue.isNotEmpty()) {
            val i = queue.removeFirst()
            if (number(i) == 0) around(i).forEach { if (!open[it] && !flag[it]) { open[it] = true; queue.addLast(it) } }
        }
    }
}
