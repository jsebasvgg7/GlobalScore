package me.globalscore.game.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.game.generated.resources.*
import me.globalscore.game.data.KopaLeague
import org.jetbrains.compose.resources.painterResource

@Composable
fun KopaRegionScreen(leagues: List<KopaLeague>?, selectedId: String?, titleFont: FontFamily, onSelect: (String) -> Unit, onContinue: () -> Unit, onBack: () -> Unit, onHome: () -> Unit, catalogError: String? = null, onRetry: () -> Unit = {}) {
    KopaFlowFrame { scale ->
        FlowProcessActions(scale, onBack, onHome)
        Text("ELIGE", Modifier.offset(y = (133 * scale).dp).fillMaxWidth(), fontFamily = titleFont, fontSize = (80 * scale).sp, lineHeight = (88 * scale).sp, fontWeight = FontWeight.ExtraBold, color = FlowPurple, textAlign = TextAlign.Center)
        Text("Tu región, aquí comienza tu historia", Modifier.offset(y = (220 * scale).dp).fillMaxWidth(), fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp, fontWeight = FontWeight.Bold, color = FlowMuted, textAlign = TextAlign.Center)
        if (leagues == null) {
            Column(
                Modifier.offset(y = (310 * scale).dp).fillMaxWidth().height((290 * scale).dp).padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (catalogError == null) KopaLoadingStatus("Cargando ligas…")
                else {
                    Text(catalogError, color = FlowPurple, textAlign = TextAlign.Center)
                    OutlinedButton(onRetry, shape = CircleShape) { Text("Reintentar") }
                }
            }
            return@KopaFlowFrame
        }
        val positions = listOf(listOf(20f,326f,144f,119f), listOf(152f,310f,114f,139f), listOf(268f,319f,112f,132f), listOf(217f,449f,146f,145f), listOf(43f,448f,175f,159f))
        val images = listOf(Res.drawable.kopa_map_spain, Res.drawable.kopa_map_anglo, Res.drawable.kopa_map_germa, Res.drawable.kopa_map_calcio, Res.drawable.kopa_map_jogo)
        leagues.forEachIndexed { index, league ->
            val selected = league.id == selectedId
            val p = positions[index]
            Box(Modifier.offset((p[0] * scale).dp, (p[1] * scale).dp).size((p[2] * scale).dp, (p[3] * scale).dp).semantics { contentDescription = league.name }.selectable(selected, role = Role.RadioButton, onClick = { onSelect(league.id) }), contentAlignment = Alignment.Center) {
                Image(painterResource(images[index]), null, Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(if (selected) FlowPurple else Color(0xFFDECEFF)))
                Column(Modifier.offset(y = ((if (index == 1) 17 else if (index == 3) -17 else -3) * scale).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (selected) Box(Modifier.size((14 * scale).dp).border((2 * scale).dp, Color.White, CircleShape).background(Color.White.copy(alpha = .2f), CircleShape))
                    else Text(league.name.replace(" League", "\nLeague"), color = FlowPurple, fontSize = (18 * scale).sp, lineHeight = (19 * scale).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
        }
        Button(onContinue, enabled = selectedId != null, modifier = Modifier.offset((101 * scale).dp, (664 * scale).dp).size((200 * scale).dp, (46 * scale).dp), shape = CircleShape, contentPadding = PaddingValues(0.dp), colors = ButtonDefaults.buttonColors(containerColor = FlowPurple, contentColor = Color.White)) {
            Text("Continuar", fontSize = (23 * scale).sp, lineHeight = (27 * scale).sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.offset(y = (731 * scale).dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Región seleccionada", color = FlowMuted, fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp, fontWeight = FontWeight.Bold)
            Text(leagues.firstOrNull { it.id == selectedId }?.name ?: "Elige una región", color = FlowPurple, fontSize = (15 * scale).sp, lineHeight = (22 * scale).sp, fontWeight = FontWeight.Bold)
        }

    }
}
