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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import pe.todoenuno.alerts.Alerts
import pe.todoenuno.catalog.CatalogMode
import pe.todoenuno.catalog.ToolCatalog
import pe.todoenuno.catalog.ToolCategory
import pe.todoenuno.catalog.ToolDefinition
import pe.todoenuno.catalog.ToolFilters
import pe.todoenuno.daily.whenText
import pe.todoenuno.peru.MagnitudeBadge
import pe.todoenuno.peru.QuakeCache
import pe.todoenuno.peru.Weather
import pe.todoenuno.peru.agoText
import pe.todoenuno.peru.weatherDescription
import pe.todoenuno.peru.weatherIcon
import pe.todoenuno.sensor.rememberQuickTorch
import pe.todoenuno.utilities.rememberBattery
import pe.todoenuno.utilities.storage

/** Accesos elegidos y herramientas usadas hace poco. */
object HomePrefs {
    const val MAX_QUICK = 8
    private val defaults = listOf("calculator", "qrscan", "notes", "lists", "recorder", "converter", "countdown", "docscan")
    private fun prefs(context: Context) = context.getSharedPreferences("dashboard", Context.MODE_PRIVATE)
    private fun parse(value: String?) = value.orEmpty().split(',').filter { ToolCatalog.find(it) != null }.distinct()

    fun raw(context: Context): String? = prefs(context).getString("quick_access", null)
    fun saveRaw(context: Context, value: String) = prefs(context).edit().putString("quick_access", value).apply()
    fun quick(context: Context): List<String> = parse(raw(context)).take(MAX_QUICK).ifEmpty { defaults }
    fun recent(context: Context): List<String> = parse(prefs(context).getString("recent", null))
    fun opened(context: Context, id: String) =
        prefs(context).edit().putString("recent", (listOf(id) + recent(context)).distinct().take(10).joinToString(",")).apply()
}

