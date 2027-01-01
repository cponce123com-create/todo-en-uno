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
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private val Glass = Color.White.copy(alpha = .13f)
private val GlassEdge = Color.White.copy(alpha = .26f)

/**
 * Botón de mando: avisa al apoyar y al soltar el dedo. Si el juego se pausa con el dedo encima, también suelta.
 * Varios botones pueden mantenerse a la vez.
 */
@Composable
fun HoldButton(icon: Int, description: String, enabled: Boolean, modifier: Modifier = Modifier, size: Dp = 78.dp,
               color: Color? = null, ink: Color = Color.White, label: String? = null, badge: String? = null, onHold: (Boolean) -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val hold by rememberUpdatedState(onHold)
    val back = color ?: Glass
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier.size(size).graphicsLayer { val s = if (pressed) .91f else 1f; scaleX = s; scaleY = s; alpha = if (enabled) 1f else .45f }
            .clip(CircleShape).background(if (pressed && color == null) Color.White.copy(alpha = .34f) else back)
            .border(1.5.dp, if (color == null) GlassEdge else Color.White.copy(alpha = .35f), CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = description
                if (!enabled) disabled()
                onClick { if (enabled) { hold(true); hold(false) }; enabled }
            }
            .pointerInput(enabled) {
                if (enabled) awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    hold(true)
                    try {
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            change?.consume()
                        } while (change != null && change.pressed)
                    } finally { pressed = false; hold(false) }
                }
            }, Alignment.Center) {
            Ico(icon, size = size * .44f, tint = if (color == null) Color.White else ink)
            if (badge != null) Text(badge, Modifier.align(Alignment.TopEnd).padding(top = size * .1f, end = size * .16f), color = if (color == null) Color.White else ink, style = MaterialTheme.typography.labelLarge)
        }
        if (label != null) Text(label, color = Color.White.copy(alpha = .8f), style = MaterialTheme.typography.labelMedium)
    }
}

/** Botón de una acción por toque; con [repeat] la repite mientras se mantiene. */
@Composable
fun TapButton(icon: Int, description: String, enabled: Boolean, modifier: Modifier = Modifier, size: Dp = 78.dp, color: Color? = null,
              ink: Color = Color.White, label: String? = null, badge: String? = null, repeat: Long? = null, onTap: () -> Unit) {
    var held by remember { mutableStateOf(false) }
    val tap by rememberUpdatedState(onTap)
    HoldButton(icon, description, enabled, modifier, size, color, ink, label, badge) { down -> if (down) tap(); held = down }
    if (repeat != null) LaunchedEffect(held) { if (held) { delay(280); while (isActive) { tap(); delay(repeat) } } }
}

/** Cruceta: se puede tocar cada flecha o deslizar el pulgar de una a otra sin levantarlo. */
@Composable
fun DirectionPad(play: Play, modifier: Modifier = Modifier, size: Dp = 176.dp, onDirection: (Direction) -> Unit) {
    val turn by rememberUpdatedState(onDirection)
    var active by remember { mutableStateOf<Direction?>(null) }
    Box(modifier.size(size).testTag("dpad").clip(CircleShape).background(Color.White.copy(alpha = .09f)).border(1.5.dp, GlassEdge, CircleShape)
        .pointerInput(play.running) {
            if (play.running) awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                fun read(at: Offset): Direction? {
                    val x = at.x - this.size.width / 2f; val y = at.y - this.size.height / 2f
                    if (hypot(x, y) < this.size.width * .09f) return null
                    return if (abs(x) > abs(y)) { if (x > 0) Direction.RIGHT else Direction.LEFT } else if (y > 0) Direction.DOWN else Direction.UP
                }
                fun update(at: Offset) { val now = read(at); if (now != null && now != active) { active = now; play.tap(); turn(now) } }
                try {
                    update(down.position)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        update(change.position)
                    }
                } finally { active = null }
            }
        }) {
        @Composable fun arrow(direction: Direction, icon: Int, text: String, at: Alignment) = Box(Modifier.align(at).padding(6.dp).size(size * .34f).clip(CircleShape)
            .background(if (active == direction) play.info.accent else Color.Transparent)
            .semantics { role = Role.Button; contentDescription = text; onClick { if (play.running) turn(direction); play.running } }, Alignment.Center) {
            Ico(icon, size = size * .2f, tint = if (active == direction) play.info.ink else Color.White)
        }
        arrow(Direction.UP, Ph.arrowUp, "Arriba", Alignment.TopCenter)
        arrow(Direction.DOWN, Ph.arrowDown, "Abajo", Alignment.BottomCenter)
        arrow(Direction.LEFT, Ph.arrowLeft, "Izquierda", Alignment.CenterStart)
        arrow(Direction.RIGHT, Ph.arrowRight, "Derecha", Alignment.CenterEnd)
    }
}

