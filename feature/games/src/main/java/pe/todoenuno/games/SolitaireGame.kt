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
import androidx.compose.animation.core.tween
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Ranks = listOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")
private val RedInk = Color(0xFFD7263D)
private val BlackInk = Color(0xFF1E2336)

internal fun DrawScope.drawCard(ink: Ink, card: Int, x: Float, y: Float, w: Float, h: Float) {
    roundRect(Color.Black.copy(alpha = .22f), x - w * .01f, y + h * .015f, w * 1.02f, h, w * .12f)
    roundRect(Color(0xFFFFFDF8), x, y, w, h, w * .12f)
    drawRoundRect(Color(0xFFCFC7B8), Offset(x, y), Size(w, h), CornerRadius(w * .12f), style = Stroke(w * .018f))
    val color = if (card.red) RedInk else BlackInk
    // Valor y palo arriba: se leen aunque la carta esté tapada por la siguiente.
    write(ink, Ranks[card.rank - 1], x + w * .27f, y + w * .2f, w * .37f, color)
    suit(card.suit, x + w * .74f, y + w * .2f, w * .13f, color)
    suit(card.suit, x + w / 2, y + h * .64f, w * .28f, color)
}

private fun DrawScope.back(x: Float, y: Float, w: Float, h: Float) {
    roundRect(Color(0xFFFFFDF8), x, y, w, h, w * .12f)
    roundRect(Color(0xFF8C2340), x + w * .06f, y + w * .06f, w * .88f, h - w * .12f, w * .08f)
    for (i in 0..2) { val cy = y + h * (.25f + i * .25f); drawPath(polygon(x + w * .5f, cy - w * .17f, x + w * .8f, cy, x + w * .5f, cy + w * .17f, x + w * .2f, cy), Gold.copy(alpha = .75f)); drawPath(polygon(x + w * .5f, cy - w * .08f, x + w * .64f, cy, x + w * .5f, cy + w * .08f, x + w * .36f, cy), Color(0xFF8C2340)) }
}

/** Posición de cada carta en el lienzo. Las columnas largas se comprimen para no salirse. */
private class Felt(val size: Size) {
    val gap = size.width * .014f
    val w = (size.width - gap * 6) / 7
    val h = w * 1.42f
    val tableTop = h + w * .32f
    fun column(i: Int) = i * (w + gap)
    fun downStep() = h * .13f
    fun upStep(pile: Pile): Float {
        val room = size.height - tableTop - h - pile.down.size * downStep()
        return if (pile.up.size < 2) h * .3f else minOf(h * .3f, room / (pile.up.size - 1))
    }
    fun at(s: SolitaireState, spot: Spot, index: Int = 0): Offset = when (spot) {
        Spot.Waste -> Offset(column(1) + (minOf(s.waste.size, s.draw) - 1).coerceAtLeast(0) * w * .3f, 0f)
        is Spot.Home -> Offset(column(3 + spot.suit), 0f)
        is Spot.Table -> s.table[spot.pile].let { Offset(column(spot.pile), tableTop + it.down.size * downStep() + index * upStep(it)) }
    }
    fun hit(s: SolitaireState, p: Offset): Spot? {
        if (p.y < tableTop - w * .1f) {
            if (p.y > h * 1.05f) return null
            val waste = at(s, Spot.Waste)
            if (s.waste.isNotEmpty() && p.x in waste.x..waste.x + w) return Spot.Waste
            return (0..3).firstOrNull { p.x in column(3 + it)..column(3 + it) + w }?.let { Spot.Home(it) }
        }
        val pile = (0..6).firstOrNull { p.x in column(it) - gap / 2..column(it) + w + gap / 2 } ?: return null
        val up = s.table[pile].up
        for (i in up.indices.reversed()) { val top = at(s, Spot.Table(pile), i).y; if (p.y in top..top + h) return Spot.Table(pile, i) }
        return null
    }
    fun stock(p: Offset) = p.x < w + gap / 2 && p.y < h * 1.05f
}

private class Flight(val cards: List<Int>, val from: Offset, val to: Spot)

