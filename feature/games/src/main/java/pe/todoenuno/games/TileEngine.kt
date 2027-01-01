package pe.todoenuno.games

import kotlin.random.Random

// Kotlin adaptation of 2048's directed traversal / single merge rules.
// Copyright (c) 2014 Gabriele Cirulli. MIT: assets/licenses/2048.txt.
data class TileState(val cells: List<Int>, val score: Int = 0) {
    val top get() = cells.max()
    val lost get() = !TileEngine.movesAvailable(cells)
}

/** Recorrido de una ficha en una jugada, para animarla. */
data class TileMove(val from: Int, val to: Int, val value: Int)

object TileEngine {
    fun start(r: Random = Random.Default) = spawn(spawn(TileState(List(16) { 0 }), r), r)

    private fun spawn(s: TileState, r: Random): TileState {
        val free = s.cells.indices.filter { s.cells[it] == 0 }
        if (free.isEmpty()) return s
        val next = s.cells.toMutableList()
        next[free[r.nextInt(free.size)]] = if (r.nextDouble() < .9) 2 else 4
        return s.copy(cells = next)
    }

    private fun line(d: Direction, line: Int) = (0..3).map { at ->
        when (d) {
            Direction.LEFT -> line * 4 + at
            Direction.RIGHT -> line * 4 + 3 - at
            Direction.UP -> at * 4 + line
            Direction.DOWN -> (3 - at) * 4 + line
        }
    }

    /** Fichas que se deslizan y a dónde llegan, sin la ficha nueva. */
    fun trace(s: TileState, d: Direction): List<TileMove> = (0..3).flatMap { row ->
        val cells = line(d, row)
        val moves = mutableListOf<TileMove>()
        var at = -1
        var open = 0
        cells.forEach { index ->
            val value = s.cells[index]
            if (value != 0) {
                if (value == open) open = 0 else { at++; open = value }
                moves += TileMove(index, cells[at], value)
            }
        }
        moves
    }

    fun move(s: TileState, d: Direction, r: Random = Random.Default): TileState {
        val moves = trace(s, d)
        if (moves.all { it.from == it.to }) return s
        val next = MutableList(16) { 0 }
        var added = 0
        moves.groupBy { it.to }.forEach { (to, group) ->
            next[to] = group.sumOf { it.value }
            if (group.size == 2) added += next[to]
        }
        return spawn(TileState(next, s.score + added), r)
    }

    fun movesAvailable(cells: List<Int>) = cells.any { it == 0 } || cells.indices.any { i ->
        (i % 4 < 3 && cells[i] == cells[i + 1]) || (i / 4 < 3 && cells[i] == cells[i + 4])
    }

    fun encode(s: TileState) = "${s.score};${s.cells.joinToString(",")}"
    fun decode(raw: String?): TileState? = runCatching {
        val parts = raw!!.split(';')
        require(parts.size == 2)
        val score = parts[0].toInt()
        require(score >= 0)
        val cells = parts[1].split(',').map { it.toInt() }
        require(cells.size == 16 && cells.all { it == 0 || (it in 2..131072 && (it and (it - 1)) == 0) })
        require(cells.count { it != 0 } >= 2)
        TileState(cells, score)
    }.getOrNull()
}