@Composable
fun HomeScreen(model: HomeViewModel, onOpen: (String) -> Unit, onCategory: (ToolCategory) -> Unit) {
    val context = LocalContext.current
    val query by model.query.collectAsState()
    var quick by remember { mutableStateOf(HomePrefs.quick(context)) }
    val recent = remember { HomePrefs.recent(context) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val results = remember(query) {
        if (query.isBlank()) emptyList() else ToolFilters.visible(ToolCatalog.tools, CatalogMode.ALL, query, "Todas", emptySet())
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Greeting() }
        item { SearchField(query, model::onQueryChanged, model::clearSearch) }
        if (query.isNotBlank()) {
            if (results.isEmpty()) item { EmptyState(Ph.magnifyingGlass, "No encontramos «${query.trim()}»", "Prueba con otra palabra, como «medir» o «foto».") }
            items(results, key = { it.id }) { ToolRow(it, Modifier.testTag("tool_${it.id}")) { onOpen(it.id) } }
        } else {
            item { LivePanel(onOpen) }
            item {
                SectionTitle("Tus accesos") {
                    TextButton({ editing = true }) { Text("Editar") }
                }
            }
            items(quick.mapNotNull(ToolCatalog::find).chunked(4), key = { row -> "q" + row.joinToString { it.id } }) { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                    row.forEach { ToolCell(it, Modifier.weight(1f).testTag("tool_${it.id}")) { onOpen(it.id) } }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            val last = recent.filter { it !in quick }.mapNotNull(ToolCatalog::find).take(6)
            if (last.isNotEmpty()) {
                item { SectionTitle("Usadas hace poco") }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        last.forEach { tool ->
                            Row(Modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                                .clickable(role = Role.Button) { onOpen(tool.id) }.padding(8.dp).padding(end = 8.dp),
                                Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                                ToolIcon(tool, size = 34.dp)
                                Text(tool.title, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
            item { SectionTitle("Categorías") }
            items(ToolCategory.entries.chunked(2), key = { it.first().name }) { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    row.forEach { CategoryCard(it, Modifier.weight(1f)) { onCategory(it) } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    if (editing) QuickEditor(quick, { editing = false }) { quick = it; HomePrefs.saveRaw(context, it.joinToString(",")) }
}

@Composable
private fun Greeting() {
    val hour = LocalTime.now().hour
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Tone.BLUE.from, Color(0xFF1B2FA8)))), Alignment.Center) {
            Image(painterResource(R.drawable.ic_marca), null, Modifier.size(28.dp))
        }
        Column {
            Text(when (hour) { in 5..11 -> "Buenos días"; in 12..18 -> "Buenas tardes"; else -> "Buenas noches" }, style = MaterialTheme.typography.headlineSmall)
            Text(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.forLanguageTag("es-PE")).format(LocalDate.now()).replaceFirstChar(Char::uppercase),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SearchField(query: String, onChange: (String) -> Unit, onClear: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    TextField(query, onChange, Modifier.fillMaxWidth().testTag("tool_search"), singleLine = true,
        placeholder = { Text("¿Qué necesitas hacer?") }, leadingIcon = { Ico(Ph.magnifyingGlass, tint = scheme.primary) },
        trailingIcon = if (query.isEmpty()) null else ({ IconAction(Ph.x, "Limpiar búsqueda", onClick = onClear) }),
        shape = RoundedCornerShape(20.dp), colors = TextFieldDefaults.colors(focusedContainerColor = scheme.surfaceContainer,
            unfocusedContainerColor = scheme.surfaceContainer, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
}

/** Lo que se consulta a cada rato, sin entrar a ninguna herramienta. */
@Composable
private fun LivePanel(onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val torch = rememberQuickTorch()
    val battery = rememberBattery()
    val (free, total) = remember { storage() }
    var forecast by remember { mutableStateOf(Weather.cached(context)) }
    LaunchedEffect(Unit) { forecast = Weather.refreshIfOld(context) }
    val quake = remember { QuakeCache.load(context).firstOrNull() }
    val next = remember { Alerts.reminders(context).filter { it.enabled && it.at > System.currentTimeMillis() }.minByOrNull { it.at } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (torch.available) {
                val scheme = MaterialTheme.colorScheme
                val back = if (torch.on) Brush.linearGradient(listOf(Tone.AMBER.from, Tone.AMBER.to)) else SolidColor(scheme.surfaceContainer)
                val ink = if (torch.on) Tone.AMBER.ink else scheme.onSurface
                LiveTile(back, Modifier.weight(1f).semantics { stateDescription = if (torch.on) "Encendida" else "Apagada" }, "Linterna", { torch.toggle() }) {
                    Ico(Ph.flashlight, size = 40.dp, tint = if (torch.on) ink else Tone.AMBER.readable())
                    Spacer(Modifier.weight(1f))
                    Text("Linterna", color = ink, style = MaterialTheme.typography.titleMedium)
                    Text(if (torch.on) "Encendida" else "Toca para encender", color = ink, style = MaterialTheme.typography.bodySmall)
                }
            }
            val now = forecast
            val tone = if (now != null && !now.day) Tone.INDIGO else Tone.BLUE
            LiveTile(Brush.linearGradient(listOf(tone.from, tone.to)), Modifier.weight(1f), "Clima", { onOpen("weather") }) {
                if (now == null) {
                    Ico(Ph.cloudSun, size = 40.dp, tint = Color.White)
                    Spacer(Modifier.weight(1f))
                    Text("Clima", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text("Elige tu ciudad", color = Color.White, style = MaterialTheme.typography.bodySmall)
                } else {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("${now.temperature.roundToInt()}°", color = Color.White, fontSize = 42.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold)
                        Ico(weatherIcon(now.code, now.day), size = 38.dp, tint = Color.White)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(now.place.name, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(weatherDescription(now.code), color = Color.White, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val used = if (total > 0) 1f - free.toFloat() / total else 0f
            val level = battery?.percent ?: 0
            Meter("Batería", level / 100f, "$level", when { level <= 20 -> Tone.RED; battery?.charging == true -> Tone.AMBER; else -> Tone.GREEN }, Modifier.weight(1f)) { onOpen("device") }
            Meter("Espacio usado", used, "${(used * 100).roundToInt()}", if (used > .9f) Tone.RED else Tone.CYAN, Modifier.weight(1f)) { onOpen("device") }
            LiveTile(Brush.linearGradient(listOf(Tone.RED.from, Tone.RED.to)), Modifier.weight(1f), "Emergencia", { onOpen("sos") }, 116.dp) {
                Ico(Ph.siren, size = 38.dp, tint = Color.White)
                Spacer(Modifier.weight(1f))
                Text("Emergencia", color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
        }
        if (next != null) Panel(onClick = { onOpen("reminders") }, padding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                IconTile(Ph.bellRinging, Tone.VIOLET, size = 46.dp)
                Column { Text(next.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(whenText(next.at), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        Panel(Modifier.testTag("priority_earthquake"), onClick = { onOpen("earthquakes") }, padding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (quake == null) IconTile(Ph.pulse, Tone.RED, size = 46.dp) else MagnitudeBadge(quake.magnitude, Modifier.size(46.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (quake == null) "Sismos en Perú" else quake.reference, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (quake == null) "Últimos reportes del IGP" else "Último sismo reportado · " + (quake.eventTimeMillis?.let(::agoText) ?: quake.date),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Ico(Ph.caretRight, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LiveTile(back: Brush, modifier: Modifier, name: String, onClick: () -> Unit, height: Dp = 142.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(modifier.height(height).clip(shape).background(back).border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f), shape)
        .clickable(role = Role.Button, onClickLabel = name, onClick = onClick).padding(14.dp), content = content)
}

@Composable
private fun Meter(label: String, value: Float, text: String, tone: Tone, modifier: Modifier, onClick: () -> Unit) {
    LiveTile(SolidColor(MaterialTheme.colorScheme.surfaceContainer), modifier, label, onClick, 116.dp) {
        Ring(value, Modifier.size(58.dp), 7.dp, tone.readable()) { Text(text, style = MaterialTheme.typography.titleMedium) }
        Spacer(Modifier.weight(1f))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Icono con nombre debajo, como en un cajón de aplicaciones. */
@Composable
fun ToolCell(tool: ToolDefinition, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = "${tool.title}: ${tool.description}" }.padding(vertical = 8.dp, horizontal = 2.dp),
        Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally) {
        ToolIcon(tool, size = 60.dp)
        Text(tool.title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ToolRow(tool: ToolDefinition, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}, onClick: () -> Unit) {
    Panel(modifier.semantics { contentDescription = "${tool.title}: ${tool.description}" }, onClick = onClick, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ToolIcon(tool, size = 48.dp)
            Column(Modifier.weight(1f)) {
                Text(tool.title, style = MaterialTheme.typography.titleMedium)
                Text(tool.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            trailing()
        }
    }
}

@Composable
private fun CategoryCard(category: ToolCategory, modifier: Modifier, onClick: () -> Unit) {
    val count = remember(category) { ToolCatalog.tools.count { it.category == category } }
    Panel(modifier, onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            val tone = ToolVisuals.tone(category)
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(tone.from.copy(alpha = .2f)), Alignment.Center) {
                Ico(ToolVisuals.icon(category), size = 24.dp, tint = tone.readable())
            }
            Column {
                Text(category.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$count", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickEditor(selected: List<String>, close: () -> Unit, save: (List<String>) -> Unit) {
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(close) {
        Column(Modifier.padding(horizontal = 16.dp).imePadding(), Arrangement.spacedBy(10.dp)) {
            Text("Elige hasta ${HomePrefs.MAX_QUICK} (${selected.size} elegidas)", style = MaterialTheme.typography.titleLarge)
            Field(query, { query = it.take(40) }, "Buscar", leading = Ph.magnifyingGlass)
            val shown = ToolFilters.visible(ToolCatalog.tools, CatalogMode.ALL, query, "Todas", emptySet()).sortedByDescending { it.id in selected }
            LazyColumn(Modifier.heightIn(max = 460.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(shown, key = { it.id }) { tool ->
                    val on = tool.id in selected
                    val enabled = if (on) selected.size > 1 else selected.size < HomePrefs.MAX_QUICK
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(enabled, role = Role.Checkbox) {
                        save(if (on) selected - tool.id else selected + tool.id)
                    }.padding(8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        ToolIcon(tool, size = 42.dp)
                        Text(tool.title, Modifier.weight(1f))
                        Checkbox(on, null, enabled = enabled)
                    }
                }
            }
        }
    }
}
