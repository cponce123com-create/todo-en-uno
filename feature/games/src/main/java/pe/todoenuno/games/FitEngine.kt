package pe.todoenuno.games

import kotlin.random.Random

/** Pieza del juego de encajar: sus casillas a partir de (0, 0) y su color. */
data class FitPiece(val shape: Int, val tint: Int) {
    val cells get() = FitEngine.shapes[shape]
    val width get() = cells.maxOf { it.x } + 1
    val height get() = cells.maxOf { it.y } + 1
}

data class FitState(val board: List<Int>, val tray: List<FitPiece?>, val score: Int = 0, val combo: Int = 0) {
    val lost get() = tray.filterNotNull().none { piece -> (0 until FitEngine.SIZE * FitEngine.SIZE).any { FitEngine.fits(board, piece, it % FitEngine.SIZE, it / FitEngine.SIZE) } }
}

/** Resultado de colocar: el estado nuevo y las casillas que se limpiaron. */
data class FitPlay(val state: FitState, val cleared: Set<Int>, val lines: Int, val gained: Int)

object FitEngine {
    const val SIZE = 8
    private fun shape(text: String) = text.split('/').flatMapIndexed { y, row -> row.mapIndexedNotNull { x, c -> if (c == '#') GridPoint(x, y) else null } }
    val shapes = listOf(
        "#", "##", "#/#", "###", "#/#/#", "####", "#/#/#/#", "#####", "#/#/#/#/#",
        "##/##", "###/###", "##/##/##", "###/###/###",
        "#./##", ".#/##", "##/#.", "##/.#",
        "#../###", "..#/###", "###/#..", "###/..#", "##/#./#.", "##/.#/.#", "#./#./##", ".#/.#/##",
        ".#./###", "###/.#.", "#./##/#.", ".#/##/.#", ".##/##.", "##./.##", "#./##/.#", ".#/##/#.",
        "#../#../###", "..#/..#/###", "###/#../#..", "###/..#/..#",
    ).map(::shape)

    fun fits(board: List<Int>, piece: FitPiece, x: Int, y: Int) = piece.cells.all {
        val cx = x + it.x; val cy = y + it.y
        cx in 0 until SIZE && cy in 0 until SIZE && board[cy * SIZE + cx] == 0
    }

    /** Reparte tres piezas; al menos una tiene sitio si el tablero lo permite. */
    fun deal(board: List<Int>, r: Random = Random.Default): List<FitPiece> {
        fun any() = FitPiece(r.nextInt(shapes.size), 1 + r.nextInt(6))
        repeat(40) {
            val tray = List(3) { any() }
            if (!FitState(board, tray).lost) return tray
        }
        val small = shapes.indices.filter { shapes[it].size <= 3 }.firstOrNull { !FitState(board, listOf(FitPiece(it, 1))).lost } ?: 0
        return listOf(FitPiece(small, 1 + r.nextInt(6)), any(), any())
    }

    fun start(r: Random = Random.Default) = List(SIZE * SIZE) { 0 }.let { FitState(it, deal(it, r)) }

    /** Filas y columnas que quedarían completas al colocar la pieza. */
    fun clears(board: List<Int>, piece: FitPiece, x: Int, y: Int): Pair<Set<Int>, Int> {
        val filled = piece.cells.map { (y + it.y) * SIZE + x + it.x }.toSet()
        fun full(i: Int) = board[i] != 0 || i in filled
        val rows = (0 until SIZE).filter { row -> (0 until SIZE).all { full(row * SIZE + it) } }
        val columns = (0 until SIZE).filter { column -> (0 until SIZE).all { full(it * SIZE + column) } }
        return (rows.flatMap { row -> (0 until SIZE).map { row * SIZE + it } } + columns.flatMap { column -> (0 until SIZE).map { it * SIZE + column } }).toSet() to rows.size + columns.size
    }

    fun place(s: FitState, slot: Int, x: Int, y: Int, r: Random = Random.Default): FitPlay? {
        val piece = s.tray.getOrNull(slot) ?: return null
        if (!fits(s.board, piece, x, y)) return null
        val (cleared, lines) = clears(s.board, piece, x, y)
        val board = s.board.toMutableList()
        piece.cells.forEach { board[(y + it.y) * SIZE + x + it.x] = piece.tint }
        cleared.forEach { board[it] = 0 }
        val combo = if (lines > 0) s.combo + 1 else 0
        val gained = piece.cells.size + if (lines > 0) lines * lines * 10 * combo.coerceAtMost(8) else 0
        val tray = s.tray.toMutableList().also { it[slot] = null }
        return FitPlay(FitState(board, if (tray.all { it == null }) deal(board, r) else tray, s.score + gained, combo), cleared, lines, gained)
    }

    fun encode(s: FitState) = listOf(s.score, s.combo, s.board.joinToString(""), s.tray.joinToString(",") { it?.run { "$shape:$tint" } ?: "-" }).joinToString(";")
    fun decode(raw: String?): FitState? = runCatching {
        val (score, combo, board, tray) = raw!!.split(';')
        val cells = board.map { it.digitToInt() }
        require(cells.size == SIZE * SIZE && cells.all { it in 0..6 })
        val pieces = tray.split(',').map { if (it == "-") null else it.split(':').let { (a, b) -> FitPiece(a.toInt(), b.toInt()).also { p -> require(p.shape in shapes.indices && p.tint in 1..6) } } }
        require(pieces.size == 3 && pieces.any { it != null })
        FitState(cells, pieces, score.toInt(), combo.toInt())
    }.getOrNull()
}
