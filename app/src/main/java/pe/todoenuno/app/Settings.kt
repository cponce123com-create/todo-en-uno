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
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import pe.todoenuno.catalog.ToolCatalog

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirming by remember { mutableStateOf<android.net.Uri?>(null) }
    var licenses by remember { mutableStateOf(false) }
    fun work(done: String, failed: String, block: suspend () -> Unit) = scope.launch {
        try { block(); context.say(done) } catch (error: Exception) {
            if (error is CancellationException) throw error
            context.say(error.message?.takeIf { error is IllegalArgumentException } ?: failed)
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) work("Copia guardada", "No se pudo guardar la copia") { Backup.export(context, uri) }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { confirming = it }
    ToolColumn {
        Text("Ajustes", style = MaterialTheme.typography.headlineMedium)
        SectionTitle("Apariencia")
        Panel(spacing = 16.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ThemeMode.entries.forEach { mode ->
                    val on = mode == Appearance.mode
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                        .background(if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(role = Role.RadioButton) { Appearance.choose(context, newMode = mode) }.padding(vertical = 14.dp),
                        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                        val ink = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        Ico(when (mode) { ThemeMode.SYSTEM -> Ph.circleHalf; ThemeMode.LIGHT -> Ph.sun; ThemeMode.DARK -> Ph.moon }, size = 28.dp, tint = ink)
                        Text(mode.title, color = ink, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Appearance.accents.forEach { tone ->
                    val on = tone == Appearance.accent
                    Box(Modifier.size(46.dp).clip(CircleShape).background(Brush.linearGradient(listOf(tone.from, tone.to)))
                        .clickable(role = Role.RadioButton) { Appearance.choose(context, newAccent = tone) }
                        .semantics { contentDescription = "Color ${tone.title}" }, Alignment.Center) { if (on) Ico(Ph.check, tint = tone.ink) }
                }
            }
        }
        SectionTitle("Copia de seguridad")
        Panel {
            Text("Guarda en un archivo tus notas, listas, gastos, contactos, recordatorios y favoritos.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MainButton("Guardar copia", Modifier.weight(1f), Ph.downloadSimple) { export.launch("TodoEnUno-${LocalDate.now()}.json") }
                SoftButton("Restaurar", Modifier.weight(1f).height(54.dp), Ph.uploadSimple) { restore.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
            }
            Note("No incluye las fotos del DNI ni las grabaciones. El archivo no está cifrado: guárdalo en un lugar tuyo.")
        }
        SectionTitle("Acerca de")
        Panel {
            Text("Todo en Uno ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
            Text("${ToolCatalog.tools.size} herramientas. Sin anuncios y sin cuentas. Algunas funciones consultan servicios externos.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton({ context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/cponce123com-create/todo-en-uno/blob/codex/politica-privacidad-play/docs/POLITICA_DE_PRIVACIDAD.md"))) }) { Text("Política de privacidad") }
            TextButton({ licenses = true }) { Text("Créditos y licencias") }
        }
    }
    confirming?.let { uri ->
        AlertDialog({ confirming = null }, {
            TextButton({ confirming = null; work("Copia restaurada", "No se pudo leer esa copia") { Backup.restore(context, uri) } }) { Text("Restaurar") }
        }, dismissButton = { TextButton({ confirming = null }) { Text("Cancelar") } }, title = { Text("¿Restaurar esta copia?") },
            text = { Text("Lo que tengas ahora en notas, listas, gastos, contactos y recordatorios se reemplazará por lo de la copia.") })
    }
    if (licenses) AlertDialog({ licenses = false }, { TextButton({ licenses = false }) { Text("Cerrar") } }, title = { Text("Créditos y licencias") }, text = {
        val text = remember {
            listOf("Iconos: Phosphor Icons" to "phosphor-icons", "Letra: Outfit" to "outfit", "Letra: JetBrains Mono" to "jetbrains-mono").joinToString("\n\n———\n\n") { (name, file) ->
                name + "\n\n" + runCatching { context.assets.open("licenses/$file.txt").bufferedReader().use { it.readText() } }.getOrDefault("")
            }
        }
        Text("Datos: IGP y USGS (sismos), Open-Meteo (clima), Frankfurter (cambio), BibleAquifer (RV1909).\n\n$text",
            Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall)
    })
}
