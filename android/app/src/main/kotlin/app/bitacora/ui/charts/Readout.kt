package app.bitacora.ui.charts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.bitacora.ui.MutedText
import app.bitacora.ui.theme.BitacoraTheme

/** Marca de color de una serie junto a su nombre. */
@Composable
fun Legend(name: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).background(color, MaterialTheme.shapes.extraSmall))
        MutedText(name)
    }
}

/** Tooltip del punto tocado: el valor en negrita y la serie en `muted`. */
@Composable
fun Readout(title: String, lines: List<Triple<Color, String, String>>, modifier: Modifier = Modifier) {
    Surface(
        modifier, shape = MaterialTheme.shapes.small, color = BitacoraTheme.colors.panel,
        border = BorderStroke(1.dp, BitacoraTheme.colors.line), shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            MutedText(title)
            lines.forEach { (color, value, name) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(width = 10.dp, height = 3.dp).background(color))
                    Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold)
                    MutedText(name)
                }
            }
        }
    }
}
