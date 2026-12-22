package app.bitacora.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.bitacora.data.formatPlain
import app.bitacora.data.parseMoney
import app.bitacora.ui.theme.BitacoraTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Selector desplegable: `options` son pares de valor y texto. */
@Composable
fun <T> SelectField(
    label: String,
    selected: T,
    options: List<Pair<T, String>>,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    onPick: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton({ open = true }, Modifier.fillMaxWidth(), enabled = enabled) {
            val current = options.firstOrNull { it.first == selected }?.second ?: "Elegir…"
            Text("$label: $current", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(open, { open = false }, Modifier.heightIn(max = 360.dp)) {
            options.forEach { (value, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { open = false; onPick(value) }) }
        }
    }
}

/** Opciones excluyentes a la vista (tipo de movimiento, periodo); las de `disabled` no se pueden elegir. */
@Composable
fun <T> ChoiceChips(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, disabled: (T) -> Boolean = { false }, onPick: (T) -> Unit) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, name) ->
            FilterChip(value == selected, { onPick(value) }, { Text(name) }, enabled = !disabled(value))
        }
    }
}

/** Fecha `YYYY-MM-DD` elegida en un calendario; vacía si no hay. Con `clearable` se puede quitar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), clearable: Boolean = false, onChange: (String) -> Unit) {
    var pick by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton({ pick = true }, Modifier.weight(1f)) {
            Text(if (value.isEmpty()) "$label: sin fecha" else "$label: $value", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (clearable && value.isNotEmpty()) IconButton({ onChange("") }) { Icon(Icons.Default.Close, "Quitar fecha") }
    }
    if (pick) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = runCatching { LocalDate.parse(value).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull(),
        )
        DatePickerDialog(
            onDismissRequest = { pick = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                    pick = false
                }) { Text("Elegir") }
            },
            dismissButton = { TextButton({ pick = false }) { Text("Cancelar") } },
        ) { DatePicker(state) }
    }
}

/**
 * Importe en formato es-CO; `text` es lo escrito y se convierte a centavos con `parseMoney`. Con `signed`, un botón cambia
 * el signo porque el teclado numérico no siempre trae el guion.
 */
@Composable
fun MoneyField(label: String, text: String, modifier: Modifier = Modifier.fillMaxWidth(), signed: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        text, onChange,
        modifier.onFocusChanged { focus -> if (!focus.isFocused) parseMoney(text)?.let { formatPlain(it) }?.takeIf { it != text }?.let(onChange) },
        label = { Text(label) },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        isError = text.isNotBlank() && parseMoney(text) == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        trailingIcon = if (!signed) null else {
            {
                TextButton(
                    { onChange(if (text.startsWith("-")) text.drop(1) else "-$text") },
                    Modifier.semantics { contentDescription = "Cambiar el signo" },
                ) { Text("±") }
            }
        },
    )
}

/** Campo de texto de una línea con un máximo de caracteres, el mismo que valida el servidor. */
@Composable
fun TextInput(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    max: Int = 160,
    keyboard: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value, { onChange(it.take(max)) }, modifier, label = { Text(label) }, singleLine = true, shape = MaterialTheme.shapes.small,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
    )
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

/** Muestras para el color de cuentas, categorías y metas; el valor propio de la fila se conserva aunque no sea una de ellas. */
private val Swatches = listOf("#64748b", "#8a7e68", "#c95d6f", "#c2371b", "#a9751b", "#578d45", "#2f8f8a", "#3f78a8", "#6a5aa8", "#ad68a2")

@Composable
fun ColorField(value: String, onChange: (String) -> Unit) {
    val colors = if (Swatches.any { it.equals(value, ignoreCase = true) }) Swatches else listOf(value) + Swatches
    Column {
        MutedText("Color")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            colors.forEach { hex ->
                val on = hex.equals(value, ignoreCase = true)
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .selectable(on, role = Role.RadioButton) { onChange(hex) }
                        .semantics { contentDescription = "Color $hex" },
                    Alignment.Center,
                ) {
                    val ring = if (on) BorderStroke(2.dp, BitacoraTheme.colors.text) else BorderStroke(1.dp, BitacoraTheme.colors.line)
                    Box(Modifier.size(28.dp).background(parseColor(hex), CircleShape).border(ring, CircleShape))
                }
            }
        }
    }
}
