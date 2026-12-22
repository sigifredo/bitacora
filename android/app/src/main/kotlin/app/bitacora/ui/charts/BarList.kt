package app.bitacora.ui.charts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.bitacora.data.formatMoney
import kotlin.math.roundToInt

class BarItem(val key: Int, val name: String, val value: Long, val children: List<BarItem> = emptyList())

/** Barras horizontales de mayor a menor, en una sola tonalidad; las que tienen subcategorías se despliegan al tocar. */
@Composable
fun BarList(items: List<BarItem>, color: Color, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(listOf<Int>()) }
    val max = (items.maxOfOrNull { it.value } ?: 0L).coerceAtLeast(1L)
    val total = items.sumOf { it.value }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            val expandable = item.children.isNotEmpty()
            val expanded = item.key in open
            val share = if (total != 0L) " · ${(item.value * 100.0 / total).roundToInt()} %" else ""
            Bar(
                item.name + if (!expandable) "" else if (expanded) " ▾" else " ▸", formatMoney(item.value) + share, item.value, max, color,
                if (expandable) Modifier.clickable { open = if (expanded) open - item.key else open + item.key } else Modifier,
            )
            if (expanded) {
                item.children.forEach { Bar(it.name, formatMoney(it.value), it.value, max, color.copy(alpha = 0.7f), Modifier.padding(start = 16.dp)) }
            }
        }
    }
}

@Composable
private fun Bar(name: String, amount: String, value: Long, max: Long, color: Color, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(amount, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"))
        }
        val fraction = (value.toFloat() / max).coerceIn(0.01f, 1f)
        Box(Modifier.fillMaxWidth(fraction).height(10.dp).background(color, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)))
    }
}
