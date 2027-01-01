package pe.todoenuno.games

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import pe.todoenuno.design.*
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.media.AudioManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.nativeCanvas
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Récords, partidas guardadas y opciones. Todo se queda en el teléfono. */
class GameStore(context: Context) {
    private val prefs = context.getSharedPreferences("juegos", Context.MODE_PRIVATE)

    init {
        // El tablero y el récord de 2048 de la versión anterior siguen valiendo.
        if (!prefs.contains("migrado")) {
            val old = context.getSharedPreferences("offline_puzzle_progress", Context.MODE_PRIVATE).getString("2048", null)
            val best = context.getSharedPreferences("offline_games", Context.MODE_PRIVATE).getInt("best_2048", 0)
            prefs.edit().putBoolean("migrado", true).apply {
                if (old != null) putString("save_2048", old)
                if (best > 0) putInt("best_2048", best)
            }.apply()
        }
    }
    fun best(key: String) = prefs.getInt("best_$key", 0)
    fun best(key: String, value: Int) = prefs.edit().putInt("best_$key", value).apply()
    fun saved(key: String): String? = prefs.getString("save_$key", null)
    fun save(key: String, value: String?) = prefs.edit().putString("save_$key", value).apply()
    fun option(key: String, fallback: Int) = prefs.getInt("option_$key", fallback)
    fun setOption(key: String, value: Int) = prefs.edit().putInt("option_$key", value).apply()
    fun flag(key: String, fallback: Boolean) = prefs.getBoolean("flag_$key", fallback)
    fun setFlag(key: String, value: Boolean) = prefs.edit().putBoolean("flag_$key", value).apply()
    var last: String?
        get() = prefs.getString("last", null)
        set(value) = prefs.edit().putString("last", value).apply()
}

enum class Phase { MENU, PLAYING, PAUSED, ENDING, OVER }

class Ending(val won: Boolean, val title: String, val detail: String)

/** Estado compartido por todos los juegos: fase, marcador, récord, sonido y vibración. */
@Stable
class Play internal constructor(val info: GameInfo, val store: GameStore, private val box: SoundBox, private val view: View, loud: Boolean) {
    var phase by mutableStateOf(Phase.MENU)
    /** Cambia en cada cuadro: el dibujo lo lee para repintarse sin recomponer nada más. */
    var frame by mutableIntStateOf(0)
        internal set
    var score by mutableIntStateOf(0)
    var lives by mutableIntStateOf(0)
    var level by mutableIntStateOf(0)
    var best by mutableIntStateOf(store.best(info.id))
        private set
    var record by mutableStateOf(false)
        private set
    var ending by mutableStateOf<Ending?>(null)
        private set
    var sound by mutableStateOf(store.flag("sound", loud))
        private set
    var buzz by mutableStateOf(store.flag("buzz", true))
        private set
    var lefty by mutableStateOf(store.flag("lefty", false))
        private set
    val running get() = phase == Phase.PLAYING

    fun chooseSound(on: Boolean) { sound = on; store.setFlag("sound", on); if (on) play(Sound.PICKUP) }
    fun chooseBuzz(on: Boolean) { buzz = on; store.setFlag("buzz", on); if (on) tap() }
    fun chooseLefty(on: Boolean) { lefty = on; store.setFlag("lefty", on) }

    fun play(sound: Sound) { if (this.sound) box.play(sound) }
    fun tap(strong: Boolean = false) {
        if (buzz) view.performHapticFeedback(if (strong) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY)
    }
    fun begin() { ending = null; record = false; store.last = info.id; phase = Phase.PLAYING }
    fun pause() { if (running) phase = Phase.PAUSED }

    /** El récord puede llevar otra clave cuando el juego tiene niveles de dificultad. */
    fun watch(key: String) { best = store.best(key) }

    /** Termina la partida. Con [lower] gana la marca más baja, como en los tiempos. */
    fun finish(won: Boolean, title: String, detail: String = "", mark: Int? = score, key: String = info.id, lower: Boolean = false) {
        if (phase != Phase.PLAYING) return
        val previous = store.best(key)
        record = mark != null && mark > 0 && (previous == 0 || if (lower) mark < previous else mark > previous)
        if (record) store.best(key, mark!!)
        best = store.best(key)
        ending = Ending(won, title, detail)
        phase = Phase.ENDING
        play(if (won) Sound.WIN else Sound.LOSE)
        tap(true)
    }

    /** Convierte lo que pasó en el motor en sonido y vibración. */
    fun react(event: GameEvent) {
        play(when (event.kind) {
            GameEvent.Kind.TICK -> Sound.TICK; GameEvent.Kind.BOUNCE -> Sound.BOUNCE; GameEvent.Kind.HIT -> Sound.HIT
            GameEvent.Kind.BREAK -> Sound.BREAK; GameEvent.Kind.PICKUP -> Sound.PICKUP; GameEvent.Kind.SHOOT -> Sound.SHOOT
            GameEvent.Kind.HURT -> Sound.HURT; GameEvent.Kind.LEVEL -> Sound.LEVEL; GameEvent.Kind.SPECIAL -> Sound.SPECIAL
            GameEvent.Kind.GOAL -> Sound.GOAL; GameEvent.Kind.JUMP -> Sound.JUMP
        })
        if (event.kind == GameEvent.Kind.HURT || event.kind == GameEvent.Kind.SPECIAL || event.kind == GameEvent.Kind.GOAL) tap(true)
    }
}

