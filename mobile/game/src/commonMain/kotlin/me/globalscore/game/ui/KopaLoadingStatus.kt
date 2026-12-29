package me.globalscore.game.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos

@Composable
internal fun KopaLoadingStatus(label: String, modifier: Modifier = Modifier, scale: Float = 1f, dark: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val surface = if (dark) colors.surface else FlowPale
    val border = if (dark) colors.primary.copy(alpha = .35f) else FlowBorder
    val tint = if (dark) colors.primary else FlowPurple
    Row(
        modifier.background(surface, CircleShape).border(scale.dp, border, CircleShape)
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
            }
            .padding(horizontal = (12 * scale).dp, vertical = (6 * scale).dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((8 * scale).dp)
    ) {
        KopaLoadingDots(scale = scale, tint = tint)
        Text(label, color = tint, fontSize = (13 * scale).sp, lineHeight = (16 * scale).sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
    }
}

@Composable
internal fun KopaLoadingDots(modifier: Modifier = Modifier, scale: Float = 1f, tint: Color = FlowPurple) {
    val transition = rememberInfiniteTransition(label = "KOPA")
    val phase = transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "Pulso"
    )
    Canvas(modifier.size((23 * scale).dp, (12 * scale).dp)) {
        repeat(3) { index ->
            val pulse = ((1 + cos(2 * PI * (phase.value - index * .18))) / 2).toFloat()
            drawCircle(
                color = tint.copy(alpha = .45f + .55f * pulse),
                radius = ((1.6f + pulse) * scale).dp.toPx(),
                center = Offset(size.width * ((index + .5f) / 3f), center.y)
            )
        }
    }
}
