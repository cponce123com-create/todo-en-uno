package pe.todoenuno.games

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los motores no dependen de Android: se juegan partidas enteras con semillas fijas. */
class ArcadeEnginesTest {
    private val dt = 1 / 60f

    @Test fun snakeKeepsTwoQuickTurnsAndRejectsReverse() {
        val g = SnakeGame(14, 20, false, Random(1))
        assertFalse(g.turn(Direction.LEFT))
        assertTrue(g.turn(Direction.UP)); assertTrue(g.turn(Direction.LEFT)); assertFalse(g.turn(Direction.DOWN))
        val head = g.body.first()
        g.step(); assertEquals(GridPoint(head.x, head.y - 1), g.body.first())
        g.step(); assertEquals(GridPoint(head.x - 1, head.y - 1), g.body.first())
        assertFalse(g.over)
    }
    @Test fun snakeWallsLoseAndOpenEdgesWrap() {
        val closed = SnakeGame(14, 20, false, Random(1)).apply { turn(Direction.UP); repeat(11) { step() } }
        assertTrue(closed.lost)
        val open = SnakeGame(14, 20, true, Random(1)).apply { turn(Direction.UP); repeat(11) { step() } }
        assertFalse(open.lost)
        assertTrue(open.body.all { it.x in 0 until 14 && it.y in 0 until 20 })
    }
    @Test fun snakeGrowsWhenEating() {
        val g = SnakeGame(14, 20, false, Random(1))
        var gained = 0
        while (gained == 0) gained = g.step()
        assertEquals(10, g.score); assertEquals(4, g.body.size)
    }

    @Test fun bricksBallStaysInsideAndLevelsAdvance() {
        val g = BricksGame(170f, Random(3))
        var frames = 0
        while (g.level < 2 && !g.over && frames++ < 60 * 400) {
            if (g.held) g.act()
            g.balls.filter { it.vy > 0 }.maxByOrNull { it.y }?.let { g.moveTo(it.x + (frames / 40 % 5 - 2) * 2.5f) }
            g.step(dt); g.events.clear()
            assertTrue(g.balls.all { it.x in 0f..100f && it.y > 0f })
            assertTrue(g.paddle - g.half >= -.01f && g.paddle + g.half <= 100.01f)
        }
        assertEquals(2, g.level)
    }
    @Test fun bricksLosingTheBallCostsOneLife() {
        val g = BricksGame(170f, Random(3)).apply { act() }
        g.moveTo(0f)
        var frames = 0
        while (g.lives == 3 && frames++ < 60 * 200) { g.balls.firstOrNull()?.let { g.moveTo(if (it.x > 50) 0f else 100f) }; g.step(dt) }
        assertEquals(2, g.lives); assertTrue(g.held)
    }

    @Test fun shipStaysOnScreenAndBombClearsShots() {
        val g = ShipGame(190f, Random(2)).apply { stickX = 1f; stickY = 1f; firing = true }
        repeat(60 * 8) { g.step(dt); assertTrue(g.x in 5f..95f && g.y < 190f) }
        val bombs = g.bombs
        g.bomb()
        assertEquals(bombs - 1, g.bombs); assertTrue(g.foeShots.isEmpty())
    }
    @Test fun shipGameEndsWithoutPlayer() {
        val g = ShipGame(190f, Random(2))
        var frames = 0
        while (!g.over && frames++ < 60 * 600) { g.step(dt); g.events.clear() }
        assertTrue(g.over); assertEquals(0, g.lives)
    }

