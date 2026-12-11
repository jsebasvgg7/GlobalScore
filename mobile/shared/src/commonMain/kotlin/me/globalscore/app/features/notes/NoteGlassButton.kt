package me.globalscore.app.features.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.globalscore.app.LocalDarkTheme

@Composable
internal fun NoteGlassButton(
    label: String, tint: Color, enabled: Boolean = true, selected: Boolean = false,
    onClick: () -> Unit, compact: Boolean = false, content: @Composable () -> Unit,
) {
    val dark = LocalDarkTheme.current
    val base = if (dark) Color(0xFF302B40) else Color(0xFFEEEAF4)
    val edge = Brush.linearGradient(
        if (selected) listOf(tint.copy(alpha = 0.75f), tint.copy(alpha = 0.35f))
        else listOf(Color.White.copy(alpha = if (dark) 0.4f else 0.95f), tint.copy(alpha = 0.18f)),
    )
    Box(
        Modifier.size(if (compact) 48.dp else 56.dp).semantics { contentDescription = label }.clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(if (compact) 44.dp else 52.dp).shadow(3.dp, CircleShape).clip(CircleShape)
                .background(base).border(BorderStroke(if (selected) 1.5.dp else 1.dp, edge), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.matchParentSize()) {
                drawCircle(Brush.verticalGradient(listOf(
                    Color.White.copy(alpha = if (dark) 0.17f else 0.85f),
                    Color.White.copy(alpha = if (dark) 0.025f else 0.12f),
                    tint.copy(alpha = if (dark) 0.035f else 0.045f),
                )))
                val inset = 3.dp.toPx()
                drawArc(
                    Color.White.copy(alpha = if (dark) 0.3f else 0.9f), 210f, 110f, false,
                    Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2),
                    style = Stroke(0.8.dp.toPx()),
                )
            }
            content()
        }
    }
}
