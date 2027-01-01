package pe.todoenuno.games

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PuzzleEnginesTest {
    private fun row(vararg v: Int) = v.toList() + List(12) { 0 }

    @Test fun tilesMergeOncePerMove() {
        val s = TileEngine.move(TileState(row(2, 2, 2, 2)), Direction.LEFT, Random(1))
        assertEquals(listOf(4, 4), s.cells.take(2)); assertEquals(8, s.score)
        assertEquals(listOf(8, 2), TileEngine.move(TileState(row(4, 4, 2, 0)), Direction.LEFT, Random(1)).cells.take(2))
        assertEquals(listOf(2, 8), TileEngine.move(TileState(row(2, 0, 4, 4)), Direction.RIGHT, Random(1)).cells.slice(2..3))
    }
    @Test fun tilesIgnoreUselessMovesAndContinueAfter2048() {
        val s = TileState(row(2, 4, 0, 0))
        assertTrue(s === TileEngine.move(s, Direction.LEFT))
        val won = TileEngine.move(TileState(row(1024, 1024, 0, 0)), Direction.LEFT, Random(1))
        assertEquals(2048, won.top)
        assertFalse(won === TileEngine.move(won, Direction.DOWN, Random(1)))
        assertEquals(won, TileEngine.decode(TileEngine.encode(won)))
    }
    @Test fun tileTraceMatchesResult() = repeat(200) { seed ->
        var s = TileEngine.start(Random(seed))
        repeat(20) {
            val d = Direction.entries[(seed + it) % 4]
            val trace = TileEngine.trace(s, d)
            val next = TileEngine.move(s, d, Random(seed))
            assertEquals(s.cells.sum(), trace.sumOf { m -> m.value })
            if (next !== s) trace.groupBy { m -> m.to }.forEach { (to, group) -> assertEquals(group.sumOf { m -> m.value }, next.cells[to]) }
            s = next
        }
    }
    @Test fun tilesRejectDamagedSaves() {
        assertNull(TileEngine.decode(null)); assertNull(TileEngine.decode("x")); assertNull(TileEngine.decode("0;3,2,0"))
        assertNull(TileEngine.decode("-1;" + row(2, 2, 0, 0).joinToString(",")))
    }

    @Test fun fitClearsRowsAndColumnsTogether() {
        // Falta solo la esquina: completarla limpia su fila y su columna.
        val board = List(64) { if (it != 0 && (it < 8 || it % 8 == 0)) 1 else 0 }
        val play = FitEngine.place(FitState(board, listOf(FitPiece(0, 2), FitPiece(0, 3), null)), 0, 0, 0)!!
        assertEquals(2, play.lines); assertEquals(15, play.cleared.size); assertTrue(play.state.board.all { it == 0 })
        assertEquals(1, play.state.combo); assertEquals(41, play.gained)
    }
    @Test fun fitNeverOverlapsAndAlwaysDealsAPlayablePiece() = repeat(20) { seed ->
        val r = Random(seed)
        var s = FitEngine.start(r)
        var turns = 0
        while (!s.lost && turns++ < 400) {
            val options = s.tray.flatMapIndexed { slot, p -> if (p == null) emptyList() else (0 until 64).filter { FitEngine.fits(s.board, p, it % 8, it / 8) }.map { slot to it } }
            val (slot, at) = options[r.nextInt(options.size)]
            val before = s.board.count { it != 0 }
            val play = FitEngine.place(s, slot, at % 8, at / 8, r)!!
            assertEquals(before + s.tray[slot]!!.cells.size - play.cleared.size, play.state.board.count { it != 0 })
            s = play.state
            assertEquals(s, FitEngine.decode(FitEngine.encode(s)))
        }
        assertTrue(s.lost)
    }

    @Test fun minesFirstTouchIsAlwaysSafe() = repeat(100) { seed ->
        val g = MinesGame(10, 15, 24, Random(seed))
        g.dig(seed % 150)
        assertFalse(g.lost); assertEquals(24, g.mine.count { it }); assertEquals(0, g.number(seed % 150))
    }
    @Test fun minesFlagsProtectAndNumbersOpenNeighbours() {
        val g = MinesGame(10, 15, 24, Random(5)).apply { dig(75) }
        val mine = g.mine.indices.first { g.mine[it] }
        g.toggleFlag(mine); assertFalse(g.dig(mine)); assertFalse(g.lost)
        g.mine.indices.filter { g.mine[it] && !g.flag[it] }.forEach { g.toggleFlag(it) }
        var guard = 0
        while (!g.won && guard++ < 50) g.open.indices.filter { g.open[it] && g.number(it) > 0 }.forEach { g.dig(it) }
        (0 until g.size).filter { !g.mine[it] && !g.open[it] }.forEach { g.dig(it) }
        assertTrue(g.won)
    }

    @Test fun sudokuHasExactlyOneSolution() = (0..2).forEach { level ->
        repeat(4) { seed ->
            val s = SudokuState.start(level, Random(seed))
            assertEquals(1, SudokuEngine.solutions(s.puzzle.given.toIntArray()))
            assertTrue(s.puzzle.given.indices.all { s.puzzle.given[it] == 0 || s.puzzle.given[it] == s.puzzle.solution[it] })
            assertEquals(s, SudokuState.decode(s.encode()))
        }
    }
    @Test fun sudokuCountsMistakesAndCleansNotes() {
        val s = SudokuState.start(0, Random(1))
        val at = s.values.indexOf(0)
        val right = s.puzzle.solution[at]
        val other = s.values.indices.first { it != at && s.values[it] == 0 && SudokuEngine.related(it, at) }
        val noted = s.note(other, right)
        val wrong = noted.write(at, right % 9 + 1)
        assertEquals(1, wrong.mistakes); assertTrue(wrong.wrong(at))
        val fixed = wrong.write(at, right)
        assertFalse(fixed.wrong(at)); assertEquals(0, fixed.notes[other])
        val given = s.values.indexOfFirst { it != 0 }
        assertEquals(s, s.write(given, 5)); assertEquals(s, s.erase(given))
        var done = s
        s.values.indices.filter { s.values[it] == 0 }.forEach { done = done.write(it, s.puzzle.solution[it]) }
        assertTrue(done.won)
    }

    @Test fun solitaireNeverLosesCards() = listOf(1, 3).forEach { draw ->
        repeat(60) { seed ->
            var s = SolitaireState.start(draw, Random(seed))
            var idle = 0
            while (!s.won && idle < 40) {
                val hint = s.hint()
                s = if (hint != null) { idle = 0; s.move(hint.first, hint.second)!! } else { idle++; s.deal() }
                while (s.solved) s = s.finishStep()!!
                assertNotNull("semilla $seed", SolitaireState.decode(s.encode()))
            }
        }
    }
    @Test fun solitaireRules() {
        val s = SolitaireState(emptyList(), listOf(13), List(4) { 0 }, List(7) { when (it) { 0 -> Pile(emptyList(), listOf(1)); 1 -> Pile(listOf(30), listOf(12, 24)); else -> Pile(emptyList(), emptyList()) } })
        // As de corazones sobre el dos de picas; el as no va a una columna vacía; el rey sí.
        assertNotNull(s.move(Spot.Waste, Spot.Table(0))); assertNull(s.move(Spot.Waste, Spot.Table(2)))
        assertEquals(Spot.Home(1), s.target(Spot.Waste))
        val moved = s.move(Spot.Table(1, 0), Spot.Table(3))!!
        assertEquals(listOf(12, 24), moved.table[3].up); assertEquals(Pile(emptyList(), listOf(30)), moved.table[1])
    }

    @Test fun fourDetectsEveryDirection() {
        fun play(vararg c: Int) = c.fold(FourState()) { s, column -> s.drop(column)!! }
        assertEquals(1, play(0, 0, 1, 1, 2, 2, 3).winner)
        assertEquals(1, play(0, 1, 0, 1, 0, 1, 0).winner)
        assertEquals(1, play(0, 1, 1, 2, 2, 3, 2, 3, 3, 5, 3).winner)
        assertNull(play(0, 0, 0, 0, 0, 0).drop(0))
    }
    @Test fun fourBlocksAndFinishes() {
        val threat = listOf(0, 6, 1, 6, 2).fold(FourState()) { s, c -> s.drop(c)!! }
        assertEquals(3, FourEngine.choose(threat, 3))
        val chance = listOf(0, 3, 1, 3, 6, 3, 0).fold(FourState()) { s, c -> s.drop(c)!! }
        assertEquals(3, FourEngine.choose(chance, 3))
    }
}
