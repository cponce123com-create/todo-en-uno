package pe.todoenuno.games

/** Cuatro en línea, 7 columnas por 6 filas. La fila 0 es la de abajo; 1 y 2 son los jugadores. */
data class FourState(val cells: List<Int> = List(42) { 0 }, val turn: Int = 1, val last: Int = -1) {
    fun height(column: Int) = (0..5).firstOrNull { cells[it * 7 + column] == 0 } ?: 6
    val line: List<Int> get() = FourEngine.line(cells)
    val winner get() = line.firstOrNull()?.let { cells[it] } ?: 0
    val full get() = cells.none { it == 0 }
    val over get() = full || winner != 0
    fun drop(column: Int): FourState? {
        val row = height(column)
        if (over || row > 5) return null
        val at = row * 7 + column
        return FourState(cells.toMutableList().also { it[at] = turn }, 3 - turn, at)
    }
}

object FourEngine {
    private val lines = buildList {
        for (y in 0..5) for (x in 0..6) for ((dx, dy) in listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)) {
            if (x + dx * 3 in 0..6 && y + dy * 3 in 0..5) add(IntArray(4) { (y + dy * it) * 7 + x + dx * it })
        }
    }
    private val order = intArrayOf(3, 2, 4, 1, 5, 0, 6)

    fun line(cells: List<Int>) = lines.firstOrNull { l -> cells[l[0]] != 0 && l.all { cells[it] == cells[l[0]] } }?.toList() ?: emptyList()

    private fun value(cells: IntArray, me: Int): Int {
        var total = 0
        for (l in lines) {
            var mine = 0; var theirs = 0
            for (i in l) if (cells[i] == me) mine++ else if (cells[i] != 0) theirs++
            if (theirs == 0) total += when (mine) { 1 -> 1; 2 -> 6; 3 -> 30; 4 -> 100_000; else -> 0 }
            else if (mine == 0) total -= when (theirs) { 1 -> 1; 2 -> 6; 3 -> 30; 4 -> 100_000; else -> 0 }
        }
        return total
    }

    private fun search(cells: IntArray, heights: IntArray, me: Int, depth: Int, low: Int, high: Int): Int {
        val now = value(cells, me)
        if (now < -50_000) return now - depth
        if (depth == 0 || heights.all { it == 6 }) return now
        var best = -1_000_000
        var alpha = low
        for (column in order) if (heights[column] < 6) {
            val at = heights[column] * 7 + column
            cells[at] = me; heights[column]++
            val score = -search(cells, heights, 3 - me, depth - 1, -high, -alpha)
            cells[at] = 0; heights[column]--
            if (score > best) best = score
            if (best > alpha) alpha = best
            if (alpha >= high) break
        }
        return best
    }

    /** Columna que juega el teléfono, mirando [depth] jugadas por delante. */
    fun choose(s: FourState, depth: Int): Int {
        val cells = s.cells.toIntArray()
        val heights = IntArray(7) { s.height(it) }
        return order.filter { heights[it] < 6 }.maxByOrNull { column ->
            val at = heights[column] * 7 + column
            cells[at] = s.turn; heights[column]++
            -search(cells, heights, 3 - s.turn, depth - 1, -1_000_000, 1_000_000).also { cells[at] = 0; heights[column]-- }
        } ?: -1
    }
}