@Composable
internal fun rememberPlay(info: GameInfo): Play {
    val context = LocalContext.current
    val view = LocalView.current
    val box = remember { SoundBox(context.applicationContext) }
    val play = remember(info) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        Play(info, GameStore(context), box, view, audio.ringerMode == AudioManager.RINGER_MODE_NORMAL)
    }
    LaunchedEffect(box) { withContext(Dispatchers.IO) { runCatching { box.load() } } }
    DisposableEffect(box) { onDispose { box.release() } }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, play) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) play.pause() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(play.phase) { if (play.phase == Phase.ENDING) { delay(1100); play.phase = Phase.OVER } }
    KeepScreenOn(play.running)
    return play
}

/**
 * Bucle a la velocidad de la pantalla. [onFrame] recibe los segundos desde el cuadro anterior.
 * Al terminar la partida el mundo se detiene, pero las chispas acaban de caer.
 */
@Composable
internal fun GameLoop(play: Play, sparks: Sparks, onFrame: (Float) -> Unit) {
    val current by rememberUpdatedState(onFrame)
    val moving = play.phase == Phase.PLAYING || play.phase == Phase.ENDING
    LaunchedEffect(moving) {
        var last = 0L
        while ((play.phase == Phase.PLAYING || play.phase == Phase.ENDING) && isActive) withFrameNanos { now ->
            val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceIn(0f, .05f)
            last = now
            sparks.step(dt)
            if (play.running) current(dt)
            play.frame++
        }
    }
}

/** Efectos para juegos por turnos: el bucle corre solo mientras queda algo en movimiento, para no gastar batería. */
@Stable
internal class Effects(private val play: Play) {
    val sparks = Sparks()
    private var kicks by mutableIntStateOf(0)
    fun show(block: Sparks.() -> Unit) { sparks.block(); kicks++ }
    @Composable fun Run() = LaunchedEffect(kicks) {
        var last = 0L
        while (!sparks.idle && isActive) withFrameNanos { now ->
            sparks.step(if (last == 0L) 0f else ((now - last) / 1e9f).coerceIn(0f, .05f))
            last = now
            play.frame++
        }
    }
}
@Composable internal fun rememberEffects(play: Play) = remember(play) { Effects(play) }.also { it.Run() }

/** Reloj de la partida: cuenta solo mientras se juega. */
@Composable internal fun Clock(play: Play, onSecond: () -> Unit) {
    val current by rememberUpdatedState(onSecond)
    LaunchedEffect(play.running) { while (play.running) { delay(1000); current() } }
}
internal fun clockText(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)

/** Letras dentro del lienzo, con la misma tipografía de la app. */
internal class Ink(context: Context) {
    private val bold: Typeface = context.resources.getFont(pe.todoenuno.design.R.font.outfit_bold)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = bold; isSubpixelText = true; isLinearText = true }
    fun DrawScope.write(text: String, x: Float, y: Float, size: Float, color: Color) {
        paint.textSize = size
        paint.color = color.toArgb()
        drawContext.canvas.nativeCanvas.drawText(text, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }
}
@Composable internal fun rememberInk(): Ink { val context = LocalContext.current; return remember { Ink(context) } }

/** Chispas y sacudida de pantalla, en unidades del mundo del juego. */
internal class Sparks {
    private class Bit(var x: Float, var y: Float, val vx: Float, val vy: Float, val size: Float, val color: Color, val life: Float) { var age = 0f }
    private class Word(val text: String, val x: Float, var y: Float, val color: Color) { var age = 0f }
    private val bits = ArrayList<Bit>()
    private val words = ArrayList<Word>()
    private var shake = 0f

    fun burst(x: Float, y: Float, color: Color, count: Int = 10, speed: Float = 34f, size: Float = 1.3f) {
        if (bits.size > 260) return
        repeat(count) {
            val angle = Random.nextFloat() * 6.283f
            val v = speed * (.3f + Random.nextFloat() * .7f)
            bits += Bit(x, y, cos(angle) * v, sin(angle) * v, size * (.5f + Random.nextFloat() * .8f), color, .3f + Random.nextFloat() * .4f)
        }
    }
    fun say(text: String, x: Float, y: Float, color: Color) { words += Word(text, x, y, color) }
    fun jolt(force: Float = 1f) { shake = force }
    fun clear() { bits.clear(); words.clear(); shake = 0f }
    fun step(dt: Float) {
        bits.forEach { it.age += dt; it.x += it.vx * dt; it.y += it.vy * dt }
        bits.removeAll { it.age >= it.life }
        words.forEach { it.age += dt; it.y -= 14f * dt }
        words.removeAll { it.age > .9f }
        shake = (shake - dt * 3f).coerceAtLeast(0f)
    }
    val idle get() = bits.isEmpty() && words.isEmpty() && shake <= 0f
    val offset get() = if (shake <= 0f) Offset.Zero else Offset((Random.nextFloat() - .5f) * shake * 3f, (Random.nextFloat() - .5f) * shake * 3f)
    fun DrawScope.draw(ink: Ink, textSize: Float = 6f) {
        bits.forEach { drawCircle(it.color.copy(alpha = 1f - it.age / it.life), it.size * (1f - it.age / it.life * .6f), Offset(it.x, it.y)) }
        words.forEach { word -> with(ink) { write(word.text, word.x, word.y, textSize, word.color.copy(alpha = (1.6f - word.age * 1.7f).coerceIn(0f, 1f))) } }
    }
}

/** Dibuja en unidades del mundo: 100 de ancho por [height] de alto, centrado en el espacio disponible. */
internal inline fun DrawScope.world(height: Float, width: Float = 100f, shift: Offset = Offset.Zero, crossinline block: DrawScope.() -> Unit) {
    val scale = minOf(size.width / width, size.height / height)
    withTransform({
        translate((size.width - width * scale) / 2 + shift.x * scale, (size.height - height * scale) / 2 + shift.y * scale)
        scale(scale, scale, Offset.Zero)
    }) { block() }
}
