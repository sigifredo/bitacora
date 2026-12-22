package app.bitacora.ui.charts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.bitacora.ui.MutedText
import app.bitacora.ui.Panel

/** Filas de la vista de tabla; la primera columna es el nombre y las demás, cifras. */
class ChartTable(val headers: List<String>, val rows: List<List<String>>)

/** Tarjeta del tablero y de los reportes; con `table`, ningún dato depende solo del color o del tooltip. */
@Composable
fun ChartCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    table: ChartTable? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var asTable by rememberSaveable(title) { mutableStateOf(false) }
    Panel(modifier) {
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            subtitle?.takeIf { it.isNotEmpty() }?.let { MutedText(it) }
        }
        if (asTable && table != null) TableView(table) else content()
        if (table != null) TextButton({ asTable = !asTable }) { Text(if (asTable) "Ver gráfico" else "Ver como tabla") }
    }
}

@Composable
private fun TableView(table: ChartTable) {
    Column(Modifier.fillMaxWidth()) {
        TableRow(table.headers, header = true)
        table.rows.forEach {
            HorizontalDivider()
            TableRow(it, header = false)
        }
    }
}

@Composable
private fun TableRow(cells: List<String>, header: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        cells.forEachIndexed { i, cell ->
            Text(
                cell, Modifier.weight(if (i == 0) 1.2f else 1f),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = if (header) FontWeight.SemiBold else null,
                textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
            )
        }
    }
}
