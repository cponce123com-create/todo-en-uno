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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Botón ancho para la franja de acciones de los juegos de mesa. */
@Composable
internal fun RowScope.DeckButton(play: Play, icon: Int, text: String, enabled: Boolean = true, selected: Boolean = false, onClick: () -> Unit) {
    val ink = if (selected) play.info.ink else Color.White
    Column(Modifier.weight(1f).heightIn(min = 60.dp).clip(RoundedCornerShape(18.dp)).background(if (selected) play.info.accent else Color.White.copy(alpha = .12f))
        .clickable(enabled && play.running, role = Role.Button, onClick = onClick).semantics { this.selected = selected }.graphicsLayer { alpha = if (enabled) 1f else .4f }.padding(vertical = 8.dp, horizontal = 4.dp),
        Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Ico(icon, size = 24.dp, tint = ink)
        Text(text, color = ink, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}
@Composable
internal fun Deck(content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp), content = content)

// ---------- 2048 ----------

internal fun tileColor(value: Int) = when (value) {
    2 -> Color(0xFFF3E7D6); 4 -> Color(0xFFF0D9B0); 8 -> Color(0xFFF7A95E); 16 -> Color(0xFFF58549); 32 -> Color(0xFFF2654B); 64 -> Color(0xFFE2433B)
    128 -> Color(0xFFF2C14E); 256 -> Color(0xFFE9AC2C); 512 -> Color(0xFF58B77B); 1024 -> Color(0xFF2E9CCB); 2048 -> Color(0xFF8257E6); else -> Color(0xFF3A3F63)
}

@Composable
internal fun TilesScreen(play: Play) {
    val ink = rememberInk()
    val effects = rememberEffects(play)
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(TileEngine.decode(play.store.saved("2048"))) }
    val undo = remember { mutableStateListOf<TileState>() }
    var moves by remember { mutableStateOf(emptyList<TileMove>()) }
    var popped by remember { mutableStateOf(emptySet<Int>()) }
    val progress = remember { Animatable(2f) }
    LaunchedEffect(state) { play.score = state?.score ?: 0 }
    fun set(next: TileState?) { state = next; play.store.save("2048", next?.let(TileEngine::encode)) }
    fun move(direction: Direction) {
        val now = state ?: return
        if (!play.running) return
        val trace = TileEngine.trace(now, direction)
        val next = TileEngine.move(now, direction)
        if (next === now) { play.play(Sound.TICK); return }
        undo.add(now); if (undo.size > 30) undo.removeAt(0)
        val merged = trace.groupBy { it.to }.filter { it.value.size == 2 }.keys
        moves = trace
        popped = merged + next.cells.indices.filter { i -> next.cells[i] != 0 && trace.none { it.to == i } }
        set(next)
        scope.launch { progress.snapTo(0f); progress.animateTo(2f, tween(210, easing = LinearEasing)) }
        if (merged.isNotEmpty()) { play.play(if (next.score - now.score >= 128) Sound.PICKUP else Sound.PLACE); play.tap() } else play.play(Sound.TICK)
        if (next.top >= 2048 && now.top < next.top) { play.play(Sound.WIN); effects.show { say("¡${next.top}!", 50f, 50f, Color.White); repeat(6) { burst(20f + it * 12f, 50f, Pieces[it], 14, 60f, 2f) } } }
        if (next.lost) { play.finish(next.top >= 2048, "Sin movimientos", "${next.score} puntos · ficha más alta ${next.top}", next.score); set(null); state = next }
    }
    GameStage(play, { undo.clear(); moves = emptyList(); popped = emptySet(); set(TileEngine.start()) }, resumable = state?.lost == false,
        hud = { HudStat("Puntos") { "${play.score}" }; HudStat("Récord") { "${maxOf(play.best, play.score)}" } },
        options = { TileCredits() },
        left = { DirectionPad(play) { move(it) } },
        right = { TapButton(Ph.arrowUUpLeft, "Deshacer", play.running && undo.isNotEmpty(), size = 84.dp, label = "Deshacer") { undo.removeLastOrNull()?.let { moves = emptyList(); popped = emptySet(); set(it); play.play(Sound.PLACE) } } }) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 14.dp).swipes(play.running) { move(it) }
            .semantics { contentDescription = state?.cells?.chunked(4)?.joinToString(". ") { row -> row.joinToString(" ") { if (it == 0) "vacío" else "$it" } } ?: "Tablero" }) {
            play.frame
            world(100f, shift = effects.sparks.offset) {
                roundRect(Color.Black.copy(alpha = .35f), 0f, 0f, 100f, 100f, 6f)
                fun left(i: Int) = 2.4f + i * 24.1f
                for (i in 0..15) roundRect(Color.White.copy(alpha = .07f), left(i % 4), left(i / 4), 22.9f, 22.9f, 4f)
                fun tile(value: Int, x: Float, y: Float, grow: Float = 1f) {
                    val side = 22.9f * grow; val d = (22.9f - side) / 2
                    roundRect(lerp(tileColor(value), Color.Black, .25f), x + d, y + d + .9f, side, side, 4f); roundRect(tileColor(value), x + d, y + d, side, side, 4f)
                    val text = "$value"
                    write(ink, text, x + 11.45f, y + 11.45f, grow * when (text.length) { 1, 2 -> 12f; 3 -> 10f; 4 -> 8f; else -> 6.4f }, if (value <= 4) Color(0xFF5A4030) else Color.White)
                }
                val p = progress.value
                if (p < 1f) moves.forEach { tile(it.value, left(it.from % 4) + (left(it.to % 4) - left(it.from % 4)) * p, left(it.from / 4) + (left(it.to / 4) - left(it.from / 4)) * p) }
                else state?.cells?.forEachIndexed { i, value -> if (value != 0) tile(value, left(i % 4), left(i / 4), if (i in popped) 1f + sin((p - 1f) * 3.1416f) * .12f else 1f) }
                with(effects.sparks) { draw(ink, 14f) }
            }
        }
    }
}

