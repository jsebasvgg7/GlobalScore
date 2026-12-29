package me.globalscore.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun KopaRatingBadge(
    rating: Int,
    modifier: Modifier = Modifier,
    scale: Float = 1f,
    diameter: Int = 23
) {
    val labelSize = if (rating >= 100) 9f else 10f
    val ring = scale.dp
    val textSize = (diameter / 23f * scale * labelSize).sp
    Box(
        modifier.size((diameter * scale).dp)
            .border(ring, FlowPurple, CircleShape).padding(ring)
            .background(Color.White, CircleShape).padding(ring)
            .background(FlowPurple.copy(alpha = .75f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            rating.toString(), color = Color.White, fontWeight = FontWeight.Bold,
            fontSize = textSize, lineHeight = textSize, maxLines = 1, softWrap = false,
            style = LocalTextStyle.current.copy(platformStyle = compactPlatformText)
        )
    }
}

@Composable
internal fun PlayerRating(
    rating: Int,
    scale: Float,
    modifier: Modifier,
    energy: Int,
    badgeSize: Int = 20,
    textScale: Float = 1f
) {
    Box(
        modifier.size(((badgeSize + 2) * scale).dp).background(FlowPurple, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.matchParentSize().semantics { contentDescription = "Energía $energy %" }) {
            val stroke = Stroke((1.8f * scale).dp.toPx())
            val diameter = (size.minDimension - stroke.width).coerceAtLeast(0f)
            drawCircle(FlowMuted, radius = diameter / 2f, style = stroke)
            if (energy < 100) {
                drawArc(
                    color = FlowPale, startAngle = -90f, sweepAngle = 360f * (100 - energy) / 100f,
                    useCenter = false, topLeft = center - Offset(diameter / 2f, diameter / 2f),
                    size = Size(diameter, diameter), style = stroke
                )
            }
        }
        Text(
            rating.toString(), Modifier.fillMaxWidth(), color = Color.White, fontSize = (12 * scale * textScale).sp,
            lineHeight = (15 * scale * textScale).sp, textAlign = TextAlign.Center, maxLines = 1
        )
    }
}
