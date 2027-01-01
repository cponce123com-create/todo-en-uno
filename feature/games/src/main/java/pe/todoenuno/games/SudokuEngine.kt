package pe.todoenuno.games

import kotlin.random.Random

data class SudokuPuzzle(val given: List<Int>, val solution: List<Int>)

object SudokuEngine {
    private fun box(i: Int) = i / 27 * 3 + i % 9 / 3
    /** Casillas que comparten fila, columna o bloque. */
    fun related(a: Int, b: Int) = a != b && (a / 9 == b / 9 || a % 9 == b % 9 || box(a) == box(b))

    /** Cuenta soluciones hasta [limit], empezando siempre por la casilla con menos opciones. */
    fun solutions(cells: IntArray, limit: Int = 2, random: Random? = null, found: (IntArray) -> Unit = {}): Int {
        val rows = IntArray(9); val columns = IntArray(9); val boxes = IntArray(9)
        cells.forEachIndexed { i, v ->
            if (v != 0) {
                val bit = 1 shl v
                if (rows[i / 9] and bit != 0 || columns[i % 9] and bit != 0 || boxes[box(i)] and bit != 0) return 0
                rows[i / 9] = rows[i / 9] or bit; columns[i % 9] = columns[i % 9] or bit; boxes[box(i)] = boxes[box(i)] or bit
            }
        }
        var count = 0
        fun search() {
            var best = -1; var options = 0; var least = 10
            for (i in 0 until 81) if (cells[i] == 0) {
                val mask = 0x3FE and (rows[i / 9] or columns[i % 9] or boxes[box(i)]).inv()
                val n = Integer.bitCount(mask)
                if (n < least) { least = n; best = i; options = mask; if (n <= 1) break }
            }
            if (best < 0) { count++; found(cells); return }
            val values = (1..9).filter { options and (1 shl it) != 0 }.let { if (random != null) it.shuffled(random) else it }
            for (v in values) {
                val bit = 1 shl v
                cells[best] = v
                rows[best / 9] += bit; columns[best % 9] += bit; boxes[box(best)] += bit
                search()
                rows[best / 9] -= bit; columns[best % 9] -= bit; boxes[box(best)] -= bit
                cells[best] = 0
                if (count >= limit) return
            }
        }
        search()
        return count
    }

    /** Quita números de un tablero completo mientras la solución siga siendo única. */
    fun create(clues: Int, random: Random = Random.Default): SudokuPuzzle {
        var solution = emptyList<Int>()
        solutions(IntArray(81), 1, random) { solution = it.toList() }
        val cells = solution.toIntArray()
        var left = 81
        for (i in (0 until 81).shuffled(random)) {
            if (left <= clues) break
            val value = cells[i]
            cells[i] = 0
            if (solutions(cells.copyOf()) == 1) left-- else cells[i] = value
        }
        return SudokuPuzzle(cells.toList(), solution)
    }
}

/** Partida en curso: valores escritos y notas (un bit por cifra). */
data class SudokuState(val puzzle: SudokuPuzzle, val values: List<Int>, val notes: List<Int> = List(81) { 0 },
                       val level: Int = 0, val mistakes: Int = 0, val seconds: Int = 0) {
    val won get() = values == puzzle.solution
    val lost get() = mistakes >= 3
    fun wrong(i: Int) = values[i] != 0 && values[i] != puzzle.solution[i]
    fun remaining(digit: Int) = 9 - values.indices.count { values[it] == digit && !wrong(it) }

    fun write(i: Int, digit: Int): SudokuState {
        if (won || lost || puzzle.given[i] != 0 || values[i] == puzzle.solution[i]) return this
        if (digit == values[i]) return copy(values = values.toMutableList().also { it[i] = 0 })
        val right = digit == puzzle.solution[i]
        // Al acertar se borra esa cifra de las notas de su fila, columna y bloque.
        val cleaned = notes.mapIndexed { at, mask -> if (at == i) 0 else if (right && SudokuEngine.related(at, i)) mask and (1 shl digit).inv() else mask }
        return copy(values = values.toMutableList().also { it[i] = digit }, notes = cleaned, mistakes = mistakes + if (right) 0 else 1)
    }
    fun note(i: Int, digit: Int) = if (won || lost || values[i] != 0) this else copy(notes = notes.toMutableList().also { it[i] = it[i] xor (1 shl digit) })
    fun erase(i: Int) = if (won || lost || puzzle.given[i] != 0 || values[i] == puzzle.solution[i]) this
        else copy(values = values.toMutableList().also { it[i] = 0 }, notes = notes.toMutableList().also { it[i] = 0 })

    fun encode() = listOf(puzzle.given.joinToString(""), puzzle.solution.joinToString(""), values.joinToString(""), notes.joinToString(","), level, mistakes, seconds).joinToString(";")

    companion object {
        fun start(level: Int, random: Random = Random.Default) = SudokuEngine.create(listOf(42, 34, 27)[level], random).let { SudokuState(it, it.given, level = level) }
        fun decode(raw: String?): SudokuState? = runCatching {
            val p = raw!!.split(';')
            fun cells(text: String, from: Int) = text.map { it.digitToInt() }.also { c -> require(c.size == 81 && c.all { it in from..9 }) }
            val puzzle = SudokuPuzzle(cells(p[0], 0), cells(p[1], 1))
            val notes = p[3].split(',').map { it.toInt() }
            require(notes.size == 81)
            SudokuState(puzzle, cells(p[2], 0), notes, p[4].toInt().coerceIn(0, 2), p[5].toInt(), p[6].toInt())
        }.getOrNull()
    }
}
