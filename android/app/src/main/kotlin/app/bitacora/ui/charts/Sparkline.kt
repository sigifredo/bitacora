package app.bitacora.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.bitacora.ui.theme.BitacoraTheme

/** Tendencia mínima de una serie; la última cifra lleva el punto, con un anillo del color de la superficie. */
@Composable
fun Sparkline(values: List<Long>, color: Color, description: String, modifier: Modifier = Modifier) {
    val panel = BitacoraTheme.colors.panel
    Canvas(modifier.width(240.dp).height(36.dp).semantics { contentDescription = description }) {
        if (values.size < 2) return@Canvas
        val pad = 6.dp.toPx()
        val low = values.min()
        val span = (values.max() - low).coerceAtLeast(1L).toFloat()
        val points = values.mapIndexed { i, v ->
            Offset(pad + i * (size.width - 2 * pad) / (values.size - 1), pad + (size.height - 2 * pad) * (1 - (v - low) / span))
        }
        val path = Path().apply {
            points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
        }
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(panel, 6.dp.toPx(), points.last())
        drawCircle(color, 4.dp.toPx(), points.last())
    }
}