@Composable
internal fun SolitaireScreen(play: Play) {
    val ink = rememberInk()
    val effects = rememberEffects(play)
    val scope = rememberCoroutineScope()
    val area = remember { Area() }
    var draw by remember { mutableIntStateOf(if (play.store.option("solitaire", 1) == 3) 3 else 1) }
    var state by remember { mutableStateOf(SolitaireState.decode(play.store.saved("solitaire"))?.takeUnless { it.won }) }
    val undo = remember { mutableStateListOf<SolitaireState>() }
    var held by remember { mutableStateOf<Spot?>(null) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    var flight by remember { mutableStateOf<Flight?>(null) }
    val travel = remember { Animatable(1f) }
    var tip by remember { mutableStateOf<Pair<Spot?, Spot?>?>(null) }
    fun felt() = Felt(Size(area.size.width.toFloat(), area.size.height.toFloat()))
    fun set(next: SolitaireState) { state = next; play.store.save("solitaire", if (next.won) null else next.encode()) }
    Clock(play) { state?.let { set(it.copy(seconds = it.seconds + 1)) } }
    LaunchedEffect(tip) { if (tip != null) { delay(1800); tip = null } }
    LaunchedEffect(play.running) { if (!play.running) { held = null; flight = null } }

    fun commit(next: SolitaireState, sound: Sound) {
        undo.add(state!!); if (undo.size > 300) undo.removeAt(0)
        set(next); tip = null
        play.play(sound); play.tap()
        if (next.won) {
            effects.show { repeat(24) { burst(8f + it * 3.7f, 20f + it * 7 % 60, Pieces[it % 6], 10, 60f, 1.8f) } }
            play.finish(true, "¡Solitario resuelto!", "${next.moves} jugadas · ${clockText(next.seconds)}", next.seconds.coerceAtLeast(1), lower = true)
        }
    }
    /** Mueve con animación desde donde está la carta ahora. */
    fun go(from: Spot, to: Spot, start: Offset): Boolean {
        val now = state ?: return false
        val next = now.move(from, to) ?: return false
        flight = Flight(now.cards(from), start, to)
        scope.launch { travel.snapTo(0f); travel.animateTo(1f, tween(150)); flight = null }
        commit(next, if (to is Spot.Home) Sound.PICKUP else Sound.PLACE)
        return true
    }
    fun index(spot: Spot) = (spot as? Spot.Table)?.index ?: 0
    fun release(moved: Boolean) {
        val now = state; val from = held; held = null
        if (now == null || from == null) return
        val felt = felt()
        val start = felt.at(now, from, index(from)) + drag
        if (!moved) { val to = now.target(from); if (to == null || !go(from, to, start)) play.play(Sound.TICK); return }
        // Gana el destino válido más cercano a donde se soltó.
        val spots = (0..3).map { Spot.Home(it) } + (0..6).map { Spot.Table(it) }
        val best = spots.filter { now.move(from, it) != null }.map { spot ->
            val at = if (spot is Spot.Table) felt.at(now, spot, now.table[spot.pile].up.size) else felt.at(now, spot)
            spot to (start - at).let { maxOf(abs(it.x) / felt.w, abs(it.y) / felt.h * .8f) }
        }.minByOrNull { it.second }
        if (best == null || best.second > .8f || !go(from, best.first, start)) play.play(Sound.TICK)
    }
    // Cuando todo está a la vista, las cartas suben solas.
    LaunchedEffect(state?.solved, play.running) {
        while (play.running && state?.solved == true) { delay(110); val now = state ?: break; val i = now.table.indices.firstOrNull { k -> now.table[k].up.isNotEmpty() && now.move(Spot.Table(k, now.table[k].up.lastIndex), Spot.Home(now.table[k].up.last().suit)) != null } ?: break
            val from = Spot.Table(i, now.table[i].up.lastIndex); go(from, Spot.Home(now.table[i].up.last().suit), felt().at(now, from, from.index)) }
    }
    GameStage(play, { set(SolitaireState.start(draw)); undo.clear(); held = null; flight = null; tip = null }, resumable = state?.won == false,
        hud = { HudStat("Tiempo") { clockText(state?.seconds ?: 0) }; HudStat("Jugadas") { "${state?.moves ?: 0}" }; if (play.best > 0) HudStat("Mejor") { clockText(play.best) } },
        options = { MenuChoice(play, listOf(1, 3), draw, { if (it == 1) "Robar 1 carta" else "Robar 3 cartas" }) { draw = it; play.store.setOption("solitaire", it) } },
        deck = {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
                DeckButton(play, Ph.arrowUUpLeft, "Deshacer", undo.isNotEmpty()) { undo.removeLastOrNull()?.let { old -> flight = null; set(old.copy(seconds = state!!.seconds)); play.play(Sound.TICK) } }
                DeckButton(play, Ph.lightbulb, "Pista") {
                    state?.let { s ->
                        val hint = s.hint()
                        tip = hint ?: (null to null)
                        if (hint == null && s.stock.isEmpty() && s.waste.isEmpty()) effects.show { say("No quedan jugadas", 50f, 60f, Gold) }
                        play.play(Sound.BOUNCE)
                    }
                }
            }
        }) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 8.dp).measured(area).pointerInput(play.running) {
            if (play.running) awaitEachGesture {
                val down = awaitFirstDown()
                val now = state ?: return@awaitEachGesture
                val felt = felt()
                if (felt.stock(down.position)) { val next = now.deal(); if (next !== now) commit(next, Sound.BOUNCE); return@awaitEachGesture }
                val from = felt.hit(now, down.position)?.takeIf { now.cards(it).isNotEmpty() } ?: return@awaitEachGesture
                drag = Offset.Zero; held = from
                var moved = false
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    if (change == null) { held = null; break }
                    val delta = change.position - down.position
                    if (moved || delta.getDistance() > 10.dp.toPx()) { moved = true; drag = delta }
                    change.consume()
                    if (!change.pressed) { release(moved); break }
                }
            }
        }) {
            play.frame
            val s = state ?: return@Canvas
            val felt = Felt(size)
            val w = felt.w; val h = felt.h
            fun slot(x: Float, y: Float) = drawRoundRect(Color.White.copy(alpha = .28f), Offset(x + 1f, y + 1f), Size(w - 2f, h - 2f), CornerRadius(w * .12f), style = Stroke(w * .03f))
            val flying = flight
            val hidden = flying?.cards?.toSet() ?: emptySet()
            fun show(card: Int, at: Offset) { if (card !in hidden) drawCard(ink, card, at.x, at.y, w, h) }
            slot(0f, 0f)
            if (s.stock.isNotEmpty()) { back(0f, 0f, w, h); write(ink, "${s.stock.size}", w / 2, h + w * .16f, w * .24f, Color.White.copy(alpha = .75f)) }
            else if (s.waste.isNotEmpty()) write(ink, "↻", w / 2, h / 2, w * .6f, Color.White.copy(alpha = .7f))
            val fan = s.waste.takeLast(s.draw)
            fan.forEachIndexed { i, c -> if (!(held == Spot.Waste && i == fan.lastIndex)) show(c, Offset(felt.column(1) + i * w * .3f, 0f)) }
            if (held == Spot.Waste && fan.size == 1 && s.waste.size > 1) drawCard(ink, s.waste[s.waste.size - 2], felt.column(1), 0f, w, h)
            for (i in 0..3) {
                val x = felt.column(3 + i)
                slot(x, 0f); suit(i, x + w / 2, h / 2, w * .24f, Color.White.copy(alpha = .3f))
                val top = s.homes[i] - if (held == Spot.Home(i) || i * 13 + s.homes[i] - 1 in hidden) 1 else 0
                if (top > 0) drawCard(ink, i * 13 + top - 1, x, 0f, w, h)
            }
            s.table.forEachIndexed { p, pile ->
                val x = felt.column(p)
                if (pile.down.isEmpty() && pile.up.isEmpty()) slot(x, felt.tableTop)
                pile.down.indices.forEach { back(x, felt.tableTop + it * felt.downStep(), w, h) }
                val lifted = (held as? Spot.Table)?.takeIf { it.pile == p }?.index ?: Int.MAX_VALUE
                pile.up.forEachIndexed { i, c -> if (i < lifted) show(c, felt.at(s, Spot.Table(p), i)) }
            }
            fun glow(at: Offset) = drawRoundRect(Gold, at, Size(w, h), CornerRadius(w * .12f), style = Stroke(w * .07f))
            tip?.let { (from, to) ->
                glow(if (from == null) Offset.Zero else felt.at(s, from, index(from)))
                if (to != null) glow(if (to is Spot.Table) felt.at(s, to, (s.table[to.pile].up.size - 1).coerceAtLeast(0)) else felt.at(s, to))
            }
            if (flying != null) {
                val last = if (flying.to is Spot.Table) s.table[flying.to.pile].up.size - flying.cards.size else 0
                flying.cards.forEachIndexed { i, c ->
                    val end = felt.at(s, flying.to, last + i); val start = flying.from + Offset(0f, i * h * .3f)
                    drawCard(ink, c, start.x + (end.x - start.x) * travel.value, start.y + (end.y - start.y) * travel.value, w, h)
                }
            }
            held?.let { from ->
                val base = felt.at(s, from, index(from)) + drag
                s.cards(from).forEachIndexed { i, c -> drawCard(ink, c, base.x, base.y + i * (if (from is Spot.Table) felt.upStep(s.table[from.pile]) else 0f), w, h) }
            }
            withTransform({ scale(size.width / 100f, size.width / 100f, Offset.Zero) }) { with(effects.sparks) { draw(ink, 8f) } }
        }
    }
}
