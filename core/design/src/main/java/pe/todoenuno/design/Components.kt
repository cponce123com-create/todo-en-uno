package pe.todoenuno.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Icono vectorial. Sin [description] se considera decorativo y TalkBack lo omite. */
@Composable
fun Ico(@DrawableRes icon: Int, modifier: Modifier = Modifier, size: Dp = 22.dp,
        tint: Color = MaterialTheme.colorScheme.onSurface, description: String? = null) {
    Icon(painterResource(icon), description, modifier.size(size), tint)
}

/** Ficha de color con icono: la firma visual de cada herramienta. */
@Composable
fun IconTile(@DrawableRes icon: Int, tone: Tone, modifier: Modifier = Modifier, size: Dp = 52.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * .3f))
            .background(Brush.linearGradient(listOf(tone.from, tone.to))),
        contentAlignment = Alignment.Center,
    ) { Ico(icon, size = size * .56f, tint = tone.ink) }
}

/** Contenedor estándar de una herramienta: centra, desplaza y deja sitio al teclado. */
@Composable
fun ToolColumn(
    modifier: Modifier = Modifier,
    centered: Boolean = false,
    spacing: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 620.dp).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = if (centered) Arrangement.spacedBy(spacing, Alignment.CenterVertically)
                else Arrangement.spacedBy(spacing),
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
            content = content,
        )
    }
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    padding: Dp = 16.dp,
    spacing: Dp = 10.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val body: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(padding), Arrangement.spacedBy(spacing), content = content)
    }
    if (onClick == null) Surface(modifier.fillMaxWidth(), shape, color, border = border, content = body)
    else Surface(onClick, modifier.fillMaxWidth(), shape = shape, color = color, border = border, content = body)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        trailing()
    }
}

/** Cifra grande de ancho fijo. */
@Composable
fun Readout(text: String, modifier: Modifier = Modifier, unit: String = "", size: TextUnit = 52.sp,
            color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text, fontFamily = Digits, fontSize = size, lineHeight = size * 1.1f, color = color,
            maxLines = 1, softWrap = false)
        if (unit.isNotEmpty()) Text(unit, Modifier.padding(bottom = 8.dp),
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null,
               enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick, modifier.heightIn(min = 54.dp), enabled, RoundedCornerShape(18.dp),
        ButtonDefaults.buttonColors(
            containerColor = if (danger) scheme.error else scheme.primary,
            contentColor = if (danger) scheme.onError else scheme.onPrimary),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) { ButtonContent(text, icon, if (!enabled) scheme.onSurface.copy(alpha = .38f)
        else if (danger) scheme.onError else scheme.onPrimary) }
}

@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null,
               enabled: Boolean = true, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick, modifier.heightIn(min = 48.dp), enabled, RoundedCornerShape(16.dp),
        ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    ) { ButtonContent(text, icon, if (enabled) scheme.onPrimaryContainer else scheme.onSurface.copy(alpha = .38f)) }
}

@Composable
private fun ButtonContent(text: String, @DrawableRes icon: Int?, tint: Color) {
    if (icon != null) {
        Ico(icon, size = 20.dp, tint = tint)
        Spacer(Modifier.size(8.dp))
    }
    Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 2, textAlign = TextAlign.Center)
}

/** Botón solo icono, área táctil de 48 dp. */
@Composable
fun IconAction(@DrawableRes icon: Int, description: String, modifier: Modifier = Modifier,
               enabled: Boolean = true, filled: Boolean = false,
               tint: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier.size(48.dp).clip(RoundedCornerShape(15.dp))
            .background(if (filled) scheme.surfaceContainerHigh else Color.Transparent)
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Ico(icon, tint = if (enabled) tint else tint.copy(alpha = .35f)) }
}

/** Botón circular grande para la acción principal: iniciar, pausar, grabar. */
@Composable
fun RoundAction(@DrawableRes icon: Int, description: String, modifier: Modifier = Modifier, size: Dp = 84.dp,
                primary: Boolean = true, enabled: Boolean = true, color: Color = MaterialTheme.colorScheme.primary,
                onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .93f else 1f, label = "pulso")
    val base = when {
        !enabled -> scheme.surfaceContainerHigh
        primary -> color
        else -> scheme.surfaceContainerHigh
    }
    Box(
        modifier.scale(scale).size(size).clip(CircleShape).background(base)
            .clickable(source, null, enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Ico(icon, size = size * .42f, tint = when {
            !enabled -> scheme.onSurface.copy(alpha = .3f)
            primary -> scheme.onPrimary
            else -> scheme.onSurface
        })
    }
}