    @Test fun raceEndsWithoutCheckpointsAndRewardsOvertaking() {
        val still = RaceGame(Random(1)).apply { braking = true }
        repeat(60 * 50) { still.step(dt) }
        assertTrue(still.over); assertEquals(0, still.score)
        val g = RaceGame(Random(1))
        var frames = 0
        while (!g.over && frames++ < 60 * 900) {
            val near = g.cars.filter { g.gap(it.z) in 0f..5000f }
            val lane = RaceGame.LANES.minByOrNull { l -> near.filter { abs(it.x - l) < .5f }.sumOf { (6000 - g.gap(it.z)).toDouble() } + abs(l - g.x) * 400 }!!
            g.steer = ((lane - g.x) * 3f + g.curve[g.segment(g.z + RaceGame.AHEAD)] * .1f).coerceIn(-1f, 1f)
            g.step(dt); g.events.clear()
        }
        assertTrue(g.over); assertTrue(g.checkpoints >= 3); assertTrue(g.passed > 20)
    }
    @Test fun raceTrackClosesSmoothly() = repeat(20) { seed ->
        val g = RaceGame(Random(seed))
        assertEquals(g.hill[0], g.hill[RaceGame.SEGMENTS])
        for (i in 1..RaceGame.SEGMENTS) assertTrue(abs(g.hill[i] - g.hill[i - 1]) < RaceGame.SEGMENT)
    }

    @Test fun llamaJumpsTwiceAndLands() {
        val g = LlamaGame(200f, Random(1))
        g.jump(); g.step(dt); assertFalse(g.grounded)
        repeat(12) { g.step(dt) }
        g.jump(); val high = g.y; g.step(dt); assertTrue(g.y > high)
        g.jump(); g.releaseJump()
        repeat(150) { g.step(dt) }
        assertTrue(g.grounded)
    }
    /** Cada obstáculo debe poder superarse con un solo salto o agachándose. */
    @Test fun llamaCanClearEveryObstacle() = repeat(8) { seed ->
        val g = LlamaGame(200f, Random(seed))
        var frames = 0
        while (!g.over && frames++ < 60 * 120) {
            val next = g.obstacles.filter { it.x + it.block.w > LlamaGame.X }.minByOrNull { it.x }
            g.crouching = false
            if (next != null) {
                val eta = (next.x - LlamaGame.X - LlamaGame.WIDTH) / g.speed
                if (next.block == LlamaGame.Block.CONDOR) g.crouching = eta < .3f
                else if (eta in 0f..(.24f) && g.grounded) g.jump()
                if (!g.grounded && eta < -.1f) g.releaseJump()
            }
            g.step(dt); g.events.clear()
        }
        assertTrue("semilla $seed: ${g.traveled}", g.traveled > 5000f)
    }

    @Test fun hockeyAlwaysReachesAWinner() = HockeyGame.Rival.entries.filter { it != HockeyGame.Rival.FRIEND }.forEach { rival ->
        val g = HockeyGame(190f, rival, Random(4))
        var frames = 0
        while (!g.over && frames++ < 60 * 900) {
            val m = g.mallets[0]; val p = g.puck
            if (p.y > 95 && p.y < m.y) g.aim(0, m.x + (p.x - m.x).coerceIn(-2f, 2f), m.y + (p.y - m.y).coerceIn(-2f, 2f))
            else g.aim(0, m.x + (50 - m.x + (p.x - 50) * .4f).coerceIn(-1.5f, 1.5f), m.y + (165 - m.y).coerceIn(-1.5f, 1.5f))
            g.step(dt); g.events.clear()
            assertTrue(p.x in 0f..100f)
            assertTrue(g.mallets[1].y < 95f && m.y > 95f)
        }
        assertTrue("$rival", g.over)
    }
    /** El disco se quedaba quieto cuando los dos mazos lo apretaban en el centro. */
    @Test fun hockeyPuckEscapesFromBetweenMallets() {
        val g = HockeyGame(190f, HockeyGame.Rival.FRIEND, Random(1))
        repeat(70) { g.step(dt) }
        g.puck.x = 50f; g.puck.y = 95f; g.puck.vx = 0f; g.puck.vy = 0f
        g.aim(0, 50f, 95f); g.aim(1, 50f, 95f)
        var far = 0f
        repeat(30) { g.step(dt); far = maxOf(far, abs(g.puck.x - 50f)) }
        assertTrue("$far", far > 10f)
    }
}