/** Palanca analógica: entrega cada eje entre -1 y 1, y vuelve al centro al soltar. */
@Composable
fun ThumbStick(play: Play, modifier: Modifier = Modifier, size: Dp = 148.dp, onMove: (Float, Float) -> Unit) {
    val move by rememberUpdatedState(onMove)
    var knob by remember { mutableStateOf(Offset.Zero) }
    Box(modifier.size(size).testTag("stick").clip(CircleShape).background(Color.White.copy(alpha = .09f)).border(1.5.dp, GlassEdge, CircleShape)
        .semantics { contentDescription = "Palanca de movimiento" }
        .pointerInput(play.running) {
            if (play.running) awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                val reach = this.size.width * .34f
                fun update(at: Offset) {
                    val raw = at - Offset(this.size.width / 2f, this.size.height / 2f)
                    val length = raw.getDistance()
                    knob = if (length > reach) raw * (reach / length) else raw
                    move(knob.x / reach, knob.y / reach)
                }
                try {
                    update(down.position)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        update(change.position)
                    }
                } finally { knob = Offset.Zero; move(0f, 0f) }
            }
        }, Alignment.Center) {
        Box(Modifier.offset { IntOffset(knob.x.toInt(), knob.y.toInt()) }.size(size * .42f).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color.White.copy(alpha = .85f), play.info.accent))))
    }
}

/** Deslizar sobre el tablero. Responde en cuanto el dedo avanza, sin esperar a que se levante. */
internal fun Modifier.swipes(enabled: Boolean, onDirection: (Direction) -> Unit): Modifier = pointerInput(enabled) {
    if (enabled) awaitEachGesture {
        val down = awaitFirstDown()
        var from = down.position
        val threshold = 22.dp.toPx()
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            val moved = change.position - from
            if (abs(moved.x) >= threshold || abs(moved.y) >= threshold) {
                onDirection(if (abs(moved.x) > abs(moved.y)) { if (moved.x > 0) Direction.RIGHT else Direction.LEFT } else if (moved.y > 0) Direction.DOWN else Direction.UP)
                from = change.position
            }
            change.consume()
        }
    }
}

/** Arrastre relativo: la pieza se mueve lo mismo que el dedo. Al soltar dice si fue solo un toque. */
internal fun Modifier.drags(enabled: Boolean, onEnd: (Boolean) -> Unit = {}, onDrag: PointerInputScope.(Offset, Offset) -> Unit): Modifier = pointerInput(enabled) {
    if (enabled) awaitEachGesture {
        val down = awaitFirstDown()
        onDrag(this@pointerInput, down.position, Offset.Zero)
        var path = 0f
        var end = down.uptimeMillis
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            end = change.uptimeMillis
            if (!change.pressed) break
            path += (change.position - change.previousPosition).getDistance()
            onDrag(this@pointerInput, change.position, change.position - change.previousPosition)
            change.consume()
        }
        onEnd(path < 14.dp.toPx() && end - down.uptimeMillis < 350)
    }
}