@Composable
private fun TileCredits() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Text("Basado en 2048 de Gabriele Cirulli (MIT)", Modifier.clickable(role = Role.Button) { open = true }.padding(6.dp), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = .7f))
    if (open) AlertDialog({ open = false }, { TextButton({ open = false }) { Text("Cerrar") } }, title = { Text("2048 · Gabriele Cirulli") }, text = {
        Text(remember { context.assets.open("licenses/2048.txt").bufferedReader().use { it.readText() } }, Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall)
    })
}

// ---------- Encaja bloques ----------

/** Medidas del tablero y de la bandeja dentro del lienzo, en píxeles. */
private class FitLayout(size: Size) {
    val side = minOf(size.width, size.height * .68f)
    val cell = side / FitEngine.SIZE
    val left = (size.width - side) / 2
    val slot = size.width / 3
    private val space = size.height - side
    val trayHeight = minOf(space * .84f, slot * 1.12f)
    // Lo que sobra se reparte arriba, entre tablero y bandeja, y abajo.
    private val spare = (space - trayHeight) / 3
    val top = spare
    val trayTop = top + side + spare
    fun small(piece: FitPiece) = minOf(cell * .62f, slot * .86f / maxOf(piece.width, 3), trayHeight * .86f / maxOf(piece.height, 3))
}

