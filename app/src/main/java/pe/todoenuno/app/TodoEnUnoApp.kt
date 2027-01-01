package pe.todoenuno.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import pe.todoenuno.design.*
import android.content.Context
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import pe.todoenuno.catalog.CatalogMode
import pe.todoenuno.catalog.ToolCatalog
import pe.todoenuno.catalog.ToolCategory
import pe.todoenuno.catalog.ToolDefinition
import pe.todoenuno.catalog.ToolFilters
import pe.todoenuno.games.GameHost
import pe.todoenuno.games.GamesHub
import pe.todoenuno.games.GamesScreen

private enum class Tab(val title: String, val icon: Int, val active: Int, val tag: String, val route: Any) {
    HOME("Inicio", Ph.house, Ph.houseFill, "tab_home", HomeRoute),
    ALL("Herramientas", Ph.squaresFour, Ph.squaresFourFill, "tab_all", AllToolsRoute),
    GAMES("Juegos", Ph.gameController, Ph.gameControllerFill, "tab_games", GamesRoute),
    FAVORITES("Favoritos", Ph.star, Ph.starFill, "tab_favorites", FavoritesRoute),
    SETTINGS("Ajustes", Ph.gearSix, Ph.gearSixFill, "tab_settings", SettingsRoute);

    fun matches(destination: NavDestination?): Boolean = when (this) {
        HOME -> destination?.hasRoute<HomeRoute>()
        ALL -> destination?.hasRoute<AllToolsRoute>()
        GAMES -> destination?.hasRoute<GamesRoute>()
        FAVORITES -> destination?.hasRoute<FavoritesRoute>()
        SETTINGS -> destination?.hasRoute<SettingsRoute>()
    } == true
}

@Composable
fun TodoEnUnoApp(requested: String? = null, onRequestHandled: () -> Unit = {}) {
    val context = LocalContext.current
    val factory = remember(context) { HomeViewModel.factory(context.applicationContext) }
    val model: HomeViewModel = viewModel(factory = factory)
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = Tab.entries.firstOrNull { it.matches(entry?.destination) }
    fun open(id: String) {
        HomePrefs.opened(context, id)
        nav.navigate(ToolRoute(id)) { launchSingleTop = true }
    }
    fun go(tab: Tab) = nav.navigate(tab.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    LaunchedEffect(requested) {
        if (requested != null) {
            nav.popBackStack(nav.graph.findStartDestination().id, inclusive = false)
            open(requested)
            onRequestHandled()
        }
    }
    // Los juegos usan toda la pantalla, también detrás de la cámara frontal.
    val playing = entry?.takeIf { it.destination.hasRoute<ToolRoute>() }?.toRoute<ToolRoute>()?.id?.let(ToolRouting::domain) == ToolDomain.GAMES
    Scaffold(contentWindowInsets = if (playing) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets, bottomBar = {
        if (current != null) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
            Tab.entries.forEach { tab ->
                val on = tab == current
                NavigationBarItem(on, {
                    model.clearSearch()
                    if (tab == Tab.ALL) model.onCategorySelected("Todas")
                    go(tab)
                }, { Ico(if (on) tab.active else tab.icon, size = 25.dp, tint = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) },
                    Modifier.testTag(tab.tag), label = { Text(tab.title) },
                    colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onSurface))
            }
        }
    }) { padding ->
        NavHost(nav, HomeRoute, Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
            enterTransition = { fadeIn(tween(200)) + slideInHorizontally(tween(240)) { it / 12 } }, exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(200)) }, popExitTransition = { fadeOut(tween(140)) + slideOutHorizontally(tween(200)) { it / 12 } }) {
            composable<HomeRoute> {
                HomeScreen(model, ::open) { category ->
                    model.clearSearch()
                    if (category == ToolCategory.JUEGOS) go(Tab.GAMES) else { model.onCategorySelected(category.name); go(Tab.ALL) }
                }
            }
            composable<AllToolsRoute> { CatalogScreen(CatalogMode.ALL, model, ::open) }
            composable<GamesRoute> { GamesHub(::open) }
            composable<FavoritesRoute> { CatalogScreen(CatalogMode.FAVORITES, model, ::open) }
            composable<SettingsRoute> { SettingsScreen() }
            composable<ToolRoute> { back ->
                val id = back.toRoute<ToolRoute>().id
                ToolDetail(id, model, { nav.popBackStack() }) { nav.navigate(ToolGuideRoute(id)) }
            }
            composable<ToolGuideRoute> { back -> ToolGuide(back.toRoute<ToolGuideRoute>().id) { nav.popBackStack() } }
        }
    }
}

