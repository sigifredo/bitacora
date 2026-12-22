package app.bitacora.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.bitacora.data.STATUSES
import app.bitacora.data.formatMoney
import app.bitacora.ui.theme.BitacoraTheme

/** Etiqueta de estado del proyecto, igual que `.badge.st-*`; «Activo» no lleva etiqueta. */
@Composable
fun StatusBadge(status: String, modifier: Modifier = Modifier) {
    if (status == "active") return
    val c = BitacoraTheme.colors
    val (container, content, border) = when (status) {
        "paused" -> Triple(Color.Transparent, c.muted, BorderStroke(1.dp, c.lineStrong))
        "completed" -> Triple(c.accent, c.onAccent, null)
        else -> Triple(c.line, c.muted, null)
    }
    Surface(modifier, shape = MaterialTheme.shapes.extraLarge, color = container, contentColor = content, border = border) {
        Text(
            STATUSES[status] ?: status,
            Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
            fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Iniciales del responsable: `text` sobre `bg`, como `.avatar` del tablero web. */
@Composable
fun Avatar(username: String, modifier: Modifier = Modifier) {
    val c = BitacoraTheme.colors
    Box(modifier.size(22.dp).background(c.text, CircleShape), Alignment.Center) {
        Text(username.take(2).uppercase(), color = c.bg, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Estado vacío: una oración en `muted`, sin ilustraciones. */
@Composable
fun EmptyState(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
        Text(text, color = BitacoraTheme.colors.muted, textAlign = TextAlign.Center)
    }
}

/** Color y peso de una fecha límite: las vencidas van en `danger` con peso 600. */
@Composable
fun dueColor(overdue: Boolean): Color = if (overdue) BitacoraTheme.colors.danger else BitacoraTheme.colors.muted

fun parseColor(hex: String): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (_: IllegalArgumentException) {
    Color.Gray
}

/** Punto del color de una fase, cuenta o categoría. */
@Composable
fun Dot(hex: String, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).background(parseColor(hex), CircleShape))
}

/** Barra de avance de `value` sobre `max`; si lo supera se llena y pasa a `danger`. */
@Composable
fun ProgressBar(value: Long, max: Long, description: String, modifier: Modifier = Modifier) {
    val c = BitacoraTheme.colors
    val fraction = if (max > 0) (value.toFloat() / max).coerceIn(0f, 1f) else if (value > 0) 1f else 0f
    LinearProgressIndicator(
        progress = { fraction },
        modifier = modifier.fillMaxWidth().height(6.dp).clip(CircleShape).semantics { contentDescription = description },
        color = if (max > 0 && value > max) c.danger else c.accent,
        trackColor = c.line,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

/** Importe con cifras tabulares. */
@Composable
fun AmountText(
    cents: Long,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    text: String = formatMoney(cents),
) {
    Text(text, modifier, color = color, style = style.copy(fontFeatureSettings = "tnum"), textAlign = TextAlign.End, maxLines = 1)
}

/** Cifra destacada en una línea: se reduce lo necesario para caber, porque un importe no se puede recortar. */
@Composable
fun BigFigure(text: String, color: Color, style: TextStyle, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val figure = style.copy(fontFeatureSettings = "tnum")
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val measured = measurer.measure(text, figure, softWrap = false, maxLines = 1).size.width
        val scale = if (measured > constraints.maxWidth) constraints.maxWidth * 0.98f / measured else 1f
        Text(
            text, color = color, maxLines = 1, softWrap = false,
            style = figure.copy(fontSize = figure.fontSize * scale, lineHeight = figure.lineHeight * scale),
        )
    }
}

/** Línea con un nombre a la izquierda y un valor a la derecha. */
@Composable
fun LabelRow(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Color.Unspecified) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = BitacoraTheme.colors.muted)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = valueColor, textAlign = TextAlign.End)
    }
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = BitacoraTheme.colors.muted)
}

@Composable
fun ErrorText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = BitacoraTheme.colors.danger)
}

/** Título de sección dentro de una lista, con un texto opcional a la derecha. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        trailing?.let { Text(it, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")) }
    }
}

/** Tarjeta plana con borde, el único recurso de profundidad del sistema. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = BitacoraTheme.colors.panel),
        border = BorderStroke(1.dp, BitacoraTheme.colors.line),
        elevation = CardDefaults.cardElevation(0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** Confirmación de un borrado: el botón relleno en `danger` lleva el texto de la acción. */
@Composable
fun ConfirmDialog(title: String, text: String, onDismiss: () -> Unit, confirmLabel: String = "Eliminar", onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            Button(
                { onDismiss(); onConfirm() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

/** Pantalla con barra superior y flecha de volver. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") } },
                actions = actions,
            )
        },
        floatingActionButton = floatingActionButton,
    ) { pad -> Box(Modifier.padding(pad).fillMaxSize()) { content() } }
}

/** Formulario a pantalla completa, con «Guardar» en la barra superior. */
@Composable
fun FormScaffold(title: String, onBack: () -> Unit, onSave: () -> Unit, saveEnabled: Boolean, content: @Composable ColumnScope.() -> Unit) {
    BackScaffold(title, onBack, actions = { TextButton(onSave, enabled = saveEnabled) { Text("Guardar") } }) {
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** `danger` para una cifra negativa, `pos` para una a favor. */
@Composable
fun amountColor(cents: Long): Color = when {
    cents < 0 -> BitacoraTheme.colors.danger
    cents > 0 -> BitacoraTheme.colors.pos
    else -> Color.Unspecified
}
