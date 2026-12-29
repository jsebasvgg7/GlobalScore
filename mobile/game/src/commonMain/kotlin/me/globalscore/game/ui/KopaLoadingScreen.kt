package me.globalscore.game.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.game.generated.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource

@Composable
fun KopaLoadingScreen(error: String?, busy: Boolean, onRetry: () -> Unit) {
    var frame by remember { mutableIntStateOf(0) }
    val frames = listOf(Res.drawable.kopa_loading_0, Res.drawable.kopa_loading_1, Res.drawable.kopa_loading_2, Res.drawable.kopa_loading_3)
    val painters = frames.map { painterResource(it) }
    LaunchedEffect(error) {
        while (error == null) {
            for (index in frames.indices) { frame = index; delay(listOf(240L, 150L, 130L, 300L)[index]) }
        }
        frame = 0
    }
    KopaFlowFrame { scale ->
        Image(painters[frame], "Kiryx iniciando tu temporada", Modifier.offset((85 * scale).dp, (330 * scale).dp).size((234 * scale).dp, (175 * scale).dp))
        Text(if (error == null) "Iniciando tu temporada…" else "No se pudo iniciar la temporada", Modifier.offset((25 * scale).dp, (527 * scale).dp).width((352 * scale).dp), color = FlowMuted, fontSize = (18 * scale).sp, lineHeight = (23 * scale).sp, textAlign = TextAlign.Center)
        if (error != null) Column(Modifier.offset((28 * scale).dp, (567 * scale).dp).width((346 * scale).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(error, color = FlowPurple, fontSize = (14 * scale).sp, lineHeight = (19 * scale).sp, textAlign = TextAlign.Center)
            TextButton(onRetry, enabled = !busy) { Text("Reintentar", color = FlowPurple, fontSize = (18 * scale).sp, fontWeight = FontWeight.Bold) }
        }
    }
}