/** Selector horizontal de opciones; reemplaza las filas de chips. */
@Composable
fun <T> Picker(options: List<T>, selected: T, modifier: Modifier = Modifier, centered: Boolean = false,
               label: (T) -> String, icon: ((T) -> Int)? = null, onSelect: (T) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        if (centered) Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally) else Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val on = option == selected
            Row(
                Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(15.dp))
                    .background(if (on) scheme.primary else scheme.surfaceContainerHigh)
                    .selectable(on, role = Role.RadioButton) { onSelect(option) }
                    .padding(horizontal = 15.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                val ink = if (on) scheme.onPrimary else scheme.onSurface
                icon?.let { Ico(it(option), size = 18.dp, tint = ink) }
                Text(label(option), color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text, suffix: String = "", placeholder: String = "",
    singleLine: Boolean = true, minLines: Int = 1, maxLines: Int = if (singleLine) 1 else 8, enabled: Boolean = true,
    secret: Boolean = false, error: Boolean = false, leading: Int? = null, trailing: @Composable (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    TextField(
        value, onChange, modifier.fillMaxWidth(), enabled = enabled,
        label = { Text(label) },
        placeholder = if (placeholder.isEmpty()) null else ({ Text(placeholder) }),
        leadingIcon = leading?.let { { Ico(it, tint = scheme.onSurfaceVariant) } },
        trailingIcon = trailing,
        suffix = if (suffix.isEmpty()) null else ({ Text(suffix, color = scheme.onSurfaceVariant) }),
        isError = error, singleLine = singleLine, minLines = minLines, maxLines = maxLines,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(18.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = scheme.surfaceContainerHigh, unfocusedContainerColor = scheme.surfaceContainerHigh,
            disabledContainerColor = scheme.surfaceContainerHigh, errorContainerColor = scheme.errorContainer,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
        ),
    )
}

/** Nota corta al pie. Se usa solo cuando el dato cambia cómo se interpreta la herramienta. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier, warning: Boolean = false) {
    val color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Ico(if (warning) Ph.warning else Ph.info, size = 18.dp, tint = color)
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

/** Dato en una celda: etiqueta arriba, valor abajo. */
@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null) {
    Surface(modifier, RoundedCornerShape(18.dp), MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(14.dp), Arrangement.spacedBy(4.dp)) {
            icon?.let { Ico(it, size = 20.dp, tint = MaterialTheme.colorScheme.primary) }
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Fila de celdas iguales. */
@Composable
fun StatGrid(items: List<Triple<Int, String, String>>, columns: Int = 2) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                row.forEach { (icon, label, value) -> Stat(label, value, Modifier.weight(1f), icon) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun SwitchRow(text: String, checked: Boolean, modifier: Modifier = Modifier, detail: String = "",
              @DrawableRes icon: Int? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        icon?.let { Ico(it, tint = MaterialTheme.colorScheme.primary) }
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange, Modifier.semantics { contentDescription = text }, enabled = enabled)
    }
}

/** Anillo de progreso con contenido al centro. */
@Composable
fun Ring(progress: Float, modifier: Modifier = Modifier, stroke: Dp = 14.dp,
         color: Color = MaterialTheme.colorScheme.primary, content: @Composable BoxScope.() -> Unit) {
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val w = stroke.toPx()
            val side = size.minDimension - w
            val corner = Offset((size.width - side) / 2, (size.height - side) / 2)
            drawArc(track, 0f, 360f, false, corner, Size(side, side), style = Stroke(w))
            val sweep = progress.coerceIn(0f, 1f) * 360f
            if (sweep > 0f) drawArc(color, -90f, sweep, false, corner, Size(side, side),
                style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }
}

/** Medidor semicircular con marcas, para sensores. */
@Composable
fun Gauge(progress: Float, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary,
          content: @Composable BoxScope.() -> Unit) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val value by animateFloatAsState(progress.coerceIn(0f, 1f), label = "medidor")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val radius = size.minDimension / 2 - 6.dp.toPx()
            val marks = 48
            for (i in 0..marks) {
                val at = i / marks.toFloat()
                val angle = Math.toRadians((135 + 270 * at).toDouble())
                val direction = Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat())
                val on = at <= value && value > 0f
                drawLine(if (on) color else track, center + direction * (radius - 20.dp.toPx()),
                    center + direction * radius, 4.dp.toPx(), StrokeCap.Round)
            }
        }
        content()
    }
}

@Composable
fun EmptyState(@DrawableRes icon: Int, title: String, detail: String = "", modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 20.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Ico(icon, size = 56.dp, tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** Explica para qué se pide un permiso, antes de pedirlo. */
@Composable
fun PermissionCard(@DrawableRes icon: Int, why: String, button: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Panel(modifier, padding = 22.dp, spacing = 14.dp) {
        Ico(icon, Modifier.align(Alignment.CenterHorizontally), 52.dp, MaterialTheme.colorScheme.primary)
        Text(why, Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        MainButton(button, Modifier.fillMaxWidth(), onClick = onClick)
    }
}

enum class KeyKind { NUMBER, FUNCTION, OPERATOR, EQUALS, CLEAR }

/** Tecla de calculadora. */
@Composable
fun KeyCap(label: String, kind: KeyKind, modifier: Modifier = Modifier, textSize: TextUnit = 24.sp,
           @DrawableRes icon: Int? = null, description: String = label, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val (back, ink) = when (kind) {
        KeyKind.NUMBER -> scheme.surfaceContainer to scheme.onSurface
        KeyKind.FUNCTION -> scheme.surfaceContainerHigh to scheme.onSurfaceVariant
        KeyKind.OPERATOR -> scheme.primaryContainer to scheme.onPrimaryContainer
        KeyKind.EQUALS -> scheme.primary to scheme.onPrimary
        KeyKind.CLEAR -> scheme.errorContainer to scheme.onErrorContainer
    }
    Box(
        modifier.clip(RoundedCornerShape(if (pressed) 26.dp else 18.dp))
            .background(if (pressed) lerp(back, ink, .14f) else back)
            .clickable(source, null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Ico(icon, tint = ink)
        else Text(label, color = ink, fontSize = textSize, style = MaterialTheme.typography.titleLarge, maxLines = 1)
    }
}

/** Mantiene la pantalla encendida mientras la condición sea verdadera. */
@Composable
fun KeepScreenOn(enabled: Boolean = true) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        view.keepScreenOn = enabled
        onDispose { view.keepScreenOn = false }
    }
}