@Composable
internal fun FitScreen(play: Play) {
    val ink = rememberInk()
    val effects = rememberEffects(play)
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(FitEngine.decode(play.store.saved("blocks"))) }
    var held by remember { mutableIntStateOf(-1) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var fading by remember { mutableStateOf(emptyMap<Int, Int>()) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(state) { play.score = state?.score ?: 0 }
    LaunchedEffect(play.running) { if (!play.running) held = -1 }
    fun target(layout: FitLayout, piece: FitPiece, lift: Float): GridPoint {
        val x = finger.x - piece.width * layout.cell / 2; val y = finger.y - lift - piece.height * layout.cell
        return GridPoint(kotlin.math.round((x - layout.left) / layout.cell).toInt(), kotlin.math.round((y - layout.top) / layout.cell).toInt())
    }
    fun drop(layout: FitLayout, lift: Float) {
        val now = state; val slot = held; held = -1
        val piece = now?.tray?.getOrNull(slot) ?: return
        val at = target(layout, piece, lift)
        val turn = FitEngine.place(now, slot, at.x, at.y)
        if (turn == null) { play.play(Sound.TICK); return }
        state = turn.state
        play.tap()
        if (turn.lines > 0) {
            val before = now.board.toMutableList().also { b -> piece.cells.forEach { b[(at.y + it.y) * FitEngine.SIZE + at.x + it.x] = piece.tint } }
            fading = turn.cleared.associateWith { before[it] }
            scope.launch { fade.snapTo(1f); fade.animateTo(0f, tween(320)) }
            val cell = 100f / FitEngine.SIZE
            effects.show { turn.cleared.forEach { burst((it % 8 + .5f) * cell, (it / 8 + .5f) * cell, Pieces[before[it] - 1], 4, 40f, 1.8f) }; say(if (turn.state.combo > 1) "+${turn.gained} · x${turn.state.combo}" else "+${turn.gained}", 50f, 45f, Color.White) }
            play.play(if (turn.lines > 1 || turn.state.combo > 2) Sound.LEVEL else Sound.BREAK)
        } else play.play(Sound.PLACE)
        val lost = turn.state.lost
        play.store.save("blocks", if (lost) null else FitEngine.encode(turn.state))
        if (lost) { play.score = turn.state.score; play.finish(false, "No cabe ninguna pieza", "${turn.state.score} puntos", turn.state.score) }
    }
    GameStage(play, { FitEngine.start().let { state = it; play.store.save("blocks", FitEngine.encode(it)) } }, resumable = state?.lost == false,
        hud = { HudStat("Puntos") { "${play.score}" }; HudStat("Récord") { "${maxOf(play.best, play.score)}" } }) {
        Canvas(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 20.dp).pointerInput(play.running) {
            if (play.running) awaitEachGesture {
                val down = awaitFirstDown()
                val layout = FitLayout(Size(size.width.toFloat(), size.height.toFloat()))
                val slot = (down.position.x / layout.slot).toInt().coerceIn(0, 2)
                if (down.position.y < layout.trayTop || state?.tray?.getOrNull(slot) == null) return@awaitEachGesture
                val lift = 56.dp.toPx()
                finger = down.position; held = slot
                play.play(Sound.TICK)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    if (change == null) { held = -1; break }
                    finger = change.position
                    change.consume()
                    if (!change.pressed) { drop(layout, lift); break }
                }
            }
        }) {
            play.frame
            val s = state ?: return@Canvas
            val layout = FitLayout(size)
            val cell = layout.cell
            val gap = cell * .05f
            val round = cell * .18f
            fun block(tint: Int, x: Float, y: Float, side: Float = cell, alpha: Float = 1f) = brick(Pieces[tint - 1].copy(alpha = alpha), x + side * .04f, y + side * .04f, side * .92f, side * .92f, side * .18f)
            roundRect(Color.Black.copy(alpha = .35f), layout.left - gap * 3, layout.top - gap * 3, layout.side + gap * 6, layout.side + gap * 6, round * 1.6f)
            val piece = s.tray.getOrNull(held)
            val lift = 56.dp.toPx()
            val at = piece?.let { target(layout, it, lift) }
            val fits = at != null && FitEngine.fits(s.board, piece, at.x, at.y)
            val marked = if (fits) FitEngine.clears(s.board, piece!!, at!!.x, at.y).first else emptySet()
            for (i in s.board.indices) {
                val x = layout.left + i % 8 * cell; val y = layout.top + i / 8 * cell
                val value = s.board[i]
                if (value == 0) roundRect(Color.White.copy(alpha = .06f), x + gap, y + gap, cell - gap * 2, cell - gap * 2, round) else block(value, x, y)
                if (i in marked) roundRect(Color.White.copy(alpha = .4f), x + gap, y + gap, cell - gap * 2, cell - gap * 2, round)
                if (value == 0) fading[i]?.let { if (fade.value > 0) { val k = fade.value; block(it, x + cell * (1 - k) / 2, y + cell * (1 - k) / 2, cell * k, k) } }
            }
            if (fits) piece!!.cells.forEach { roundRect(Pieces[piece.tint - 1].copy(alpha = .45f), layout.left + (at!!.x + it.x) * cell + gap, layout.top + (at.y + it.y) * cell + gap, cell - gap * 2, cell - gap * 2, round) }
            s.tray.forEachIndexed { slot, p ->
                roundRect(Color.White.copy(alpha = .05f), slot * layout.slot + gap * 2, layout.trayTop, layout.slot - gap * 4, layout.trayHeight, round * 2)
                if (p != null && slot != held) {
                    val side = layout.small(p)
                    val x = (slot + .5f) * layout.slot - p.width * side / 2; val y = layout.trayTop + layout.trayHeight / 2 - p.height * side / 2
                    val usable = (0 until 64).any { FitEngine.fits(s.board, p, it % 8, it / 8) }
                    p.cells.forEach { block(p.tint, x + it.x * side, y + it.y * side, side, if (usable) 1f else .35f) }
                }
            }
            withTransform({ translate(layout.left, layout.top); scale(layout.side / 100f, layout.side / 100f, Offset.Zero) }) { with(effects.sparks) { draw(ink, 11f) } }
            if (piece != null) { val x = finger.x - piece.width * cell / 2; val y = finger.y - lift - piece.height * cell; piece.cells.forEach { block(piece.tint, x + it.x * cell, y + it.y * cell) } }
        }
    }
}

