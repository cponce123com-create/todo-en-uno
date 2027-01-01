package pe.todoenuno.games

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.random.Random

/** Carrera en carretera con curvas, subidas, tráfico y controles de tiempo. */
class RaceGame(private val random: Random = Random.Default) {
    class Car(var z: Float, var x: Float, val speed: Float, val tint: Int) { var ahead = false }

    /** Curva y altura de cada tramo; la pista se cierra sobre sí misma. */
    val curve = FloatArray(SEGMENTS)
    val hill = FloatArray(SEGMENTS + 1)
    val cars = mutableListOf<Car>()
    val events = mutableListOf<GameEvent>()
    var z = 0f
        private set
    var x = 0f
        private set
    var speed = 0f
        private set
    var lean = 0f
        private set
    var steer = 0f
    var braking = false
    var boosting = false
    var nitro = 1f
        private set
    var burning = false
        private set
    var time = 42f
        private set
    var distance = 0f
        private set
    var passed = 0
        private set
    var checkpoints = 0
        private set
    var countdown = 3f
        private set
    /** Giro acumulado del paisaje, para mover las montañas en las curvas. */
    var heading = 0f
        private set
    private var bump = 0f
    private var beep = 4
    val over get() = time <= 0f && speed < MAX * .02f
    val score get() = (distance / SEGMENT / 2).toInt() + passed * 50 + checkpoints * 500

    init {
        var at = 60
        while (at < SEGMENTS - 60) {
            val length = 40 + random.nextInt(70)
            // Un tramo cortado a la mitad dejaría un escalón en la pista.
            if (at + length > SEGMENTS - 60) break
            val bend = (if (random.nextInt(4) == 0) 0f else 1.4f + random.nextFloat() * 3.2f) * if (random.nextBoolean()) 1 else -1
            val rise = if (random.nextInt(3) == 0) 0f else (random.nextFloat() - .45f) * 2400f
            for (i in 0 until length) {
                val ease = (1f - cos(2f * PI.toFloat() * i / length)) / 2f
                curve[at + i] += bend * ease
                hill[at + i] += rise * ease
            }
            at += length
        }
        hill[SEGMENTS] = hill[0]
        repeat(TRAFFIC) { i ->
            cars += Car((i + 1.4f) * TRACK / (TRAFFIC + 1), LANES[random.nextInt(3)], MAX * (.28f + random.nextFloat() * .28f), i % 5)
        }
    }

    fun segment(z: Float) = (z.mod(TRACK) / SEGMENT).toInt().coerceIn(0, SEGMENTS - 1)
    fun heightAt(z: Float): Float {
        val at = z.mod(TRACK) / SEGMENT
        val i = at.toInt().coerceIn(0, SEGMENTS - 1)
        return hill[i] + (hill[i + 1] - hill[i]) * (at - i)
    }
    /** Distancia hacia adelante de [other] respecto al jugador, entre -media pista y +media pista. */
    fun gap(other: Float): Float {
        val raw = (other - z - AHEAD).mod(TRACK)
        return if (raw > TRACK / 2) raw - TRACK else raw
    }

    fun step(dt: Float) {
        if (over) return
        if (countdown > 0) {
            countdown -= dt
            val now = kotlin.math.ceil(countdown).toInt()
            if (now < beep) { beep = now; events += GameEvent(if (now <= 0) GameEvent.Kind.LEVEL else GameEvent.Kind.TICK) }
            return
        }
        time = (time - dt).coerceAtLeast(0f)
        val running = time > 0
        burning = running && boosting && !braking && nitro > 0 && (burning || nitro > .12f)
        nitro = (nitro + if (burning) -dt / 2.4f else dt / 11f).coerceIn(0f, 1f)
        val share = speed / MAX
        val here = segment(z + AHEAD)
        lean += (steer - lean) * (dt * 9f).coerceAtMost(1f)
        x += lean * dt * 2.5f * share.coerceAtMost(1.1f)
        x -= curve[here] * share * share * dt * .24f
        x = x.coerceIn(-2f, 2f)
        heading += curve[here] * share * dt
        val off = abs(x) > 1.05f
        val limit = when { !running -> 0f; burning -> MAX * 1.32f; off -> MAX * .38f; else -> MAX }
        speed = when {
            braking -> speed - MAX * 1.1f * dt
            speed > limit -> speed - MAX * (if (off) 1.3f else .55f) * dt
            else -> (speed + MAX * (if (burning) .7f else .27f) * dt).coerceAtMost(limit)
        }.coerceAtLeast(0f)
        bump -= dt
        val before = z
        z += speed * dt
        distance += speed * dt
        cars.forEach { car ->
            car.z += car.speed * dt
            val gap = gap(car.z)
            if (gap < 420f && gap > -260f && abs(car.x - x) < .5f && speed > car.speed) {
                speed = car.speed * .55f
                z = (z - 60f).coerceAtLeast(0f)
                if (bump <= 0) events += GameEvent(GameEvent.Kind.HURT)
                bump = .5f
            }
            if (gap > 300f) car.ahead = gap < TRACK / 4
            else if (gap < -300f && car.ahead) { car.ahead = false; passed++; events += GameEvent(GameEvent.Kind.PICKUP) }
        }
        val gate = CHECKPOINT * SEGMENT
        if (((before + AHEAD) / gate).toInt() < ((z + AHEAD) / gate).toInt() && running) {
            checkpoints++
            time += (19f - checkpoints * .8f).coerceAtLeast(10.5f)
            events += GameEvent(GameEvent.Kind.SPECIAL)
        }
    }

    companion object {
        const val SEGMENT = 200f
        const val SEGMENTS = 2400
        const val TRACK = SEGMENT * SEGMENTS
        const val CHECKPOINT = 800
        const val MAX = 11500f
        /** El coche se dibuja esta distancia por delante de la cámara. */
        const val AHEAD = 900f
        const val TRAFFIC = 46
        val LANES = floatArrayOf(-.66f, 0f, .66f)
    }
}
