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
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.selection.selectable

/** Lo que el menú necesita de la app y no del juego. */
class GameHost(val favorite: Boolean, val onFavorite: () -> Unit, val onInfo: () -> Unit, val onExit: () -> Unit)
internal val LocalGameHost = staticCompositionLocalOf { GameHost(false, {}, {}, {}) }

/**
 * Marco de pantalla completa. El tablero ocupa todo lo que dejan el marcador y los mandos;
 * en horizontal lo ocupa todo y los mandos van encima, en las esquinas donde caen los pulgares.
 */
@Composable
internal fun GameStage(
    play: Play,
    onNew: () -> Unit,
    resumable: Boolean = false,
    hud: @Composable RowScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    options: (@Composable ColumnScope.() -> Unit)? = null,
    left: (@Composable () -> Unit)? = null,
    right: (@Composable () -> Unit)? = null,
    deck: (@Composable () -> Unit)? = null,
    backdrop: (DrawScope.() -> Unit)? = null,
    board: @Composable BoxScope.() -> Unit,
) {
    val info = play.info
    val fresh = { onNew(); play.begin() }
    BackHandler(play.phase == Phase.PLAYING || play.phase == Phase.ENDING) { play.pause() }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(info.sky, info.ground))).systemGestureExclusion().testTag("game_${info.id}")) {
            if (backdrop != null) Canvas(Modifier.fillMaxSize()) { backdrop() }
            val bar: @Composable (Modifier) -> Unit = { modifier ->
                Row(modifier.fillMaxWidth().height(56.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    GlassAction(Ph.pause, "Pausa", play.running) { play.pause() }
                    Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically, content = hud)
                    actions()
                }
            }
            val sides: @Composable (Modifier) -> Unit = { modifier ->
                if (left != null || right != null) Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
                    val first = if (play.lefty) right else left
                    val second = if (play.lefty) left else right
                    if (first != null) first() else Spacer(Modifier.size(1.dp))
                    if (second != null) second() else Spacer(Modifier.size(1.dp))
                }
            }
            // Con el menú abierto, el lector de pantalla no debe ofrecer lo que queda debajo.
            val covered = if (play.phase == Phase.PLAYING || play.phase == Phase.ENDING) Modifier else Modifier.clearAndSetSemantics { }
            if (info.landscape) Box(Modifier.fillMaxSize().then(covered)) {
                Box(Modifier.fillMaxSize().testTag("game_board"), content = board)
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    bar(Modifier.align(Alignment.TopCenter).padding(horizontal = 14.dp))
                    sides(Modifier.align(Alignment.BottomCenter).padding(horizontal = 22.dp, vertical = 16.dp))
                }
            } else Column(Modifier.fillMaxSize().then(covered).windowInsetsPadding(WindowInsets.safeDrawing)) {
                bar(Modifier.padding(horizontal = 10.dp))
                Box(Modifier.fillMaxWidth().weight(1f).testTag("game_board"), content = board)
                deck?.invoke()
                sides(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 22.dp))
            }
            AnimatedVisibility(play.phase != Phase.PLAYING && play.phase != Phase.ENDING, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
                GameMenu(play, resumable, fresh, options, left != null && right != null)
            }
        }
    }
}

@Composable
internal fun GlassAction(icon: Int, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = .28f)).clickable(enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description }, Alignment.Center) { Ico(icon, size = 22.dp, tint = Color.White.copy(alpha = if (enabled) 1f else .4f)) }
}

/** Dato del marcador. Recibe una función para que solo se repinte este texto cuando cambia. */
@Composable
internal fun HudStat(label: String, value: () -> String) {
    Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = .28f)).padding(horizontal = 12.dp, vertical = 7.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Text(label, color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.labelMedium)
        Text(value(), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
}

@Composable
internal fun HudLives(play: Play) {
    Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = .28f)).padding(horizontal = 12.dp, vertical = 9.dp)
        .semantics(mergeDescendants = true) { contentDescription = "Vidas: ${play.lives}" }, Arrangement.spacedBy(4.dp)) {
        repeat(maxOf(3, play.lives)) { Ico(Ph.heart, size = 18.dp, tint = if (it < play.lives) Color(0xFFFF6B7D) else Color.White.copy(alpha = .25f)) }
    }
}