// ---------- Buscaminas ----------

internal val MineInk = listOf(Color(0xFF2E6BE6), Color(0xFF1D8A55), Color(0xFFD7263D), Color(0xFF5B2FB8), Color(0xFF9A3B12), Color(0xFF0B7A8A), Color(0xFF20253A), Color(0xFF6B7280))
private enum class MineLevel(val title: String, val columns: Int, val share: Float) { EASY("Fácil", 8, .125f), MEDIUM("Medio", 10, .16f), HARD("Difícil", 11, .2f) }

@Composable
internal fun MinesScreen(play: Play) {
    val area = remember { Area() }
    val ink = rememberInk()
    val effects = rememberEffects(play)
    var level by remember { mutableStateOf(MineLevel.entries[play.store.option("mines", 0).coerceIn(0, 2)]) }
    var game by remember { mutableStateOf<MinesGame?>(null) }
    var turn by remember { mutableIntStateOf(0) }
    var flagging by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }
    val key = "mines_${level.name}"
    LaunchedEffect(level) { play.watch(key) }
    Clock(play) { if (game?.placed == true) seconds++ }
    fun touch(i: Int, flag: Boolean) {
        val g = game ?: return
        // Sobre un número abierto siempre se cava: así se despejan las vecinas aunque esté elegida la bandera.
        if (flag && !g.open[i]) { if (g.toggleFlag(i)) { play.play(Sound.PLACE); play.tap(true) } }
        else if (g.dig(i)) {
            play.play(if (g.lost) Sound.HURT else Sound.BOUNCE); play.tap()
            val cell = 100f / g.width
            if (g.lost) effects.show { jolt(1.2f); burst((g.exploded % g.width + .5f) * cell, (g.exploded / g.width + .5f) * cell, Tangerine, 40, 80f, 2f) }
        }
        turn++
        if (g.lost) play.finish(false, "¡Pisaste una mina!", "${level.title} · ${clockText(seconds)}", null, key, true)
        else if (g.won) play.finish(true, "¡Campo despejado!", "${level.title} · ${clockText(seconds)}", seconds.coerceAtLeast(1), key, true)
    }
    GameStage(play, {
        val rows = (level.columns * area.ratio).toInt().coerceIn(8, 22)
        game = MinesGame(level.columns, rows, (level.columns * rows * level.share).toInt()); seconds = 0; turn++; flagging = false
    }, hud = { HudStat("Minas") { turn; "${game?.let { it.mines - it.flags } ?: 0}" }; HudStat("Tiempo") { clockText(seconds) }; if (play.best > 0) HudStat("Mejor") { clockText(play.best) } },
        options = { MenuChoice(play, MineLevel.entries, level, { it.title }) { level = it; play.store.setOption("mines", it.ordinal) } },
        deck = {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 18.dp), Arrangement.spacedBy(12.dp)) {
                DeckButton(play, Ph.shovel, "Cavar", selected = !flagging) { flagging = false; play.tap() }
                DeckButton(play, Ph.flagBanner, "Bandera", selected = flagging) { flagging = true; play.tap() }
            }
        }) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 8.dp).measured(area).pointerInput(play.running, flagging) {
            fun cell(at: Offset): Int? {
                val g = game ?: return null
                val side = minOf(size.width / g.width.toFloat(), size.height / g.height.toFloat())
                val x = kotlin.math.floor((at.x - (size.width - side * g.width) / 2) / side).toInt(); val y = kotlin.math.floor((at.y - (size.height - side * g.height) / 2) / side).toInt()
                return if (x in 0 until g.width && y in 0 until g.height) y * g.width + x else null
            }
            if (play.running) detectTapGestures(onLongPress = { at -> cell(at)?.let { touch(it, !flagging) } }, onTap = { at -> cell(at)?.let { touch(it, flagging) } })
        }) {
            play.frame; turn
            val g = game ?: return@Canvas
            world(g.height.toFloat(), g.width.toFloat(), effects.sparks.offset * (g.width / 100f)) {
                for (i in 0 until g.size) {
                    val x = (i % g.width).toFloat(); val y = (i / g.width).toFloat()
                    val shade = if ((i % g.width + i / g.width) % 2 == 0) 0f else .06f
                    if (g.open[i]) {
                        roundRect(if (i == g.exploded) Coral else lerp(Color(0xFFE3EEF0), Color(0xFF9DB6BC), shade * 2), x + .02f, y + .02f, .96f, .96f, .14f)
                        if (g.mine[i]) mine(x + .5f, y + .5f, .36f) else g.number(i).let { if (it > 0) write(ink, "$it", x + .5f, y + .5f, .66f, MineInk[it - 1]) }
                    } else {
                        brick(lerp(Color(0xFF45A3AC), Color.Black, shade), x + .02f, y + .02f, .96f, .96f, .16f)
                        if (g.flag[i]) { flagMark(x + .5f, y + .48f, .34f); if (g.lost && !g.mine[i]) drawLine(Color.White, Offset(x + .2f, y + .2f), Offset(x + .8f, y + .8f), .1f, StrokeCap.Round) }
                        else if (g.lost && g.mine[i]) mine(x + .5f, y + .48f, .34f)
                    }
                }
                scale(g.width / 100f, g.width / 100f, Offset.Zero) { with(effects.sparks) { draw(ink) } }
            }
        }
    }
}