@Composable
private fun CatalogScreen(mode: CatalogMode, model: HomeViewModel, open: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("dashboard", Context.MODE_PRIVATE) }
    val favorites by model.favorites.collectAsState()
    val query by model.query.collectAsState()
    val category by model.category.collectAsState()
    var asList by remember { mutableStateOf(prefs.getBoolean("catalog_list", false)) }
    val tools = ToolFilters.visible(ToolCatalog.tools, mode, query, category, favorites)
    val grouped = mode == CatalogMode.ALL && category == "Todas" && query.isBlank()
    val star: @Composable (ToolDefinition) -> Unit = { tool -> FavoriteStar(tool, tool.id in favorites) { model.toggleFavorite(tool.id) } }
    LazyVerticalGrid(GridCells.Adaptive(if (asList) 320.dp else 104.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val full: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
        item(span = full) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (mode == CatalogMode.ALL) "Herramientas" else "Favoritos", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                IconAction(if (asList) Ph.squaresFour else Ph.list, if (asList) "Ver en cuadrícula" else "Ver en lista", filled = true) {
                    asList = !asList; prefs.edit().putBoolean("catalog_list", asList).apply()
                }
            }
        }
        if (mode == CatalogMode.ALL || favorites.size > 6) item(span = full) { SearchField(query, model::onQueryChanged, model::clearSearch) }
        if (mode == CatalogMode.ALL) item(span = full) {
            Picker(listOf<ToolCategory?>(null) + ToolCategory.entries, ToolCategory.entries.firstOrNull { it.name == category },
                label = { it?.title ?: "Todas" }, icon = { it?.let(ToolVisuals::icon) ?: Ph.squaresFour }) { model.onCategorySelected(it?.name ?: "Todas") }
        }
        if (tools.isEmpty()) item(span = full) {
            if (mode == CatalogMode.FAVORITES && favorites.isEmpty()) EmptyState(Ph.star, "Aún no tienes favoritos", "Toca la estrella de cualquier herramienta para verla aquí.")
            else EmptyState(Ph.magnifyingGlass, "Nada coincide con tu búsqueda")
        }
        fun tiles(list: List<ToolDefinition>) = items(list, key = { it.id }) { tool ->
            if (asList) ToolRow(tool, Modifier.testTag("tool_${tool.id}"), { star(tool) }) { open(tool.id) }
            else ToolTile(tool, { star(tool) }) { open(tool.id) }
        }
        if (grouped) ToolCategory.entries.forEach { group ->
            item(key = "h_${group.name}", span = full) { SectionTitle(group.title, Modifier.padding(top = 10.dp)) }
            tiles(tools.filter { it.category == group })
        } else tiles(tools)
    }
}

@Composable
private fun ToolTile(tool: ToolDefinition, star: @Composable () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth().height(134.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).clickable(onClick = onClick)
        .semantics { contentDescription = "${tool.title}: ${tool.description}" }.testTag("tool_${tool.id}")) {
        Column(Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 8.dp), Arrangement.spacedBy(9.dp), Alignment.CenterHorizontally) {
            ToolIcon(tool, size = 54.dp)
            Text(tool.title, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.align(Alignment.TopEnd)) { star() }
    }
}

@Composable
private fun FavoriteStar(tool: ToolDefinition, on: Boolean, toggle: () -> Unit) {
    IconAction(if (on) Ph.starFill else Ph.star, if (on) "Quitar ${tool.title} de favoritos" else "Añadir ${tool.title} a favoritos",
        Modifier.testTag("favorite_${tool.id}"), tint = if (on) Tone.AMBER.to else MaterialTheme.colorScheme.outline, onClick = toggle)
}

@Composable
private fun ToolDetail(id: String, model: HomeViewModel, onClose: () -> Unit, onInfo: () -> Unit) {
    val tool = ToolCatalog.find(id)
    val favorites by model.favorites.collectAsState()
    if (tool != null && ToolRouting.domain(id) == ToolDomain.GAMES) {
        GamesScreen(id, GameHost(id in favorites, { model.toggleFavorite(id) }, onInfo, onClose))
        return
    }
    // La flecha hace lo mismo que «atrás»: primero cierra lo que esté abierto dentro de la herramienta.
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    if (tool == null) {
        Column(Modifier.fillMaxSize()) {
            IconAction(Ph.arrowLeft, "Volver", onClick = onClose)
            EmptyState(Ph.magnifyingGlass, "Esta herramienta no existe")
        }
        return
    }
    ToneTheme(ToolVisuals.tone(tool)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(Ph.arrowLeft, "Volver") { back?.onBackPressed() ?: onClose() }
                Text(tool.title, Modifier.weight(1f).padding(horizontal = 6.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FavoriteStar(tool, tool.id in favorites) { model.toggleFavorite(tool.id) }
                IconAction(Ph.info, "Información", tint = MaterialTheme.colorScheme.onSurfaceVariant, onClick = onInfo)
            }
            Box(Modifier.fillMaxSize()) { AppToolRenderer(id) }
        }
    }
}

@Composable
private fun ToolGuide(id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val tool = ToolCatalog.find(id) ?: return
    ToneTheme(ToolVisuals.tone(tool)) {
        Column(Modifier.fillMaxSize()) {
            IconAction(Ph.arrowLeft, "Volver a la herramienta", Modifier.padding(6.dp), onClick = onBack)
            ToolColumn {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    ToolIcon(tool, size = 104.dp)
                    Text(tool.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Text(tool.description, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    Text(tool.category.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                if (remember { Shortcuts.canPin(context) }) {
                    MainButton("Poner en la pantalla de inicio", Modifier.fillMaxWidth(), Ph.export) { Shortcuts.pin(context, tool) }
                    Text("Crea un icono en tu teléfono que abre directo esta herramienta.", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
