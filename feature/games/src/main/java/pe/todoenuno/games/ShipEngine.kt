package pe.todoenuno.games

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** Nave espacial. El mundo mide 100 de ancho; el alto depende de la pantalla. */
class ShipGame(val height: Float, private val random: Random = Random.Default) {
    enum class Foe(val radius: Float, val health: Int, val points: Int) {
        DRONE(4.2f, 1, 10), WAVER(4.2f, 1, 15), GUNNER(5f, 3, 30), TANK(6.4f, 7, 50), BOSS(15f, 45, 600)
    }
    enum class Gift { WEAPON, SHIELD, BOMB, LIFE }
    class Enemy(val foe: Foe, var x: Float, var y: Float, val phase: Float, var health: Int) {
        var age = 0f
        var reload = 1f
        var flash = 0f
        val homeX = x
    }
    class Shot(var x: Float, var y: Float, val vx: Float, val vy: Float)
    class Present(var x: Float, var y: Float, val gift: Gift)

    val enemies = mutableListOf<Enemy>()
    val shots = mutableListOf<Shot>()
    val foeShots = mutableListOf<Shot>()
    val gifts = mutableListOf<Present>()
    val events = mutableListOf<GameEvent>()
    var x = 50f
        private set
    var y = height * .82f
        private set
    var tilt = 0f
        private set
    /** Palanca: cada eje entre -1 y 1. */
    var stickX = 0f
    var stickY = 0f
    var firing = false
    var weapon = 1
        private set
    var bombs = 2
        private set
    var lives = 3
        private set
    var shield = 0f
        private set
    var safe = 2f
        private set
    var score = 0
        private set
    var wave = 1
        private set
    private var clock = 0f
    private var spawn = 1.2f
    private var reload = 0f
    private var kills = 0
    val over get() = lives <= 0
    val boss get() = enemies.firstOrNull { it.foe == Foe.BOSS }

    fun drag(dx: Float, dy: Float) {
        x = (x + dx).coerceIn(5f, 95f)
        y = (y + dy).coerceIn(height * .25f, height - 6f)
        tilt = (tilt + dx * .12f).coerceIn(-1f, 1f)
    }

    fun bomb() {
        if (over || bombs <= 0) return
        bombs--
        foeShots.clear()
        enemies.toList().forEach { damage(it, if (it.foe == Foe.BOSS) 15 else 20) }
        events += GameEvent(GameEvent.Kind.SPECIAL, x, y)
    }

    private fun damage(enemy: Enemy, amount: Int) {
        enemy.health -= amount
        enemy.flash = .08f
        if (enemy.health > 0) { events += GameEvent(GameEvent.Kind.HIT, enemy.x, enemy.y + enemy.foe.radius * .6f, enemy.foe.ordinal); return }
        if (!enemies.remove(enemy)) return
        score += enemy.foe.points * (1 + wave / 5)
        kills++
        events += GameEvent(GameEvent.Kind.BREAK, enemy.x, enemy.y, enemy.foe.ordinal)
        if (enemy.foe == Foe.BOSS) {
            foeShots.clear()
            gifts += Present(enemy.x - 8, enemy.y, Gift.LIFE)
            gifts += Present(enemy.x + 8, enemy.y, Gift.WEAPON)
            nextWave()
        } else if (kills % 12 == 0) gifts += Present(enemy.x, enemy.y, when (random.nextInt(10)) { in 0..4 -> Gift.WEAPON; in 5..7 -> Gift.SHIELD; 8 -> Gift.BOMB; else -> Gift.LIFE })
    }

    private fun nextWave() {
        wave++
        clock = 0f
        spawn = 1.5f
        events += GameEvent(GameEvent.Kind.LEVEL, 50f, height / 2)
    }

    private fun hurt() {
        if (safe > 0) return
        if (shield > 0) { shield = 0f; safe = 1f; events += GameEvent(GameEvent.Kind.HIT, x, y); return }
        lives--
        weapon = (weapon - 1).coerceAtLeast(1)
        safe = 2.4f
        foeShots.clear()
        events += GameEvent(GameEvent.Kind.HURT, x, y)
    }

    private fun appear() {
        val roll = random.nextInt(100)
        val foe = when {
            wave >= 4 && roll < 12 -> Foe.TANK
            wave >= 2 && roll < 35 -> Foe.GUNNER
            roll < 65 -> Foe.WAVER
            else -> Foe.DRONE
        }
        val at = 12f + random.nextFloat() * 76f
        if (foe == Foe.DRONE && random.nextInt(3) == 0) {
            val center = at.coerceIn(24f, 76f)
            for (i in -1..1) enemies += Enemy(foe, center + i * 12f, -6f - abs(i) * 7f, 0f, foe.health)
        } else enemies += Enemy(foe, at, -7f, random.nextFloat() * 6f, foe.health)
    }

