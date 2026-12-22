package app.bitacora.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.bitacora.data.formatMoney
import app.bitacora.ui.theme.BitacoraTheme

class Series(val name: String, val color: Color)

/** Columnas agrupadas por mes; `values[i]` trae un importe en centavos por serie. Al tocar un grupo se ven sus cifras. */
@Composable
fun ColumnChart(labels: List<String>, series: List<Series>, values: List<List<Long>>, description: String, modifier: Modifier = Modifier) {
    val c = BitacoraTheme.colors
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = c.muted, letterSpacing = MaterialTheme.typography.bodySmall.letterSpacing)
    var active by remember(labels) { mutableStateOf<Int?>(null) }
    val spoken = description + ". " + labels.indices.joinToString("; ") { i ->
        "${labels[i]}: " + series.indices.joinToString(", ") { k -> "${series[k].name} ${formatMoney(values[i][k])}" }
    }
    Column(modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { series.forEach { Legend(it.name, it.color) } }
        Box(Modifier.fillMaxWidth()) {
            Canvas(
                Modifier.fillMaxWidth().height(200.dp).semantics { contentDescription = spoken }.pointerInput(labels) {
                    detectTapGestures { tap ->
                        val left = 48.dp.toPx()
                        val index = ((tap.x - left) / ((size.width - left) / labels.size)).toInt()
                        active = index.takeIf { tap.x >= left && it in labels.indices && it != active }
                    }
                },
            ) {
                val left = 48.dp.toPx()
                val top = 8.dp.toPx()
                val plot = size.height - top - 24.dp.toPx()
                val scale = niceScale(0.0, (values.flatten().maxOrNull() ?: 0L).coerceAtLeast(0L).toDouble())
                fun y(v: Double) = (top + plot - (v - scale.min) / (scale.max - scale.min) * plot).toFloat()
                scale.ticks.forEach { tick ->
                    drawLine(if (tick == 0.0) c.lineStrong else c.line, Offset(left, y(tick)), Offset(size.width, y(tick)), 1.dp.toPx())
                    val text = measurer.measure(axisLabel(tick), style)
                    drawText(text, topLeft = Offset((left - 8.dp.toPx() - text.size.width).coerceAtLeast(0f), y(tick) - text.size.height / 2))
                }
                val slot = (size.width - left) / labels.size.coerceAtLeast(1)
                val gap = 2.dp.toPx()
                val bar = minOf(24.dp.toPx(), (slot * 0.7f - gap * (series.size - 1)) / series.size)
                val group = bar * series.size + gap * (series.size - 1)
                // Con muchos meses solo se rotulan algunos, para que no se monten.
                val every = ((measurer.measure("sep 00", style).size.width + gap * 2) / slot).toInt() + 1
                labels.forEachIndexed { i, label ->
                    val x = left + i * slot
                    if (active == i) drawRect(c.text.copy(alpha = 0.05f), Offset(x, top), Size(slot, plot))
                    values[i].forEachIndexed { k, v ->
                        val height = y(0.0) - y(v.toDouble())
                        if (height > 0f) {
                            val from = x + (slot - group) / 2 + k * (bar + gap)
                            val radius = CornerRadius(minOf(4.dp.toPx(), bar / 2, height))
                            val path = Path().apply {
                                addRoundRect(RoundRect(Rect(Offset(from, y(v.toDouble())), Size(bar, height)), topLeft = radius, topRight = radius))
                            }
                            drawPath(path, series[k].color)
                        }
                    }
                    if (i % every == 0) {
                        val text = measurer.measure(label, style)
                        drawText(text, topLeft = Offset(x + (slot - text.size.width) / 2, size.height - text.size.height))
                    }
                }
            }
            active?.let { i ->
                Readout(
                    labels[i],
                    series.mapIndexed { k, s -> Triple(s.color, formatMoney(values[i][k]), s.name) },
                    // En el lado contrario al grupo tocado, para no taparlo.
                    Modifier.align(if (i < labels.size / 2) Alignment.TopEnd else Alignment.TopStart),
                )
            }
        }
    }
}