// ---------- Sudoku ----------

private val Levels = listOf("Fácil", "Medio", "Difícil")

@Composable
internal fun SudokuScreen(play: Play) {
    val ink = rememberInk()
    val effects = rememberEffects(play)
    var level by remember { mutableIntStateOf(play.store.option("sudoku", 0).coerceIn(0, 2)) }
    var state by remember { mutableStateOf(SudokuState.decode(play.store.saved("sudoku"))?.takeUnless { it.won || it.lost }) }
    var chosen by remember { mutableIntStateOf(40) }
    var noting by remember { mutableStateOf(false) }
    var hints by remember { mutableIntStateOf(3) }
    val undo = remember { mutableStateListOf<SudokuState>() }
    LaunchedEffect(level) { play.watch("sudoku_$level") }
    fun set(next: SudokuState?) { state = next; play.store.save("sudoku", next?.encode()) }
    Clock(play) { state?.let { set(it.copy(seconds = it.seconds + 1)) } }
    fun apply(next: SudokuState) {
        val now = state ?: return
        if (next == now || !play.running) return
        undo.add(now); if (undo.size > 60) undo.removeAt(0)
        val wrong = next.mistakes > now.mistakes
        play.play(if (wrong) Sound.HURT else Sound.PLACE); play.tap(wrong)
        set(next)
        if (!wrong && next.values != now.values) {
            val i = chosen
            val groups = listOf((0..8).map { i / 9 * 9 + it }, (0..8).map { it * 9 + i % 9 }, (0..8).map { i / 27 * 27 + i % 9 / 3 * 3 + it / 3 * 9 + it % 3 })
            val done = groups.filter { g -> g.all { next.values[it] == next.puzzle.solution[it] } }.flatten()
            if (done.isNotEmpty()) { play.play(Sound.PICKUP); effects.show { done.forEach { burst((it % 9 + .5f) * 11.1f, (it / 9 + .5f) * 11.1f, Gold, 3, 22f, 1.1f) } } }
        }
        if (next.won || next.lost) {
            val name = Levels[next.level]; val key = "sudoku_${next.level}"
            if (next.won) play.finish(true, "¡Sudoku completo!", "$name · ${clockText(next.seconds)}", next.seconds.coerceAtLeast(1), key, true)
            else play.finish(false, "Tres errores", "$name · ${clockText(next.seconds)}", null, key, true)
            play.store.save("sudoku", null)
        }
    }
    GameStage(play, { set(SudokuState.start(level)); undo.clear(); hints = 3; noting = false; chosen = state!!.values.indexOf(0) }, resumable = state?.let { !it.won && !it.lost } == true,
        hud = { HudStat(Levels[state?.level ?: level]) { clockText(state?.seconds ?: 0) }; HudStat("Errores") { "${state?.mistakes ?: 0}/3" } },
        options = { MenuChoice(play, listOf(0, 1, 2), level, { Levels[it] }) { level = it; play.store.setOption("sudoku", it) } },
        deck = {
            Deck {
                DeckButton(play, Ph.arrowUUpLeft, "Deshacer", undo.isNotEmpty()) { undo.removeLastOrNull()?.let { old -> set(old.copy(seconds = state!!.seconds, mistakes = state!!.mistakes)); play.play(Sound.TICK) } }
                DeckButton(play, Ph.eraser, "Borrar") { state?.let { apply(it.erase(chosen)) } }
                DeckButton(play, Ph.pencilSimple, if (noting) "Notas: sí" else "Notas", selected = noting) { noting = !noting; play.tap() }
                DeckButton(play, Ph.lightbulb, "Pista ($hints)", hints > 0) {
                    state?.let { s ->
                        val at = if (s.values[chosen] != s.puzzle.solution[chosen]) chosen else s.values.indices.firstOrNull { s.values[it] != s.puzzle.solution[it] } ?: return@let
                        hints--; chosen = at; apply(s.write(at, s.puzzle.solution[at]))
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
                listOf(1..5, 6..9).forEach { digits ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                        digits.forEach { digit ->
                            val left = state?.remaining(digit) ?: 9
                            Box(Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(16.dp)).background(if (left > 0) Color.White.copy(alpha = .16f) else Color.White.copy(alpha = .05f))
                                .clickable(play.running && left > 0, role = Role.Button) { state?.let { apply(if (noting) it.note(chosen, digit) else it.write(chosen, digit)) } }
                                .semantics { contentDescription = "$digit, faltan $left" }, Alignment.Center) {
                                Text("$digit", style = MaterialTheme.typography.headlineMedium, color = (if (noting) play.info.accent else Color.White).copy(alpha = if (left > 0) 1f else .25f))
                                Text("$left", Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 8.dp), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = .5f))
                            }
                        }
                    }
                }
            }
        }) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 12.dp).pointerInput(play.running) {
            if (play.running) detectTapGestures(onPress = { at ->
                val side = minOf(size.width, size.height).toFloat()
                val x = ((at.x - (size.width - side) / 2) / side * 9).toInt(); val y = ((at.y - (size.height - side) / 2) / side * 9).toInt()
                if (x in 0..8 && y in 0..8) { chosen = y * 9 + x; play.tap() }
            })
        }.semantics { contentDescription = state?.let { s -> "Fila ${chosen / 9 + 1}, columna ${chosen % 9 + 1}: ${if (s.values[chosen] == 0) "vacía" else s.values[chosen]}" } ?: "Tablero" }) {
            play.frame
            val s = state ?: return@Canvas
            world(9f, 9f) {
                roundRect(Color(0xFFF9F6FF), 0f, 0f, 9f, 9f, .25f)
                val digit = s.values[chosen]
                for (i in 0..80) {
                    val x = (i % 9).toFloat(); val y = (i / 9).toFloat()
                    val value = s.values[i]
                    val back = when { i == chosen -> Color(0xFFB79BFF); digit != 0 && value == digit -> Color(0xFFD5C4FF); SudokuEngine.related(i, chosen) -> Color(0xFFEAE2FF); else -> null }
                    if (back != null) drawRect(back, Offset(x, y), Size(1f, 1f))
                    if (value != 0) write(ink, "$value", x + .5f, y + .5f, .68f, when { s.wrong(i) -> Color(0xFFD7263D); s.puzzle.given[i] != 0 -> Color(0xFF241D3B); else -> Color(0xFF6A35E0) })
                    else for (n in 1..9) if (s.notes[i] and (1 shl n) != 0) write(ink, "$n", x + .2f + (n - 1) % 3 * .3f, y + .2f + (n - 1) / 3 * .3f, .27f, if (n == digit) Color(0xFF6A35E0) else Color(0xFF7A7196))
                }
                for (i in 1..8) { val w = if (i % 3 == 0) .065f else .018f; val color = if (i % 3 == 0) Color(0xFF3B2C6E) else Color(0xFFB9AEDB); drawLine(color, Offset(i.toFloat(), 0f), Offset(i.toFloat(), 9f), w); drawLine(color, Offset(0f, i.toFloat()), Offset(9f, i.toFloat()), w) }
                drawRoundRect(Color(0xFF3B2C6E), Offset.Zero, Size(9f, 9f), CornerRadius(.25f), style = Stroke(.07f))
                scale(.09f, .09f, Offset.Zero) { with(effects.sparks) { draw(ink) } }
            }
        }
    }
}