    private fun shootAt(enemy: Enemy, speed: Float, spread: Float = 0f) {
        val dx = x - enemy.x + spread
        val dy = (y - enemy.y).coerceAtLeast(10f)
        val length = hypot(dx, dy)
        foeShots += Shot(enemy.x, enemy.y + enemy.foe.radius, dx / length * speed, dy / length * speed)
    }

    fun step(dt: Float) {
        if (over) return
        clock += dt; safe = (safe - dt).coerceAtLeast(0f); shield = (shield - dt).coerceAtLeast(0f); reload -= dt
        drag(stickX * 88f * dt, stickY * 88f * dt)
        tilt += (stickX - tilt) * (dt * 7f).coerceAtMost(1f)
        if (firing && reload <= 0) {
            val up = -165f
            when (weapon) {
                1 -> shots += Shot(x, y - 6, 0f, up)
                2 -> { shots += Shot(x - 2.2f, y - 5, 0f, up); shots += Shot(x + 2.2f, y - 5, 0f, up) }
                3 -> { shots += Shot(x, y - 6, 0f, up); shots += Shot(x - 3, y - 4, -16f, up); shots += Shot(x + 3, y - 4, 16f, up) }
                else -> { for (i in -2..2) shots += Shot(x + i * 1.9f, y - 6 + abs(i), i * 15f, up) }
            }
            reload = .17f
            events += GameEvent(GameEvent.Kind.SHOOT, x, y)
        }
        // Cada cinco olas aparece un jefe; las demás duran 22 segundos.
        if (wave % 5 == 0) {
            if (clock > 1.5f && boss == null) enemies += Enemy(Foe.BOSS, 50f, -18f, 0f, Foe.BOSS.health + wave * 5)
        } else {
            spawn -= dt
            if (spawn <= 0 && clock < 22f) { appear(); spawn = (1.25f - wave * .07f).coerceAtLeast(.42f) * (.7f + random.nextFloat() * .6f) }
            if (clock > 22f && enemies.isEmpty()) nextWave()
        }
        val pace = 1f + (wave - 1) * .05f
        shots.forEach { it.x += it.vx * dt; it.y += it.vy * dt }
        foeShots.forEach { it.x += it.vx * dt; it.y += it.vy * dt }
        enemies.forEach { e ->
            e.age += dt; e.flash -= dt; e.reload -= dt
            when (e.foe) {
                Foe.DRONE -> e.y += 30f * pace * dt
                Foe.WAVER -> { e.y += 24f * pace * dt; e.x = (e.homeX + sin(e.age * 2.6f + e.phase) * 16f).coerceIn(5f, 95f) }
                Foe.GUNNER -> { e.y += (if (e.y < height * .28f) 26f else 9f) * pace * dt; if (e.reload <= 0 && e.y > 4) { shootAt(e, 46f); e.reload = 1.9f } }
                Foe.TANK -> { e.y += 12f * pace * dt; if (e.reload <= 0 && e.y > 4) { shootAt(e, 40f, -14f); shootAt(e, 40f, 14f); e.reload = 2.3f } }
                Foe.BOSS -> {
                    if (e.y < 22f) e.y += 18f * dt
                    e.x = 50f + sin(e.age * .8f) * 30f
                    if (e.reload <= 0 && e.y > 15) { for (i in -2..2) shootAt(e, 44f + wave, i * 22f); e.reload = 1.7f }
                }
            }
        }
        shots.toList().forEach { shot ->
            val enemy = enemies.firstOrNull { abs(it.x - shot.x) < it.foe.radius + 1f && abs(it.y - shot.y) < it.foe.radius + 2.4f }
            if (enemy != null) { shots.remove(shot); damage(enemy, 1) } else if (shot.y < -5) shots.remove(shot)
        }
        if (foeShots.removeAll { hypot(it.x - x, it.y - y) < 3.6f }) hurt()
        foeShots.removeAll { it.y > height + 4 || it.x < -4 || it.x > 104 || it.y < -12 }
        enemies.firstOrNull { hypot(it.x - x, it.y - y) < it.foe.radius + 3.2f }?.let { if (safe <= 0) { hurt(); if (it.foe != Foe.BOSS) damage(it, 99) } }
        enemies.removeAll { it.y > height + 8 }
        gifts.forEach { it.y += 20f * dt }
        gifts.toList().forEach { present ->
            if (hypot(present.x - x, present.y - y) < 8.5f) {
                gifts.remove(present)
                when (present.gift) {
                    Gift.WEAPON -> weapon = (weapon + 1).coerceAtMost(4)
                    Gift.SHIELD -> shield = 12f
                    Gift.BOMB -> bombs = (bombs + 1).coerceAtMost(4)
                    Gift.LIFE -> lives = (lives + 1).coerceAtMost(5)
                }
                score += 20
                events += GameEvent(GameEvent.Kind.PICKUP, present.x, present.y)
            } else if (present.y > height + 6) gifts.remove(present)
        }
    }
}