/** Opciones excluyentes del menú: dificultad, modo, jugadores. */
@Composable
internal fun <T> MenuChoice(play: Play, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = .3f)).padding(4.dp)) {
        options.forEach { option ->
            val on = option == selected
            Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp)).background(if (on) play.info.accent else Color.Transparent)
                .selectable(on, role = Role.RadioButton) { onSelect(option) }.padding(horizontal = 4.dp), Alignment.Center) {
                Text(label(option), color = if (on) play.info.ink else Color.White, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun BigButton(play: Play, text: String, icon: Int, modifier: Modifier = Modifier.fillMaxWidth(), soft: Boolean = false, onClick: () -> Unit) {
    val ink = if (soft) Color.White else play.info.ink
    Row(modifier.height(if (soft) 50.dp else 58.dp).clip(RoundedCornerShape(20.dp)).background(if (soft) Color.White.copy(alpha = .14f) else play.info.accent)
        .clickable(role = Role.Button, onClick = onClick), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Ico(icon, size = 22.dp, tint = ink)
        Text(text, color = ink, style = if (soft) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Toggle(play: Play, icon: Int, text: String, on: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(if (on) Color.White.copy(alpha = .2f) else Color.Black.copy(alpha = .25f))
        .clickable(role = Role.Switch) { onChange(!on) }.semantics { stateDescription = if (on) "Activado" else "Desactivado" }.padding(vertical = 10.dp, horizontal = 4.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        Ico(icon, size = 24.dp, tint = if (on) play.info.accent else Color.White.copy(alpha = .5f))
        Text(text, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = if (on) 1f else .6f), textAlign = TextAlign.Center)
    }
}

@Composable
private fun GameMenu(play: Play, resumable: Boolean, onNew: () -> Unit, options: (@Composable ColumnScope.() -> Unit)?, handed: Boolean) {
    val info = play.info
    val host = LocalGameHost.current
    val end = play.ending.takeIf { play.phase == Phase.OVER }
    val paused = play.phase == Phase.PAUSED
    val solid = !paused && end == null
    Box(Modifier.fillMaxSize().then(if (solid) Modifier.background(Brush.verticalGradient(listOf(info.sky, info.ground))) else Modifier.background(Color(0xE8070B1A)))
        // El menú tapa el tablero: los toques no deben llegar debajo.
        .pointerInput(Unit) { detectTapGestures { } }.windowInsetsPadding(WindowInsets.safeDrawing)) {
        val body: @Composable ColumnScope.(Boolean) -> Unit = { wide ->
            // En horizontal hay poca altura: los botones secundarios van uno al lado del otro.
            val pair: @Composable (@Composable (Modifier) -> Unit, @Composable (Modifier) -> Unit) -> Unit = { one, two ->
                if (wide) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { one(Modifier.weight(1f)); two(Modifier.weight(1f)) }
                else { one(Modifier.fillMaxWidth()); two(Modifier.fillMaxWidth()) }
            }
            when {
                end != null -> {
                    Ico(if (end.won) Ph.trophy else Ph.flag, size = if (wide) 44.dp else 64.dp, tint = info.accent)
                    Text(end.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    if (end.detail.isNotEmpty()) Text(end.detail, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = .85f), textAlign = TextAlign.Center)
                    if (play.record) Text("¡Nuevo récord!", Modifier.clip(CircleShape).background(info.accent).padding(horizontal = 16.dp, vertical = 6.dp), color = info.ink, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    BigButton(play, "Jugar otra vez", Ph.arrowCounterClockwise, onClick = onNew)
                    pair({ BigButton(play, "Menú del juego", Ph.list, it, soft = true) { play.phase = Phase.MENU } }, { BigButton(play, "Salir", Ph.signOut, it, soft = true, onClick = host.onExit) })
                }
                paused -> {
                    Text("En pausa", style = MaterialTheme.typography.headlineMedium)
                    BigButton(play, "Continuar", Ph.play) { play.phase = Phase.PLAYING }
                    pair({ BigButton(play, "Empezar de nuevo", Ph.arrowCounterClockwise, it, soft = true, onClick = onNew) }, { BigButton(play, "Salir", Ph.signOut, it, soft = true, onClick = host.onExit) })
                    Toggles(play, handed)
                }
                else -> {
                    Text(info.title, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
                    Text(info.goal, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = .85f), textAlign = TextAlign.Center)
                    options?.invoke(this)
                    if (resumable) BigButton(play, "Continuar partida", Ph.play) { play.begin() }
                    BigButton(play, if (resumable) "Partida nueva" else "Jugar", if (resumable) Ph.arrowCounterClockwise else Ph.play, soft = resumable, onClick = onNew)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = .22f)).padding(14.dp), Arrangement.spacedBy(10.dp)) {
                        info.howTo.forEach { (icon, text) ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Ico(icon, size = 22.dp, tint = info.accent)
                                Text(text, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    Toggles(play, handed)
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth > maxHeight) Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
                if (solid) Box(Modifier.weight(.85f).fillMaxHeight().padding(top = 56.dp, bottom = 16.dp), Alignment.Center) { GameCover(info, Modifier.aspectRatio(1.25f).clip(RoundedCornerShape(30.dp))) }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 18.dp).wrapContentWidth().widthIn(max = 420.dp),
                    Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { body(true) }
            } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 60.dp, bottom = 24.dp).wrapContentWidth().widthIn(max = 440.dp),
                Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                if (solid) GameCover(info, Modifier.fillMaxWidth(.74f).aspectRatio(1.25f).clip(RoundedCornerShape(30.dp)))
                body(false)
            }
        }
        if (solid) Row(Modifier.fillMaxWidth().padding(10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            GlassAction(Ph.arrowLeft, "Volver", onClick = host.onExit)
            Spacer(Modifier.weight(1f))
            GlassAction(if (host.favorite) Ph.starFill else Ph.star, if (host.favorite) "Quitar de favoritos" else "Añadir a favoritos", onClick = host.onFavorite)
            GlassAction(Ph.info, "Información", onClick = host.onInfo)
        }
    }
}

@Composable
private fun Toggles(play: Play, handed: Boolean) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Toggle(play, if (play.sound) Ph.speakerHigh else Ph.speakerSlash, "Sonido", play.sound, Modifier.weight(1f), play::chooseSound)
        Toggle(play, Ph.vibrate, "Vibración", play.buzz, Modifier.weight(1f), play::chooseBuzz)
        if (handed) Toggle(play, Ph.arrowsLeftRight, "Zurdo", play.lefty, Modifier.weight(1f), play::chooseLefty)
    }
}
