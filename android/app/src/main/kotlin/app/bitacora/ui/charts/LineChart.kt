package app.bitacora.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.bitacora.data.formatMoney
import app.bitacora.ui.theme.BitacoraTheme
import kotlin.math.roundToInt

/** Línea de una sola serie en centavos; al tocar o arrastrar en horizontal se ve el valor de cada punto. */
@Composable
fun LineChart(labels: List<String>, values: List<Long>, color: Color, name: String, description: String, modifier: Modifier = Modifier) {
    val c = BitacoraTheme.colors
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = c.muted, letterSpacing = MaterialTheme.typography.bodySmall.letterSpacing)
    val endStyle = MaterialTheme.typography.bodySmall.copy(color = c.text, fontWeight = FontWeight.SemiBold)
    var active by remember(labels) { mutableStateOf<Int?>(null) }
    val spoken = description + ". " + labels.indices.joinToString("; ") { "${labels[it]}: ${formatMoney(values[it])}" }

    fun nearest(x: Float, width: Float, left: Float, right: Float): Int {
        val step = (width - left - right) / (labels.size - 1).coerceAtLeast(1)
        return ((x - left) / step).roundToInt().coerceIn(0, labels.lastIndex)
    }

    Box(modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(200.dp).semantics { contentDescription = spoken }
                .pointerInput(labels) {
                    detectTapGestures { tap ->
                        val index = nearest(tap.x, size.width.toFloat(), 48.dp.toPx(), 16.dp.toPx())
                        active = index.takeIf { it != active }
                    }
                }
                .pointerInput(labels) {
                    detectHorizontalDragGestures { change, _ ->
                        active = nearest(change.position.x, size.width.toFloat(), 48.dp.toPx(), 16.dp.toPx())
                    }
                },
        ) {
            if (values.isEmpty()) return@Canvas
            val left = 48.dp.toPx()
            val right = 16.dp.toPx()
            val top = 20.dp.toPx()
            val plot = size.height - top - 24.dp.toPx()
            // El eje incluye el cero: el patrimonio puede cruzarlo.
            val scale = niceScale(minOf(0L, values.min()).toDouble(), maxOf(0L, values.max()).toDouble())
            fun y(v: Double) = (top + plot - (v - scale.min) / (scale.max - scale.min) * plot).toFloat()
            val step = (size.width - left - right) / (values.size - 1).coerceAtLeast(1)
            fun x(i: Int) = if (values.size == 1) (left + size.width - right) / 2 else left + i * step

            scale.ticks.forEach { tick ->
                drawLine(if (tick == 0.0) c.lineStrong else c.line, Offset(left, y(tick)), Offset(size.width - right, y(tick)), 1.dp.toPx())
                val text = measurer.measure(axisLabel(tick), style)
                drawText(text, topLeft = Offset((left - 8.dp.toPx() - text.size.width).coerceAtLeast(0f), y(tick) - text.size.height / 2))
            }
            if (values.size > 1) {
                val line = Path()
                values.forEachIndexed { i, v -> if (i == 0) line.moveTo(x(i), y(v.toDouble())) else line.lineTo(x(i), y(v.toDouble())) }
                val area = Path().apply {
                    addPath(line)
                    lineTo(x(values.lastIndex), y(0.0))
                    lineTo(x(0), y(0.0))
                    close()
                }
                drawPath(area, color.copy(alpha = 0.1f))
                drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            active?.let { drawLine(c.lineStrong, Offset(x(it), top), Offset(x(it), top + plot), 1.dp.toPx()) }
            val shown = active ?: values.lastIndex
            val point = Offset(x(shown), y(values[shown].toDouble()))
            drawCircle(c.panel, 6.dp.toPx(), point)
            drawCircle(color, 4.dp.toPx(), point)
            if (active == null) {
                val text = measurer.measure(formatMoney(values.last()), endStyle)
                drawText(text, topLeft = Offset((point.x - text.size.width).coerceAtLeast(0f), (point.y - 8.dp.toPx() - text.size.height).coerceAtLeast(0f)))
            }
            val every = ((measurer.measure("sep 00", style).size.width + 8.dp.toPx()) / step).toInt() + 1
            labels.forEachIndexed { i, label ->
                // Se cuenta desde el último para que el mes más reciente siempre tenga rótulo.
                if ((values.lastIndex - i) % every != 0) return@forEachIndexed
                val text = measurer.measure(label, style)
                drawText(text, topLeft = Offset((x(i) - text.size.width / 2).coerceIn(0f, size.width - text.size.width), size.height - text.size.height))
            }
        }
        active?.let { i ->
            Readout(labels[i], listOf(Triple(color, formatMoney(values[i]), name)), Modifier.align(if (i < labels.size / 2) Alignment.TopEnd else Alignment.TopStart))
        }
    }
}
