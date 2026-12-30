package pe.todoenuno.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import pe.todoenuno.catalog.ToolCatalog
import pe.todoenuno.catalog.ToolDefinition

/** Accesos directos: al mantener presionado el icono de la app y en la pantalla de inicio del teléfono. */
object Shortcuts {
    private val fixed = listOf("sos", "qrscan", "notes", "calculator")

    fun refresh(context: Context) {
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, fixed.mapNotNull(ToolCatalog::find).map { build(context, it) }) }
    }

    fun canPin(context: Context) = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    fun pin(context: Context, tool: ToolDefinition) {
        runCatching { ShortcutManagerCompat.requestPinShortcut(context, build(context, tool), null) }
    }

    private fun build(context: Context, tool: ToolDefinition) = ShortcutInfoCompat.Builder(context, "tool_${tool.id}")
        .setShortLabel(tool.title).setLongLabel(tool.title).setIcon(IconCompat.createWithAdaptiveBitmap(draw(context, tool)))
        .setIntent(Intent(Intent.ACTION_VIEW, Uri.parse("todoenuno://tool/${tool.id}")).setPackage(context.packageName)
            .setClass(context, MainActivity::class.java))
        .build()

    private fun draw(context: Context, tool: ToolDefinition): Bitmap {
        val side = 324
        val tone = ToolVisuals.tone(tool)
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawPaint(Paint().apply {
            shader = LinearGradient(0f, 0f, side.toFloat(), side.toFloat(), tone.from.toArgb(), tone.to.toArgb(), Shader.TileMode.CLAMP)
        })
        ContextCompat.getDrawable(context, ToolVisuals.icon(tool.id))?.mutate()?.apply {
            setTint(tone.ink.toArgb())
            val margin = side * 31 / 100
            setBounds(margin, margin, side - margin, side - margin)
            draw(canvas)
        }
        return bitmap
    }
}
