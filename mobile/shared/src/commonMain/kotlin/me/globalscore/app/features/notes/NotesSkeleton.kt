package me.globalscore.app.features.notes

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.globalscore.app.ui.SkeletonBlock

@Composable
internal fun NotesSkeleton(grid: Boolean, bottomPadding: Dp) {
    val transition = rememberInfiniteTransition(label = "Carga de notas")
    val opacity by transition.animateFloat(
        initialValue = 0.4f, targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "Pulso de tarjetas",
    )
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (grid) 2 else 1),
        modifier = Modifier.fillMaxSize().alpha(opacity).clearAndSetSemantics { contentDescription = "Cargando notas" },
        contentPadding = PaddingValues(top = 20.dp, bottom = bottomPadding + 100.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        userScrollEnabled = false,
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { SkeletonBlock(Modifier.width(90.dp).height(20.dp)) }
        item(span = { GridItemSpan(maxLineSpan) }) {
            SkeletonBlock(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp).height(190.dp), RoundedCornerShape(12.dp))
        }
        item(span = { GridItemSpan(maxLineSpan) }) { SkeletonBlock(Modifier.width(150.dp).padding(top = 12.dp).height(20.dp)) }
        items(6) { SkeletonBlock(Modifier.fillMaxWidth().height(132.dp), RoundedCornerShape(10.dp)) }
    }
}
