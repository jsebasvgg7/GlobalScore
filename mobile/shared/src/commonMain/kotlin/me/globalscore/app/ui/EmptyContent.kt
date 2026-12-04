package me.globalscore.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun EmptyContent(message: String, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val contentHeight = if (constraints.hasBoundedHeight) maxHeight else LocalEmptyContentHeight.current
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = contentHeight).padding(horizontal = 16.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Canvas(Modifier.size(width = 96.dp, height = 72.dp)) {
                val line = 1.5.dp.toPx()
                val markings = primary.copy(alpha = 0.55f)
                drawRect(primary.copy(alpha = 0.05f))
                drawRect(
                    markings, Offset(line, line),
                    Size(size.width - line * 2, size.height - line * 2),
                    style = Stroke(line),
                )
                drawLine(markings, Offset(center.x, line), Offset(center.x, size.height - line), line)
                drawCircle(markings, size.height * 0.16f, style = Stroke(line))
                val areaWidth = size.width * 0.16f
                val areaHeight = size.height * 0.46f
                val areaTop = center.y - areaHeight / 2
                drawRect(markings, Offset(line, areaTop), Size(areaWidth, areaHeight), style = Stroke(line))
                drawRect(
                    markings, Offset(size.width - line - areaWidth, areaTop),
                    Size(areaWidth, areaHeight), style = Stroke(line),
                )
            }
            Text(
                message,
                color = primary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

internal val LocalEmptyContentMessage = staticCompositionLocalOf { "No hay datos disponibles" }

internal val LocalEmptyContentHeight = staticCompositionLocalOf { 300.dp }