// ---------- Cuatro en línea ----------

private enum class FourFoe(val title: String, val depth: Int) { EASY("Fácil", 1), MEDIUM("Medio", 3), HARD("Difícil", 6), FRIEND("2 jugadores", 0) }

internal fun DrawScope.disc(x: Float, y: Float, r: Float, color: Color) {
    drawCircle(lerp(color, Color.Black, .28f), r, Offset(x, y)); drawCircle(color, r * .9f, Offset(x, y - r * .06f)); drawCircle(lerp(color, Color.Black, .16f), r * .62f, Offset(x, y)); drawCircle(lerp(color, Color.White, .12f), r * .54f, Offset(x, y - r * .04f))
}

@Composable
internal fun FourScreen(play: Play) {
    val effects = rememberEffects(play)
    val ink = rememberInk()
    val scope = rememberCoroutineScope()
    var foe by remember { mutableStateOf(FourFoe.entries[play.store.option("four", 1).coerceIn(0, 3)]) }
    var state by remember { mutableStateOf(FourState()) }
    var hover by remember { mutableIntStateOf(-1) }
    val fall = remember { Animatable(1f) }
    val turns = if (foe == FourFoe.FRIEND) listOf("Amarillo", "Rojo") else listOf("Tú", "Teléfono")
    fun drop(column: Int) {
        val next = state.drop(column)
        if (next == null) { play.play(Sound.TICK); return }
        state = next
        play.tap()
        scope.launch {
            fall.snapTo(0f); fall.animateTo(1f, tween(170 + 45 * (6 - next.last / 7), easing = androidx.compose.animation.core.FastOutLinearInEasing))
            play.play(Sound.PLACE)
            if (next.over) {
                next.line.forEach { i -> effects.show { burst((i % 7 + .5f) * 14.3f, (6.5f - i / 7) * 14.3f, if (next.winner == 1) Gold else Coral, 12, 40f, 1.8f) } }
                val won = next.winner == 1
                if (won && foe != FourFoe.FRIEND) play.store.best("four_${foe.name}", play.store.best("four_${foe.name}") + 1)
                play.finish(won || foe == FourFoe.FRIEND && next.winner != 0, when { next.winner == 0 -> "Empate"; foe == FourFoe.FRIEND -> "¡Gana ${turns[next.winner - 1].lowercase()}!"; won -> "¡Ganaste!"; else -> "Ganó el teléfono" },
                    if (foe == FourFoe.FRIEND) "" else "${play.store.best("four_${foe.name}")} victorias en ${foe.title.lowercase()}", null)
            }
        }
    }
    LaunchedEffect(state, play.running) {
        if (play.running && foe != FourFoe.FRIEND && state.turn == 2 && !state.over) {
            delay(650)
            val now = state
            val column = withContext(Dispatchers.Default) { FourEngine.choose(now, foe.depth) }
            if (play.running && state === now) drop(column)
        }
    }
    val mine = state.turn == 1 || foe == FourFoe.FRIEND
    GameStage(play, { state = FourState(); hover = -1 },
        hud = { HudStat("Turno") { turns[state.turn - 1] } },
        options = { MenuChoice(play, FourFoe.entries, foe, { it.title }) { foe = it; play.store.setOption("four", it.ordinal) } }) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 12.dp).pointerInput(play.running, mine) {
            fun column(at: Offset): Int { val cell = minOf(size.width / 7f, size.height / 7f); return ((at.x - (size.width - cell * 7) / 2) / cell).toInt().coerceIn(0, 6) }
            if (play.running && mine) awaitEachGesture {
                val down = awaitFirstDown()
                hover = column(down.position)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    hover = column(change.position)
                    change.consume()
                    if (!change.pressed) { if (!fall.isRunning && !state.over) drop(hover); break }
                }
                hover = -1
            }
        }) {
            play.frame
            val tints = listOf(Gold, Coral)
            world(7f, 7f) {
                val show = if (hover >= 0) hover else 3
                if (mine && !state.over) disc(show + .5f, .48f, .42f, tints[state.turn - 1].copy(alpha = if (hover >= 0) 1f else .55f))
                if (hover >= 0) roundRect(Color.White.copy(alpha = .08f), hover.toFloat(), 1f, 1f, 6f, .2f)
                roundRect(Color(0xFF1C4FB8), -.06f, .98f, 7.12f, 6.08f, .34f); roundRect(Color(0xFF2E6BE6), -.06f, .94f, 7.12f, 6.02f, .34f)
                for (i in 0..41) drawCircle(Color(0xFF0D2766), .41f, Offset(i % 7 + .5f, 6.5f - i / 7))
                val line = state.line
                clipRect(0f, 1f, 7f, 7f) {
                    for (i in 0..41) if (state.cells[i] != 0) {
                        val to = 6.5f - i / 7
                        val y = if (i == state.last) .5f + (to - .5f) * fall.value else to
                        disc(i % 7 + .5f, y, .41f, tints[state.cells[i] - 1])
                        if (i in line && fall.value >= 1f) drawCircle(Color.White, .41f, Offset(i % 7 + .5f, y), style = Stroke(.09f))
                    }
                }
                scale(.07f, .07f, Offset.Zero) { with(effects.sparks) { draw(ink) } }
            }
        }
    }
}
