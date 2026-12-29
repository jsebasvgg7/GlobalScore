package me.globalscore.game.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import globalscore.game.generated.resources.*
import me.globalscore.game.domain.MatchEngine
import me.globalscore.game.domain.Squad
import me.globalscore.game.presentation.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

@Composable
fun KopaMatchPreviewScreen(controller: MatchController, cloud: CareerCloudController, onBack: () -> Unit, onProfile: () -> Unit, onSettings: () -> Unit, onExit: () -> Unit, onRank: () -> Unit, onCalendar: () -> Unit, onTrade: () -> Unit) {
    val season = controller.season ?: return
    val fixture = season.next ?: return
    val squad = controller.preparation
    val snackbar = androidx.compose.runtime.remember { SnackbarHostState() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val enabled = !controller.busy && !controller.externalBusy && controller.error == null
    val trophy = matchCompetitionTrophy(season)
    var startingSimulation by remember(season.id, fixture.id) { mutableStateOf(false) }
    val simulationLoading = controller.busy && startingSimulation
    val preparingMatch = controller.busy && !startingSimulation
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val navigation = careerNavigationGeometry(maxWidth, maxHeight)
        val scale = minOf(maxWidth.value / 402f, maxHeight.value / 930f)
        val width = (402 * scale).dp
        Column(Modifier.align(Alignment.TopCenter).width(width).fillMaxHeight().padding(bottom = navigation.reservedHeight).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height((100 * scale).dp)) {
                FlowHeader(cloud.trainerName, scale, true, onProfile, onSettings, onExit, enabled)
            }
            Row(Modifier.clip(RoundedCornerShape((11 * scale).dp)).background(Color(0xFFF7F6FF))
                .border((1 * scale).dp, Color(0xFFCBC4FF), RoundedCornerShape((11 * scale).dp))
                .padding(horizontal = (12 * scale).dp, vertical = (5 * scale).dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((7 * scale).dp)) {
                Text(season.nextCompetition, color = FlowPurple,
                    fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height((20 * scale).dp))
            KopaMatchTicket(season, fixture, trophy, scale)
            Row(Modifier.width((314 * scale).dp).padding(vertical = (23 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                HorizontalDivider(Modifier.weight(1f), color = FlowMuted, thickness = (1 * scale).dp)
                Box(Modifier.padding(horizontal = (16 * scale).dp).size((9 * scale).dp)
                    .border((.8f * scale).dp, FlowMuted), contentAlignment = Alignment.Center) {
                    Box(Modifier.size((4 * scale).dp).background(FlowMuted))
                }
                HorizontalDivider(Modifier.weight(1f), color = FlowMuted, thickness = (1 * scale).dp)
            }
            Text("TEAM · ${squad.formation.label} · ${squad.tactic.label.uppercase()}", color = FlowPurple,
                fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height((12 * scale).dp))
            KopaPreviewPitch(squad, season.userClub.color, season.userClub.secondaryColor, scale)
            Spacer(Modifier.height((34 * scale).dp))
            Column(Modifier.width((300 * scale).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val buttonStyle = MaterialTheme.typography.labelLarge.copy(fontSize = (20 * scale).sp, lineHeight = (25 * scale).sp, fontWeight = FontWeight.Bold)
                val buttonColors = ButtonDefaults.buttonColors(containerColor = FlowPurple, contentColor = Color.White,
                    disabledContainerColor = if (preparingMatch) FlowPurple else FlowPurple.copy(alpha = .4f),
                    disabledContentColor = Color.White)
                val playPress = remember { MutableInteractionSource() }
                val simulatePress = remember { MutableInteractionSource() }
                Button({ startingSimulation = false; controller.start(false) },
                    Modifier.fillMaxWidth().height((42 * scale).dp).kopaPressFeedback(playPress), enabled = enabled,
                    colors = buttonColors, contentPadding = PaddingValues(0.dp), interactionSource = playPress) {
                    if (preparingMatch) {
                        MatchStartProgress("Preparando partido…", buttonStyle, scale, Color.White)
                    } else {
                        Text("Jugar partido", style = buttonStyle, color = Color.White)
                    }
                }
                Row(Modifier.fillMaxWidth().height((26 * scale).dp).padding(horizontal = (30 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(Modifier.weight(1f), color = FlowMuted, thickness = (1 * scale).dp)
                    Text("ó", Modifier.padding(horizontal = (16 * scale).dp), color = FlowMuted, fontSize = (14 * scale).sp)
                    HorizontalDivider(Modifier.weight(1f), color = FlowMuted, thickness = (1 * scale).dp)
                }
                OutlinedButton({ startingSimulation = true; controller.startSimulation() },
                    Modifier.fillMaxWidth().height((42 * scale).dp).kopaPressFeedback(simulatePress),
                    enabled = enabled, contentPadding = PaddingValues(0.dp), interactionSource = simulatePress,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFFF7F6FF), contentColor = FlowPurple,
                        disabledContentColor = FlowMuted),
                    border = BorderStroke((1 * scale).dp, Color(0xFFCBC4FF))) {
                    if (simulationLoading) {
                        MatchStartProgress("Partido en curso", buttonStyle, scale, FlowPurple)
                    } else {
                        Text("Simular partido", color = if (enabled) FlowPurple else FlowMuted, style = buttonStyle)
                    }
                }
            }
            if (controller.error != null) Column(Modifier.padding((16 * scale).dp)) {
                Text(controller.error.orEmpty(), color = FlowPurple)
                TextButton(controller::retry, enabled = !controller.busy) { Text("Reintentar", color = FlowPurple) }
            }
            Spacer(Modifier.height((20 * scale).dp))
        }
        CareerNavigationDock(1, { index ->
                if (index == 1) onBack() else if (index == 0) { onBack(); controller.club() } else if (index == 2) onRank() else if (index == 3) onCalendar()
                else onTrade()
            }, navigation, enabled)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = navigation.reservedHeight))
    }
}

@Composable
private fun MatchStartProgress(label: String, style: TextStyle, scale: Float, color: Color) {
    Row(
        Modifier.semantics {
            liveRegion = LiveRegionMode.Polite
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((8 * scale).dp)
    ) {
        KopaLoadingDots(scale = scale, tint = color)
        Text(label, color = color, style = style)
    }
}

@Composable
internal fun KopaPreviewPitch(squad: Squad, primary: Int, secondary: Int, scale: Float, selectedId: Int? = null, onPlayer: ((Int) -> Unit)? = null, textScale: Float = 1f,
    rulesVersion: Int = MatchEngine.VERSION
) {
    Box(Modifier.size((334 * scale).dp, (256 * scale).dp)) {
        Image(painterResource(Res.drawable.kopa_team_pitch), null,
            Modifier.offset(y = (5 * scale).dp).size((334 * scale).dp, (251 * scale).dp), colorFilter = ColorFilter.tint(Color(0xFF83877F)))
        Image(painterResource(Res.drawable.kopa_team_pitch), "Alineación ${squad.formation.label}",
            Modifier.size((334 * scale).dp, (251 * scale).dp))
        formationLocations(squad.formation).forEachIndexed { slot, (x, y) ->
            val player = squad.team.player(squad.lineup[slot])
            val left = (167 + x * (220 + y * 72) - 17) * scale
            val top = (y * 251 - 20) * scale
            val naturalPosition = positionLabel(player.position)
            Box(Modifier.offset(left.dp, top.dp).size((34 * scale).dp, (40 * scale).dp)
                .semantics { selected = selectedId == player.id; contentDescription = "${player.name}, ${player.number}, $naturalPosition" }
                .clickable(enabled = onPlayer != null) { onPlayer?.invoke(player.id) }) {
                if (selectedId == player.id) Canvas(Modifier.align(Alignment.TopCenter).offset(y = (-8 * scale).dp).size((8 * scale).dp, (6 * scale).dp)) {
                    drawPath(Path().apply {
                        moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close()
                    }, FlowMuted)
                }
                PitchPlayer(if (slot == 0) 0xFF41CBD4.toInt() else primary, if (slot == 0) 0xFF41CBD4.toInt() else secondary, Modifier.fillMaxSize())
                Column(Modifier.offset((-29 * scale).dp, (6 * scale).dp).width((27 * scale).dp), horizontalAlignment = Alignment.End) {
                    Text("${player.number}.", color = Color.White, fontSize = (10 * scale * textScale).sp, lineHeight = (11 * scale * textScale).sp)
                    Text(naturalPosition, maxLines = 1, softWrap = false, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (10 * scale * textScale).sp, lineHeight = (11 * scale * textScale).sp)
                }
                PlayerRating(squad.matchRating(slot, rulesVersion), scale, Modifier.offset((37 * scale).dp, (9 * scale).dp),
                    energy = squad.energy.getValue(player.id), textScale = textScale)
            }
            Text(playerDisplayName(player.name), Modifier.offset((left - 23 * scale).dp, (top + 42 * scale).dp).width((80 * scale).dp),
                color = Color.White, fontSize = (9 * scale * textScale).sp, lineHeight = (11 * scale * textScale).sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun KopaMatchLayout(controller: MatchController, cloud: CareerCloudController, onProfile: () -> Unit, onSettings: () -> Unit, onExit: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(80.dp)) {
            val scale = (maxWidth.value + 40f) / 402f
            Box(Modifier.offset(x = (-20).dp, y = (-20).dp)) {
                FlowHeader(cloud.trainerName, scale, true, onProfile, onSettings, onExit,
                    !controller.busy && !controller.externalBusy && controller.error == null)
            }
        }
        Text(controller.season?.let { "${it.nextCompetition} · ${it.nextRoundLabel}" }.orEmpty(), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        content()
        SaveStatus(controller)
    }
}

@Composable
internal fun KopaFixtureTicket(controller: MatchController, score: Boolean) {
    val season = controller.season ?: return
    val state = controller.match
    val ownFirst = season.next?.home == 0
    val names = if (ownFirst) listOf(controller.preparation.team.name, controller.opponent.team.name) else listOf(controller.opponent.team.name, controller.preparation.team.name)
    val goals = if (ownFirst) listOf(state?.homeStats?.goals ?: 0, state?.awayStats?.goals ?: 0) else listOf(state?.awayStats?.goals ?: 0, state?.homeStats?.goals ?: 0)
    Row(Modifier.fillMaxWidth().height(135.dp).background(FlowPurple, CareerTicketShape(12f, 7f)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(Res.drawable.kopa_crest_body), null, Modifier.size(70.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color(season.userClub.color)))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            names.forEachIndexed { index, name ->
                Text(cardClubName(name.uppercase()), Modifier.fullClubName(name), color = Color.White, fontWeight = FontWeight.Bold)
                if (index == 0) Text("VS", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        if (score) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            goals.forEach { Text("$it", color = Color.White, style = MaterialTheme.typography.headlineLarge) }
        } else Text(season.nextRoundLabel, color = Color.White, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
internal fun KopaMatchPitch(squad: Squad, primary: Int, secondary: Int, onPlayer: ((Int) -> Unit)? = null) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(260.dp)) {
        Image(painterResource(Res.drawable.kopa_team_pitch), "Alineación ${squad.formation.label}", Modifier.fillMaxSize())
        formationLocations(squad.formation).forEachIndexed { slot, (x, y) ->
            val player = squad.team.player(squad.lineup[slot])
            Column(Modifier.offset(x = maxWidth * (.5f + x * .75f) - 32.dp, y = 230.dp * y).width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = { onPlayer?.invoke(slot) }, enabled = onPlayer != null, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)) {
                    PitchPlayer(if (slot == 0) 0xFF41CBD4.toInt() else primary, if (slot == 0) 0xFF41CBD4.toInt() else secondary, Modifier.size(30.dp, 36.dp))
                }
                Text("${playerDisplayName(player.name)} · ${squad.effectiveRating(slot)}", color = Color.White,
                    style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}
