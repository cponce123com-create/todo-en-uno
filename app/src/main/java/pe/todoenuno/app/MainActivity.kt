package pe.todoenuno.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import pe.todoenuno.catalog.ToolCatalog
import pe.todoenuno.design.Appearance
import pe.todoenuno.design.TodoTheme
import pe.todoenuno.design.isDarkNow

class MainActivity : ComponentActivity() {
    /** Herramienta pedida desde un acceso directo o una notificación, pendiente de abrir. */
    private var requested by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Appearance.load(this)
        enableEdgeToEdge()
        if (savedInstanceState == null) requested = toolIn(intent)
        Shortcuts.refresh(this)
        setContent {
            val dark = isDarkNow()
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(style, style)
                onDispose {}
            }
            TodoTheme(dark) { TodoEnUnoApp(requested) { requested = null } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requested = toolIn(intent)
    }

    /** Solo acepta identificadores del catálogo: el enlace puede venir de otra aplicación. */
    private fun toolIn(intent: Intent?): String? = intent?.data
        ?.takeIf { it.scheme == "todoenuno" && it.host == "tool" }?.lastPathSegment?.takeIf { ToolCatalog.find(it) != null }
}
