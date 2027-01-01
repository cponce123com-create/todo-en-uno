package pe.todoenuno.games

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Efectos sintetizados: cada uno es una o varias notas que se generan la primera vez que se abre un juego. */
enum class Sound(internal val volume: Float, internal vararg val notes: Note) {
    TICK(.25f, Note(620f, 560f, .03f, Wave.SINE)),
    BOUNCE(.4f, Note(330f, 430f, .06f, Wave.TRIANGLE)),
    HIT(.4f, Note(240f, 170f, .07f, Wave.TRIANGLE)),
    BREAK(.45f, Note(520f, 180f, .1f, Wave.SQUARE), Note(0f, 0f, .09f, Wave.NOISE)),
    PICKUP(.45f, Note(780f, 780f, .06f, Wave.SINE), Note(1170f, 1170f, .11f, Wave.SINE)),
    SHOOT(.16f, Note(900f, 320f, .07f, Wave.SQUARE)),
    HURT(.6f, Note(260f, 70f, .3f, Wave.SQUARE), Note(0f, 0f, .16f, Wave.NOISE)),
    LEVEL(.5f, Note(523f, 523f, .09f, Wave.TRIANGLE), Note(659f, 659f, .09f, Wave.TRIANGLE), Note(784f, 784f, .2f, Wave.TRIANGLE)),
    SPECIAL(.55f, Note(180f, 760f, .28f, Wave.TRIANGLE), Note(0f, 0f, .2f, Wave.NOISE)),
    GOAL(.55f, Note(392f, 392f, .1f, Wave.SQUARE), Note(587f, 587f, .24f, Wave.SQUARE)),
    JUMP(.35f, Note(300f, 620f, .12f, Wave.TRIANGLE)),
    PLACE(.45f, Note(210f, 130f, .07f, Wave.SINE)),
    WIN(.55f, Note(523f, 523f, .1f, Wave.TRIANGLE), Note(659f, 659f, .1f, Wave.TRIANGLE), Note(784f, 784f, .1f, Wave.TRIANGLE), Note(1046f, 1046f, .34f, Wave.TRIANGLE)),
    LOSE(.55f, Note(392f, 370f, .16f, Wave.TRIANGLE), Note(311f, 294f, .16f, Wave.TRIANGLE), Note(233f, 196f, .38f, Wave.TRIANGLE));

    internal enum class Wave { SINE, TRIANGLE, SQUARE, NOISE }
    internal class Note(val from: Float, val to: Float, val seconds: Float, val wave: Wave)

    internal fun samples(): ShortArray {
        val random = Random(ordinal)
        return notes.flatMap { note ->
            val count = (note.seconds * RATE).toInt()
            var phase = 0.0
            List(count) { i ->
                val at = i / count.toFloat()
                phase += (note.from + (note.to - note.from) * at) / RATE
                val turn = phase % 1.0
                val raw = when (note.wave) {
                    Wave.SINE -> sin(2 * PI * turn)
                    Wave.TRIANGLE -> 1 - 4 * kotlin.math.abs(turn - .5)
                    Wave.SQUARE -> if (turn < .5) .5 else -.5
                    Wave.NOISE -> random.nextDouble(-.6, .6)
                }
                // Entrada y salida suaves para que no se oigan chasquidos.
                val edge = minOf(1f, i / 60f, (count - i) / 120f)
                (raw * edge * exp(-2.6 * at) * 30000).toInt().toShort()
            }
        }.toShortArray()
    }

    internal companion object { const val RATE = 22050 }
}

internal class SoundBox(context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val ids = IntArray(Sound.entries.size)
    private val last = LongArray(Sound.entries.size)
    private val folder = File(context.cacheDir, "sonidos_juegos_1")

    /** Se llama fuera del hilo principal. */
    fun load() {
        folder.mkdirs()
        Sound.entries.forEach { sound ->
            val file = File(folder, "${sound.name}.wav")
            if (file.length() < 100) file.writeBytes(wav(sound.samples()))
            ids[sound.ordinal] = pool.load(file.path, 1)
        }
    }

    fun play(sound: Sound) {
        val now = System.nanoTime()
        if (now - last[sound.ordinal] < 45_000_000) return
        last[sound.ordinal] = now
        val id = ids[sound.ordinal]
        if (id != 0) pool.play(id, sound.volume, sound.volume, 1, 0, 1f)
    }
    fun release() = pool.release()

    private fun wav(samples: ShortArray): ByteArray {
        val bytes = samples.size * 2
        return ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + bytes); put("WAVEfmt ".toByteArray()); putInt(16)
            putShort(1); putShort(1); putInt(Sound.RATE); putInt(Sound.RATE * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(bytes)
            samples.forEach { putShort(it) }
        }.array()
    }
}
