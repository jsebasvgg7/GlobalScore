package me.globalscore.game.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.game.generated.resources.*
import me.globalscore.game.career.MarketRules
import me.globalscore.game.data.*

@Composable
fun KopaTeamScreen(
    league: KopaLeague, catalog: KopaCatalog, selectedId: String?, titleFont: FontFamily,
    enabled: Boolean, onSelect: (String) -> Unit, onCancel: () -> Unit, onConfirm: () -> Unit,
    onRegion: () -> Unit, onExit: () -> Unit
) {
    val groups = remember(catalog, league.id) {
        catalog.teamsIn(league.id).groupBy {
            MarketRules.prestige(MarketRules.starterRating(catalog.squad(it.id, 0)))
        }.entries.sortedByDescending { it.key }
    }
    KopaFlowFrame { scale ->
        FlowProcessActions(scale, onRegion, onExit)
        Text("CLUB", Modifier.offset(y = (91 * scale).dp).fillMaxWidth(), color = FlowPurple,
            fontFamily = titleFont, fontWeight = FontWeight.ExtraBold, fontSize = (76 * scale).sp,
            lineHeight = (84 * scale).sp, textAlign = TextAlign.Center)
        Text("Selecciona tu equipo", Modifier.offset(y = (176 * scale).dp).fillMaxWidth(),
            color = FlowPurple, fontSize = (15 * scale).sp, textAlign = TextAlign.Center)
        LazyColumn(
            Modifier.offset((20 * scale).dp, (214 * scale).dp).size((362 * scale).dp, (660 * scale).dp),
            verticalArrangement = Arrangement.spacedBy((10 * scale).dp), contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            groups.forEach { (stars, teams) ->
                item("prestige-$stars") {
                    Row(
                        Modifier.fillMaxWidth().semantics { contentDescription = "$stars estrellas" },
                        horizontalArrangement = Arrangement.spacedBy((4 * scale).dp, Alignment.CenterHorizontally)
                    ) {
                        repeat(5) { index -> KopaStar((19 * scale).dp, filled = index < stars) }
                    }
                }
                item("teams-$stars") {
                    LazyRow(
                        Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = (10 * scale).dp),
                        horizontalArrangement = Arrangement.spacedBy((12 * scale).dp, Alignment.CenterHorizontally)
                    ) {
                        items(teams, key = { it.id }) { team ->
                            ClubSelectionCard(
                                team, selectedId == team.id, enabled, scale, titleFont,
                                { onSelect(team.id) }, onCancel, onConfirm
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClubSelectionCard(
    team: KopaTeam, selected: Boolean, enabled: Boolean, scale: Float, titleFont: FontFamily,
    onSelect: () -> Unit, onCancel: () -> Unit, onConfirm: () -> Unit
) {
    val angle by animateFloatAsState(if (selected) 180f else 0f, tween(350), label = team.id)
    val density = LocalDensity.current.density
    val card = RoundedCornerShape((16 * scale).dp)
    Box(Modifier.size((165 * scale).dp, (190 * scale).dp).graphicsLayer { rotationY = angle; cameraDistance = 12f * density }) {
        if (angle < 90f) {
            Column(Modifier.fillMaxSize().clip(card).background(Color.White).border(1.dp, FlowBorder, card)
                .clickable(enabled && !selected, role = Role.Button, onClick = onSelect).padding((7 * scale).dp),
                verticalArrangement = Arrangement.spacedBy((3 * scale).dp)
            ) {
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape((12 * scale).dp)).background(FlowPale),
                    contentAlignment = Alignment.Center) {
                    KiryxCrest(team.primary, team.secondary, null, Modifier.size((74 * scale).dp, (81 * scale).dp),
                        outlineWidth = 1.dp, outlineColor = FlowBorder)
                }
                Column(Modifier.fillMaxWidth().padding(start = (8 * scale).dp, end = (4 * scale).dp, bottom = (3 * scale).dp)) {
                    Text(team.name, Modifier.fullClubName(team.name), color = FlowPurple, fontFamily = titleFont,
                        fontSize = (17 * scale).sp, lineHeight = (18 * scale).sp, fontWeight = FontWeight.ExtraBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(team.description, color = FlowPurple, fontSize = (11 * scale).sp, lineHeight = (13 * scale).sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }.clip(card).background(FlowPurple)
                    .padding((5 * scale).dp)
                    .border((1.5f * scale).dp, Color.White, RoundedCornerShape((12 * scale).dp))
                    .padding((7 * scale).dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("¿Confirmas?", color = Color.White, fontFamily = titleFont, fontWeight = FontWeight.ExtraBold,
                    fontSize = (21 * scale).sp)
                Text(team.name, color = Color.White, fontSize = (15 * scale).sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height((12 * scale).dp))
                Row(horizontalArrangement = Arrangement.spacedBy((8 * scale).dp)) {
                    ClubConfirmationButton(true, enabled && selected && angle >= 179.5f, scale, onConfirm)
                    ClubConfirmationButton(false, enabled && selected, scale, onCancel)
                }
            }
        }
    }
}

@Composable
private fun ClubConfirmationButton(confirm: Boolean, enabled: Boolean, scale: Float, onClick: () -> Unit) {
    val label = if (confirm) "Confirmar equipo" else "Cancelar selección"
    IconButton(
        onClick, enabled = enabled,
        modifier = Modifier.semantics { contentDescription = label }
    ) {
        Box(
            Modifier.size((40 * scale).dp).background(Color.White.copy(alpha = if (enabled) 1f else .55f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (confirm) FlowIcon(Res.drawable.kopa_tick, null, Modifier.size((15 * scale).dp))
            else Canvas(Modifier.size((13 * scale).dp)) {
                val stroke = (1.6f * scale).dp.toPx()
                val start = stroke / 2
                val end = size.width - start
                drawLine(FlowPurple, Offset(start, start), Offset(end, end), stroke, StrokeCap.Round)
                drawLine(FlowPurple, Offset(start, end), Offset(end, start), stroke, StrokeCap.Round)
            }
        }
    }
}
