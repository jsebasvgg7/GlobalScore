package me.globalscore.game.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import globalscore.game.generated.resources.*
import me.globalscore.game.career.CareerLeaderboard
import me.globalscore.game.career.CareerLeaderboardPlayer
import me.globalscore.game.presentation.playerDisplayName
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.painterResource

internal enum class KopaLeaderboardMetric(val label: String, val emptyMessage: String) {
    GOALS("Top goleadores", "Todavía no hay goles registrados."),
    ASSISTS("Top asistidores", "Todavía no hay asistencias registradas.");

    val icon: DrawableResource
        get() = if (this == GOALS) Res.drawable.kopa_squad_goals else Res.drawable.kopa_squad_assists

    fun count(player: CareerLeaderboardPlayer): Int = if (this == GOALS) player.totals.goals else player.totals.assists
}

@Composable
internal fun KopaLeaderboardActions(width: Float, scale: Float, onOpen: (KopaLeaderboardMetric) -> Unit) {
    Row(Modifier.width((width * scale).dp).padding(top = (12 * scale).dp, bottom = (6 * scale).dp),
        horizontalArrangement = Arrangement.spacedBy((9 * scale).dp)) {
        KopaLeaderboardMetric.entries.forEach { metric ->
            val shape = RoundedCornerShape((10 * scale).dp)
            Row(Modifier.weight(1f).heightIn(min = maxOf(44.dp, (40 * scale).dp)).clip(shape)
                .background(Color(0xFFFBFAFF)).border((1 * scale).dp, FlowBorder, shape)
                .clickable(role = Role.Button) { onOpen(metric) }.padding(horizontal = (8 * scale).dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                FlowIcon(metric.icon, null, Modifier.size((15 * scale).dp), FlowPurple)
                Spacer(Modifier.width((6 * scale).dp))
                Text(metric.label, color = FlowPurple, fontSize = (13 * scale).sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun KopaLeaderboardDialog(
    leaderboard: CareerLeaderboard, metric: KopaLeaderboardMetric, trophy: DrawableResource,
    competition: String, season: String, onDismiss: () -> Unit
) {
    val top = remember(leaderboard, metric) {
        leaderboard.players.filter { metric.count(it) > 0 }
            .sortedWith(compareByDescending<CareerLeaderboardPlayer>(metric::count)
                .thenBy { it.name.lowercase() }.thenBy { it.clubName.lowercase() }
                .thenBy { it.clubId }.thenBy { it.playerId })
            .take(10)
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp),
            contentAlignment = Alignment.Center) {
            val panelWidth = minOf(maxWidth, 360.dp)
            val panelHeight = maxHeight
            val shape = RoundedCornerShape(12.dp)
            Box(Modifier.width(panelWidth).heightIn(max = panelHeight).shadow(6.dp, shape)
                .clip(shape).background(Color.White).border(1.dp, FlowBorder, shape)) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(painterResource(trophy), competition, Modifier.size(26.dp), colorFilter = ColorFilter.tint(FlowPurple))
                    Text(metric.label.uppercase(), Modifier.fillMaxWidth().padding(top = 10.dp), color = FlowPurple,
                        fontFamily = FontFamily(Font(Res.font.outfit, FontWeight.ExtraBold)), fontWeight = FontWeight.ExtraBold,
                        fontSize = 25.sp, lineHeight = 29.sp, textAlign = TextAlign.Center)
                    Text("Temp. $season", color = FlowMuted, fontSize = 17.sp)
                    Spacer(Modifier.height(26.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("JUGADORES", Modifier.weight(1f), color = FlowPurple, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        FlowIcon(metric.icon, metric.label, Modifier.size(15.dp), FlowPurple)
                    }
                    HorizontalDivider(color = FlowBorder)
                    if (top.isEmpty()) {
                        Text(metric.emptyMessage, Modifier.padding(vertical = 18.dp), color = FlowMuted, fontSize = 14.sp)
                    }
                    top.forEachIndexed { index, player ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("${index + 1}.", Modifier.width(28.dp), color = FlowPurple, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(playerDisplayName(player.name), Modifier.weight(1f).semantics {
                                contentDescription = "${player.name}, ${player.clubName}"
                            }, color = FlowPurple, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                            Text(metric.count(player).toString(), Modifier.widthIn(min = 28.dp).padding(start = 4.dp),
                                color = FlowPurple, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End)
                        }
                        HorizontalDivider(color = FlowBorder, thickness = .7.dp)
                    }
                    if (leaderboard.incompleteMatches > 0) {
                        Text("Top parcial · faltan datos de ${leaderboard.incompleteMatches} partidos anteriores.",
                            Modifier.fillMaxWidth().padding(top = 12.dp), color = FlowMuted, fontSize = 12.sp)
                    }
                }
                Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(42.dp).clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onDismiss).semantics { contentDescription = "Cerrar clasificación" },
                    contentAlignment = Alignment.Center) {
                    Text("×", color = FlowPurple, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
