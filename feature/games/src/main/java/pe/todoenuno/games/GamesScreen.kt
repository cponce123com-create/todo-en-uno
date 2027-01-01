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
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** Oculta las barras del sistema y fija la orientación del juego; al salir deja todo como estaba. */
@Composable
private fun FullScreen(landscape: Boolean) {
    val context = LocalContext.current
    DisposableEffect(context, landscape) {
        val activity = context.activity() ?: return@DisposableEffect onDispose { }
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        val orientation = activity.requestedOrientation
        activity.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            bars.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = orientation
        }
    }
}

@Composable
fun GamesScreen(id: String, host: GameHost = GameHost(false, {}, {}, {})) {
    val info = Games.find(id)
    if (info == null) {
        EmptyState(Ph.gameController, "Este juego ya no está")
        return
    }
    FullScreen(info.landscape)
    val play = rememberPlay(info)
    CompositionLocalProvider(LocalGameHost provides host) {
        when (id) {
            "snake" -> SnakeScreen(play)
            "breakout" -> BricksScreen(play)
            "shooter" -> ShipScreen(play)
            "race" -> RaceScreen(play)
            "llama" -> LlamaScreen(play)
            "hockey" -> HockeyScreen(play)
            "2048" -> TilesScreen(play)
            "blocks" -> FitScreen(play)
            "mines" -> MinesScreen(play)
            "sudoku" -> SudokuScreen(play)
            "solitaire" -> SolitaireScreen(play)
            "four" -> FourScreen(play)
        }
    }
}

/** Lo más representativo de cada juego para su portada: récord, mejor tiempo o victorias. */
private fun GameStore.summary(id: String): String? = when (id) {
    "mines" -> listOf("EASY", "MEDIUM", "HARD").map { best("mines_$it") }.filter { it > 0 }.minOrNull()?.let { "Mejor ${clockText(it)}" }
    "sudoku" -> (0..2).map { best("sudoku_$it") }.filter { it > 0 }.minOrNull()?.let { "Mejor ${clockText(it)}" }
    "solitaire" -> best(id).takeIf { it > 0 }?.let { "Mejor ${clockText(it)}" }
    "hockey" -> listOf("EASY", "MEDIUM", "HARD").sumOf { best("hockey_$it") }.takeIf { it > 0 }?.let { if (it == 1) "1 victoria" else "$it victorias" }
    "four" -> listOf("EASY", "MEDIUM", "HARD").sumOf { best("four_$it") }.takeIf { it > 0 }?.let { if (it == 1) "1 victoria" else "$it victorias" }
    else -> best(id).takeIf { it > 0 }?.let { "Récord $it" }
}

/** Sección Juegos: el último jugado arriba y las portadas por tipo. */
@Composable
fun GamesHub(onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { GameStore(context) }
    val last = remember { store.last?.let(Games::find) }
    LazyVerticalGrid(GridCells.Adaptive(152.dp), Modifier.fillMaxSize().testTag("games_hub"), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text("Juegos", style = MaterialTheme.typography.headlineMedium)
                Text("Sin anuncios y sin Internet", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val hero = last ?: Games.find("llama")!!
        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(28.dp)).clickable(role = Role.Button) { onOpen(hero.id) }.testTag("game_hero")) {
                GameCover(hero, Modifier.fillMaxSize(), .2f)
                Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .78f)))).padding(start = 18.dp, end = 14.dp, top = 40.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (last != null) "Seguir jugando" else "Empieza por aquí", color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.labelLarge)
                        Text(hero.title, color = Color.White, style = MaterialTheme.typography.headlineSmall)
                    }
                    Box(Modifier.size(52.dp).clip(CircleShape).background(hero.accent), Alignment.Center) { Ico(Ph.play, size = 24.dp, tint = hero.ink) }
                }
            }
        }
        for ((title, arcade) in listOf("Acción" to true, "Mesa y lógica" to false)) {
            item(span = { GridItemSpan(maxLineSpan) }) { Text(title, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleLarge) }
            items(Games.all.filter { it.arcade == arcade }, key = { it.id }) { info ->
                val shape = RoundedCornerShape(24.dp)
                Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainer).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .clickable(role = Role.Button) { onOpen(info.id) }.semantics(mergeDescendants = true) { contentDescription = "${info.title}: ${info.goal}" }.testTag("tool_${info.id}")) {
                    GameCover(info, Modifier.fillMaxWidth().aspectRatio(1.25f).clip(RoundedCornerShape(22.dp)))
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(info.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(store.summary(info.id) ?: "Sin jugar todavía", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}
