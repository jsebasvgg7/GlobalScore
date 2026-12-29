package me.globalscore.game.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val LocalCareerDockIndicator = staticCompositionLocalOf<Animatable<Float, AnimationVector1D>?> { null }

@Composable
internal fun Modifier.kopaPressFeedback(interactions: InteractionSource): Modifier {
    val pressed = interactions.collectIsPressedAsState()
    val compression = animateFloatAsState(
        targetValue = if (pressed.value) .972f else 1f,
        animationSpec = tween(if (pressed.value) 100 else 140),
        label = "Pulsación KOPA"
    )
    return drawWithContent {
        scale(compression.value) { this@drawWithContent.drawContent() }
    }
}

@Composable
internal fun KopaReveal(rise: Dp = 0.dp, content: @Composable () -> Unit) {
    val visibility = remember { MutableTransitionState(false).apply { targetState = true } }
    val offset = with(LocalDensity.current) { rise.roundToPx() }
    AnimatedVisibility(
        visibleState = visibility,
        enter = fadeIn(tween(190)) + slideInVertically(tween(200)) { offset }
    ) {
        content()
    }
}
