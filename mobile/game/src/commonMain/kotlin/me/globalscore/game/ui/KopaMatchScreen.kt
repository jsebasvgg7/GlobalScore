package me.globalscore.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.game.generated.resources.*
import me.globalscore.game.career.CareerCalendar
import me.globalscore.game.career.Club
import me.globalscore.game.career.Fixture
import me.globalscore.game.career.PenaltyKick
import me.globalscore.game.career.PenaltyShootout
import me.globalscore.game.career.Season
import me.globalscore.game.career.penaltyShootout
import me.globalscore.game.domain.*
import me.globalscore.game.presentation.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import kotlin.math.roundToInt

@Composable
fun KopaMatchScreen(controller: MatchController, cloud: CareerCloudController, onProfile: () -> Unit, onSettings: () -> Unit, onExit: () -> Unit) {
    val state = controller.match ?: return
    val season = controller.season ?: return
    val fixture = season.next ?: return
    var tab by rememberSaveable(season.id, season.round) { mutableIntStateOf(0) }
    var selectedId by rememberSaveable(season.id, season.round) { mutableStateOf<Int?>(null) }
    var selectionNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(controller.paused, state.finished) {
        if (!controller.paused || state.finished) { selectedId = null; selectionNotice = null }
    }
    val enabled = !controller.busy && !controller.externalBusy && controller.error == null
    val onPlayer: (Int) -> Unit = select@{ id ->
        if (!enabled || state.finished || id in state.home.retired) return@select
        controller.pause()
        tab = 0
        selectionNotice = null
        val first = selectedId
        if (first == id) { selectedId = null; return@select }
        if (first == null) { selectedId = id; return@select }
        val firstSlot = state.home.lineup.indexOf(first)
        val secondSlot = state.home.lineup.indexOf(id)
        if (firstSlot >= 0 && secondSlot >= 0) {
            if (controller.swapStarters(first, id)) selectedId = null
            else selectionNotice = "El portero debe permanecer en su puesto."
            return@select
        }
        if (firstSlot < 0 && secondSlot < 0) { selectedId = id; return@select }
        if (state.home.changes >= 3) {
            selectionNotice = "Ya usaste las tres sustituciones."
            selectedId = null
            return@select
        }
        val slot = if (firstSlot >= 0) firstSlot else secondSlot
        val incoming = if (firstSlot >= 0) id else first
        if ((slot == 0) != (state.home.team.player(incoming).position == Position.GK)) {
            selectionNotice = "El portero solo puede intercambiarse con otro portero."
            return@select
        }
        controller.openSlot(slot)
        controller.replace(incoming)
        selectedId = null
    }
    val shootout = remember(season, state) { season.penaltyShootout(state) }
    val penaltiesPending = shootout != null && state.penaltyKicksPlayed < shootout.kicks.size
    val interventionsOpen = controller.paused && !state.finished && !state.quickPlayback
    val canDismissInterventions = interventionsOpen && selectedId == null && !controller.resumeAfterSave &&
        !controller.externalBusy && controller.error == null
    val dismissInterventions by rememberUpdatedState<() -> Unit> {
        if (canDismissInterventions) controller.toggleInterventions()
    }
    var panelDrag by remember(interventionsOpen) { mutableFloatStateOf(0f) }
    val dismissDistance = with(LocalDensity.current) { 48.dp.toPx() }
    val trophy = matchCompetitionTrophy(season)
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White)
        .windowInsetsPadding(WindowInsets.safeDrawing).clipToBounds()) {
        val viewScale = maxWidth.value / 402f * .903f * 1.05f
        val panelWidth = (maxWidth - 8.dp).coerceIn(0.dp, 480.dp)
        val panelScale = minOf(viewScale, panelWidth.value / 386f, maxHeight.value / 650f)
        val panelHeight = minOf(maxHeight * .37f, (260 * panelScale).dp + 72.dp)
        val matchHeight = maxHeight - panelHeight
        val scale = if (interventionsOpen) minOf(viewScale, (matchHeight.value - 48f).coerceAtLeast(0f) / 486f) else viewScale
        val ticketScale = careerNavigationGeometry(maxWidth, maxHeight).scale * 1.05f
        val matchScroll = Modifier.verticalScroll(rememberScrollState())
        if (interventionsOpen) {
            Box(Modifier.matchParentSize().pointerInput(panelWidth, panelHeight) {
                detectTapGestures { tap ->
                    val left = (size.width - panelWidth.toPx()) / 2
                    val bottom = size.height + panelDrag
                    val top = bottom - panelHeight.toPx()
                    if (tap.y < top || tap.y > bottom ||
                        tap.x < left || tap.x > size.width - left) {
                        dismissInterventions()
                    }
                }
            })
        }
        Column(Modifier.align(Alignment.TopCenter).width((402 * scale).dp).fillMaxHeight()
            .then(if (interventionsOpen) Modifier.padding(bottom = panelHeight) else matchScroll),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height((94 * scale).dp)) {
                FlowHeader(cloud.trainerName, scale, true, onProfile, onSettings, onExit, enabled)
            }
            Spacer(Modifier.height((10 * scale).dp))
            if (!interventionsOpen) {
                Row(Modifier.clip(RoundedCornerShape((10 * scale).dp)).background(Color(0xFFF7F6FF))
                    .border((1 * scale).dp, Color(0xFFCBC4FF), RoundedCornerShape((10 * scale).dp))
                    .padding(horizontal = (12 * scale).dp, vertical = (4 * scale).dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((7 * scale).dp)) {
                    Text(season.nextCompetition, color = FlowPurple,
                        fontSize = (16 * scale).sp, lineHeight = (20 * scale).sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height((12 * scale).dp))
                KopaMatchTicket(season, fixture, trophy, ticketScale, state)
                if (shootout != null) {
                    Spacer(Modifier.height((8 * scale).dp))
                    KopaPenaltyTicket(state, shootout, fixture.home == 0, ticketScale)
                }
            } else {
                KopaMatchAssistant(state.seed, state.homeStats.goals, state.awayStats.goals, scale)
            }
            Spacer(Modifier.height((10 * scale).dp))
            Row(Modifier.width((350 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                HorizontalDivider(Modifier.weight(1f), color = FlowPurple, thickness = (3 * scale).dp)
                Column(
                    Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp).clip(RoundedCornerShape((8 * scale).dp))
                        .semantics {
                            contentDescription = if (state.finished) "Final, minuto ${state.elapsedMinute}"
                                else "Minuto ${state.elapsedMinute}, velocidad ${controller.speed}, cambiar velocidad"
                        }
                        .clickable(controller.canChangeSpeed && !state.finished, role = Role.Button, onClick = controller::changeSpeed)
                        .padding(horizontal = (7 * scale).dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("${state.elapsedMinute}′", color = FlowPurple, fontSize = (24 * scale).sp,
                        lineHeight = (28 * scale).sp, fontWeight = FontWeight.Bold)
                    Text("×${controller.speed}", color = FlowMuted,
                        fontSize = (14 * scale).sp, lineHeight = (17 * scale).sp, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(Modifier.weight(1f), color = FlowPurple, thickness = (3 * scale).dp)
            }
            when {
                penaltiesPending -> KopaLoadingStatus("Tanda de penales en curso", scale = scale)
                state.quickPlayback && !state.finished -> KopaLoadingStatus("Partido en curso", scale = scale)
            }
            Spacer(Modifier.height((15 * scale).dp))
            Text("TEAM · ${state.home.formation.label} · ${state.home.tactic.label.uppercase()}", color = FlowPurple,
                fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height((9 * scale).dp))
            if (interventionsOpen) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(bottom = (8 * scale).dp),
                    contentAlignment = Alignment.Center) {
                    val pitchScale = minOf(scale, maxHeight.value / 256f)
                    if (pitchScale > 0f) {
                        KopaPreviewPitch(state.home, season.userClub.color, season.userClub.secondaryColor,
                            pitchScale, selectedId, if (enabled) onPlayer else null, textScale = 1.15f, rulesVersion = state.rulesVersion)
                    }
                }
            } else {
                KopaPreviewPitch(state.home, season.userClub.color, season.userClub.secondaryColor, scale, textScale = 1.15f, rulesVersion = state.rulesVersion)
                Spacer(Modifier.height((20 * scale).dp))
                MatchEventsPanel(state, fixture.home == 0, scale)
            }
            if (state.finished && !state.playsShootout) {
                val (home, away) = ticketScores(fixture, state)
                val winner = when {
                    fixture.cupStage != null -> season.pendingCupRound?.let { round ->
                        round.result(round.fixtures.indexOf(fixture), home, away).penaltiesWinner
                    }
                    fixture.kopaStage != null -> season.kopa?.pending?.knockout?.let { round ->
                        round.result(round.fixtures.indexOf(fixture), home, away).penaltiesWinner
                    }
                    else -> null
                }
                if (winner != null) Text(if (winner == 0) "Ganaste por penales" else "El rival ganó por penales", color = FlowPurple)
            }
            if (state.finished && !penaltiesPending) Button(controller::confirmRound, Modifier.width((350 * scale).dp).padding(top = (14 * scale).dp),
                enabled = enabled, colors = ButtonDefaults.buttonColors(containerColor = FlowPurple, contentColor = Color.White,
                    disabledContainerColor = FlowPurple.copy(alpha = .4f), disabledContentColor = Color.White)) {
                Text(if (fixture.cupStage == null && fixture.kopaStage == null) "Confirmar jornada" else "Confirmar resultado", color = Color.White, fontWeight = FontWeight.Bold, fontSize = (16 * scale).sp)
            }
            if (!interventionsOpen) controller.error?.let {
                Text(it, Modifier.padding((12 * scale).dp), color = FlowPurple)
                TextButton(controller::retry, enabled = !controller.busy) { Text("Reintentar", color = FlowPurple) }
            }
            if (!interventionsOpen) Spacer(Modifier.height(if (state.finished) 20.dp else 76.dp))
        }
        if (interventionsOpen) {
            val panelCorner = 18.dp
            val shape = RoundedCornerShape(topStart = panelCorner, topEnd = panelCorner)
            Column(Modifier.align(Alignment.BottomCenter).offset { IntOffset(0, panelDrag.roundToInt()) }
                .width(panelWidth).height(panelHeight).clip(shape).background(Color.White)
                .drawBehind {
                    val strokeWidth = 1.dp.toPx()
                    val radius = panelCorner.toPx()
                    drawRoundRect(
                        color = FlowMuted.copy(alpha = .45f),
                        topLeft = Offset(strokeWidth / 2, strokeWidth / 2),
                        size = Size((size.width - strokeWidth).coerceAtLeast(0f), size.height + radius),
                        cornerRadius = CornerRadius((radius - strokeWidth / 2).coerceAtLeast(0f)),
                        style = Stroke(strokeWidth)
                    )
                }
                .padding(start = (26 * panelScale).dp, end = (26 * panelScale).dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.fillMaxWidth().height(28.dp)
                        .draggable(
                            state = rememberDraggableState { delta ->
                                panelDrag = (panelDrag + delta).coerceIn(0f, dismissDistance * 2)
                            },
                            orientation = Orientation.Vertical,
                            enabled = canDismissInterventions,
                            onDragStopped = {
                                val shouldDismiss = panelDrag >= dismissDistance
                                panelDrag = 0f
                                if (shouldDismiss) dismissInterventions()
                            }
                        )
                        .semantics {
                            if (canDismissInterventions) onClick(label = "Cerrar intervenciones y reanudar") {
                                dismissInterventions()
                                true
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (controller.resumeAfterSave) {
                        CircularProgressIndicator(Modifier.size(16.dp).semantics {
                            contentDescription = "Guardando para reanudar"
                        }, color = FlowPurple, strokeWidth = 2.dp)
                    } else {
                        Box(Modifier.size(48.dp, 4.dp).clip(CircleShape).background(FlowPale))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = (8 * panelScale).dp).clip(RoundedCornerShape((10 * panelScale).dp)).background(Color(0xFFF7F6FF))
                    .border((1 * panelScale).dp, Color(0xFFCBC4FF), RoundedCornerShape((10 * panelScale).dp))) {
                    listOf("Plantilla", "Formación", "Mentalidad").forEachIndexed { index, label ->
                        Box(Modifier.weight(1f).heightIn(min = 36.dp).clip(RoundedCornerShape((9 * panelScale).dp))
                            .background(if (tab == index) FlowPurple else Color.Transparent)
                            .clickable { tab = index }.padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                            Text(label, color = if (tab == index) Color.White else FlowPurple, fontSize = (16 * panelScale).sp,
                                lineHeight = (20 * panelScale).sp, fontWeight = if (tab == index) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
                Spacer(Modifier.height((18 * panelScale).dp))
                val tabScroll = key(tab) { rememberScrollState() }
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(tabScroll),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    when (tab) {
                        0 -> MatchBench(state.home, state.rulesVersion, season.userClub.color, season.userClub.secondaryColor, panelScale,
                            enabled && !state.finished, selectedId, onPlayer)
                        1 -> MatchFormations(state.home.formation, season.userClub.color, season.userClub.secondaryColor, panelScale, enabled && !state.finished, controller::formation)
                        else -> MatchMentalities(state.home.tactic, panelScale, enabled && !state.finished, controller::tactic)
                    }
                    selectionNotice?.let {
                        Text(it, Modifier.width((350 * panelScale).dp).padding(top = (8 * panelScale).dp), color = FlowPurple, fontSize = (14 * panelScale).sp)
                    }
                    controller.error?.let {
                        Text(it, Modifier.padding(horizontal = 16.dp), color = FlowPurple)
                        TextButton(controller::retry, enabled = !controller.busy && !controller.externalBusy) { Text("Reintentar") }
                    }
                }
            }
        }
        if (!state.finished && !interventionsOpen && !state.quickPlayback) {
            FloatingActionButton(
                onClick = controller::toggleInterventions,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 16.dp).semantics {
                    contentDescription = "Intervenciones"
                    if (controller.externalBusy || controller.error != null) disabled()
                },
                shape = CircleShape,
                containerColor = FlowPurple,
                contentColor = Color.White
            ) {
                Icon(painterResource(Res.drawable.huge_clipboard_pen_line), null, Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun KopaPenaltyTicket(match: MatchState, shootout: PenaltyShootout, userIsHome: Boolean, scale: Float) {
    val kicks = shootout.kicks.take(match.penaltyKicksPlayed)
    val complete = kicks.size == shootout.kicks.size
    val shape = CareerTicketShape(7 * scale, 6 * scale)
    Column(
        Modifier.width((328 * scale).dp).clip(shape).background(FlowPurple)
            .border((1 * scale).dp, Color(0xFFCBC4FF), shape)
            .padding(horizontal = (14 * scale).dp, vertical = (11 * scale).dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy((5 * scale).dp)
    ) {
        Text("TANDA DE PENALES", color = Color.White, fontSize = (17 * scale).sp,
            lineHeight = (21 * scale).sp, fontWeight = FontWeight.ExtraBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy((10 * scale).dp)) {
            KopaPenaltySide(
                if (userIsHome) match.home else match.away, kicks.filter { it.userSide == userIsHome },
                scale, Modifier.weight(1f)
            )
            KopaPenaltySide(
                if (userIsHome) match.away else match.home, kicks.filter { it.userSide != userIsHome },
                scale, Modifier.weight(1f)
            )
        }
        if (complete) Text(
            if (shootout.userWon) "Ganaste por penales" else "El rival ganó por penales",
            color = Color.White, fontSize = (13 * scale).sp, lineHeight = (17 * scale).sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun KopaPenaltySide(squad: Squad, kicks: List<PenaltyKick>, scale: Float, modifier: Modifier) {
    val latest = kicks.lastOrNull()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy((3 * scale).dp)) {
        Text(cardClubName(squad.team.name), Modifier.fullClubName(squad.team.name), color = Color.White,
            fontSize = (13 * scale).sp, lineHeight = (17 * scale).sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(kicks.count { it.scored }.toString(), color = Color.White,
            fontSize = (27 * scale).sp, lineHeight = (30 * scale).sp, fontWeight = FontWeight.ExtraBold)
        val capacity = maxOf(5, minOf(kicks.size, 6))
        val recent = kicks.takeLast(capacity)
        Row(horizontalArrangement = Arrangement.spacedBy((4 * scale).dp)) {
            repeat(capacity) { index ->
                val kick = recent.getOrNull(index)
                val mark = if (kick?.scored == true) Res.drawable.huge_check else Res.drawable.huge_cancel_01
                Box(
                    Modifier.size((15 * scale).dp).border((1 * scale).dp, Color.White.copy(alpha = .7f), CircleShape)
                        .background(if (kick?.scored == true) Color.White else Color.Transparent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (kick != null) FlowIcon(mark,
                        if (kick.scored) "Gol" else "Fallado", Modifier.size((12 * scale).dp),
                        if (kick.scored) FlowPurple else Color.White)
                }
            }
        }
        Text(
            latest?.let { playerDisplayName(squad.team.player(it.playerId).name) } ?: "—",
            color = Color.White, fontSize = (12 * scale).sp, lineHeight = (16 * scale).sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

internal fun ticketScores(fixture: Fixture, match: MatchState): Pair<Int, Int> =
    if (fixture.home == 0) match.homeStats.goals to match.awayStats.goals
    else match.awayStats.goals to match.homeStats.goals

@Composable
internal fun KopaMatchTicket(season: Season, fixture: Fixture, trophy: DrawableResource, scale: Float, match: MatchState? = null) {
    val clubs = season.matchClubs.associateBy { it.id }
    val home = clubs.getValue(fixture.home)
    val away = clubs.getValue(fixture.away)
    val scores = match?.let { ticketScores(fixture, it) }
    val round = if (fixture.cupStage == null && fixture.kopaStage == null) "Jornada ${fixture.round + 1}" else season.nextRoundLabel
    val date = CareerCalendar.date(season, fixture).shortLabel
    val shape = CareerTicketShape(6 * scale, 6 * scale)
    Box(Modifier.size((328 * scale).dp, (144 * scale).dp).clip(shape).background(FlowPurple)
        .border((1 * scale).dp, Color(0xFFCBC4FF), shape)) {
        Box(Modifier.padding((2 * scale).dp).fillMaxSize().border((.5f * scale).dp, Color.White.copy(alpha = .75f), shape))
        Text(round, Modifier.align(Alignment.TopCenter).padding(top = (10 * scale).dp, start = (10 * scale).dp, end = (10 * scale).dp),
            color = Color.White, fontSize = (16 * scale).sp, lineHeight = (19 * scale).sp,
            fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth().offset(y = (41 * scale).dp).padding(horizontal = (14 * scale).dp),
            verticalAlignment = Alignment.CenterVertically) {
            MatchScoreSide(home, scores?.first, true, scale, Modifier.weight(1f))
            Box(Modifier.size(((if (scores == null) 68 else 52) * scale).dp, (80 * scale).dp)) {
                Image(painterResource(trophy), null, Modifier.align(Alignment.TopCenter).offset(y = (12 * scale).dp).size((29 * scale).dp),
                    colorFilter = ColorFilter.tint(Color.White))
            }
            MatchScoreSide(away, scores?.second, false, scale, Modifier.weight(1f))
        }
        Text(date, Modifier.align(Alignment.TopCenter).offset(y = (105 * scale).dp)
            .border((.8f * scale).dp, Color.White, CircleShape).padding(horizontal = (6 * scale).dp, vertical = (1 * scale).dp),
            color = Color.White, fontSize = (11 * scale).sp, lineHeight = (14 * scale).sp, maxLines = 1)
    }
}

@Composable
private fun MatchScoreSide(club: Club, goals: Int?, local: Boolean, scale: Float, modifier: Modifier) {
    Box(modifier.height((80 * scale).dp)) {
        val crestAlignment = when {
            goals == null -> Alignment.TopCenter
            local -> Alignment.TopStart
            else -> Alignment.TopEnd
        }
        val nameAlignment = when {
            goals == null -> Alignment.BottomCenter
            local -> Alignment.BottomStart
            else -> Alignment.BottomEnd
        }
        Box(Modifier.align(crestAlignment).width(((if (goals == null) 102 else 80) * scale).dp).height((52 * scale).dp),
            contentAlignment = Alignment.Center) {
            KiryxCrest(club.color, club.secondaryColor, club.squad.team.name, Modifier.size((48 * scale).dp),
                outlineWidth = (.65f * scale).dp, outlineColor = Color.White)
        }
        if (goals != null) Text("$goals",
            Modifier.align(if (local) Alignment.TopEnd else Alignment.TopStart).width((44 * scale).dp).padding(top = (4 * scale).dp),
            color = Color.White, fontSize = ((if (goals >= 10) 30 else 34) * scale).sp, lineHeight = (41 * scale).sp,
            fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = 1)
        Text(cardClubName(club.squad.team.name),
            Modifier.fullClubName(club.squad.team.name).align(nameAlignment).width((if (goals == null) 126 else 80).times(scale).dp),
            color = Color.White, fontSize = (13 * scale).sp, lineHeight = (16 * scale).sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MatchEventsPanel(state: MatchState, userIsLocal: Boolean, scale: Float) {
    val events = state.events.filter { it.kind == EventKind.GOAL || it.kind == EventKind.SUBSTITUTION }
    Column(Modifier.width((362 * scale).dp).clip(RoundedCornerShape((10 * scale).dp)).background(Color(0xFFF7F6FF))
        .border((1 * scale).dp, Color(0xFFCBC4FF), RoundedCornerShape((10 * scale).dp))
        .padding((12 * scale).dp)) {
        if (events.isEmpty()) Text("Sin acciones en el partido aún", Modifier.fillMaxWidth().padding(vertical = (25 * scale).dp),
            color = FlowPurple, fontSize = (14 * scale).sp, textAlign = TextAlign.Center)
        val minutes = (events.map { it.minute } + if (state.elapsedMinute >= 45) listOf(45) else emptyList()).distinct().sortedDescending()
        minutes.forEach { minute ->
            if (minute == 45) Row(Modifier.fillMaxWidth().padding(vertical = (8 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                HorizontalDivider(Modifier.weight(1f), color = FlowMuted)
                Text("45′", Modifier.width((46 * scale).dp), textAlign = TextAlign.Center,
                    color = FlowPurple, fontWeight = FontWeight.Bold, fontSize = (20 * scale).sp)
                HorizontalDivider(Modifier.weight(1f), color = FlowMuted)
            }
            events.filter { it.minute == minute }.reversed().forEach { event ->
                val left = event.home == userIsLocal
                val assistant = event.goalCredit?.assistantId?.let { id ->
                    (if (event.home) state.home else state.away).team.player(id).name
                }
                Row(Modifier.fillMaxWidth().padding(vertical = (9 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        if (left) MatchEventDetails(event, assistant, scale, true)
                    }
                    Text("${event.minute}′", Modifier.width((46 * scale).dp), color = FlowPurple,
                        fontSize = (18 * scale).sp, lineHeight = (22 * scale).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (!left) MatchEventDetails(event, assistant, scale, false)
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchEventDetails(event: MatchEvent, assistant: String?, scale: Float, left: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!left) MatchEventIcon(event.kind, scale)
        Column(Modifier.weight(1f), horizontalAlignment = if (left) Alignment.End else Alignment.Start) {
            Text(playerDisplayName(event.player), color = FlowPurple, fontSize = (16 * scale).sp, lineHeight = (20 * scale).sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (assistant != null) Text("Asist. ${playerDisplayName(assistant)}", color = FlowMuted,
                fontSize = (13 * scale).sp, lineHeight = (17 * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (event.outgoingPlayer.isNotEmpty()) Text(playerDisplayName(event.outgoingPlayer), color = FlowMuted,
                fontSize = (14 * scale).sp, lineHeight = (17 * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (left) MatchEventIcon(event.kind, scale)
    }
}

@Composable
private fun MatchEventIcon(kind: EventKind, scale: Float) {
    val modifier = Modifier.padding(horizontal = (7 * scale).dp)
    if (kind == EventKind.GOAL) Image(painterResource(Res.drawable.kopa_football), "Gol",
        modifier.size((14 * scale).dp), colorFilter = ColorFilter.tint(FlowPurple))
    else Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(Res.drawable.huge_arrow_up_01), "Entra", Modifier.size((14 * scale).dp), colorFilter = ColorFilter.tint(FlowPurple))
        Image(painterResource(Res.drawable.huge_arrow_up_01), "Sale", Modifier.size((14 * scale).dp).rotate(180f),
            colorFilter = ColorFilter.tint(FlowMuted))
    }
}

@Composable
private fun MatchBench(squad: Squad, rulesVersion: Int, primary: Int, secondary: Int, scale: Float, enabled: Boolean, selectedId: Int?, onIncoming: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape((11 * scale).dp)).background(Color(0xFFF7F6FF))
        .border((1 * scale).dp, Color(0xFFCBC4FF), RoundedCornerShape((11 * scale).dp)).padding(horizontal = (7 * scale).dp, vertical = (9 * scale).dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Cambios ${squad.changes}/3", color = FlowPurple, fontSize = (12 * scale).sp, lineHeight = (16 * scale).sp)
        squad.bench.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(top = (12 * scale).dp),
                horizontalArrangement = Arrangement.spacedBy((5 * scale).dp)) {
                row.forEach { player ->
                    val keeper = player.position == Position.GK
                    Column(Modifier.weight(1f).alpha(if (player.id in squad.retired) .4f else 1f)
                        .semantics { selected = selectedId == player.id }
                        .clickable(enabled && squad.changes < 3 && player.id !in squad.retired) { onIncoming(player.id) },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size((88 * scale).dp, (32 * scale).dp)) {
                            if (selectedId == player.id) Canvas(Modifier.align(Alignment.TopCenter).offset(y = (-4 * scale).dp).size((7 * scale).dp, (5 * scale).dp)) {
                                drawPath(androidx.compose.ui.graphics.Path().apply {
                                    moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close()
                                }, FlowPurple)
                            }
                            Text("${player.number}.\n${matchPosition(player.position)}", Modifier.align(Alignment.CenterStart), color = FlowPurple,
                                fontSize = (12 * scale).sp, lineHeight = (14 * scale).sp)
                            PitchPlayer(if (keeper) 0xFF41CBD4.toInt() else primary, if (keeper) 0xFF41CBD4.toInt() else secondary,
                                Modifier.align(Alignment.Center).size((27 * scale).dp, (31 * scale).dp))
                            PlayerRating(squad.benchRating(player, rulesVersion), scale, Modifier.align(Alignment.CenterEnd),
                                energy = squad.energy.getValue(player.id), badgeSize = 23)
                        }
                        Text(playerDisplayName(player.name), Modifier.width((104 * scale).dp), color = FlowPurple,
                            fontSize = (12 * scale).sp, lineHeight = (16 * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private fun matchPosition(position: Position) = when (position) { Position.GK -> "PT"; Position.DEF -> "DF"; Position.MID -> "MC"; Position.ATT -> "DC" }

@Composable
private fun MatchFormations(selected: Formation, primary: Int, secondary: Int, scale: Float, enabled: Boolean, onSelect: (Formation) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy((12 * scale).dp)) {
        Formation.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy((8 * scale).dp)) {
                row.forEach { formation ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape((9 * scale).dp)).background(Color(0xFFF7F6FF))
                        .border((1 * scale).dp, if (selected == formation) FlowPurple else Color(0xFFCBC4FF), RoundedCornerShape((9 * scale).dp))
                        .clickable(enabled) { onSelect(formation) }.padding((5 * scale).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height((73 * scale).dp)) {
                            Image(painterResource(Res.drawable.kopa_team_pitch), null, Modifier.fillMaxSize())
                            BoxWithConstraints(Modifier.fillMaxSize()) {
                                formationPreviewLocations(formation).forEach { (x, y) ->
                                    PitchPlayer(primary, secondary,
                                        Modifier.offset(maxWidth * x - (4 * scale).dp, maxHeight * y - (5 * scale).dp)
                                            .size((8 * scale).dp, (10 * scale).dp))
                                }
                            }
                        }
                        Text(formation.label, color = FlowPurple, fontWeight = if (selected == formation) FontWeight.Bold else FontWeight.Normal,
                            fontSize = (14 * scale).sp, lineHeight = (18 * scale).sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchMentalities(selected: Tactic, scale: Float, enabled: Boolean, onSelect: (Tactic) -> Unit) {
    val icons = listOf(Res.drawable.kopa_shield, Res.drawable.kopa_strategy, Res.drawable.kopa_double_right)
    val descriptions = listOf("mayor seguridad atrás, menos ataque", "balance entre ataque y defensa", "más ataque, mayor exposición defensiva")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy((10 * scale).dp)) {
        Tactic.entries.forEachIndexed { index, tactic ->
            val chosen = selected == tactic
            Row(Modifier.fillMaxWidth().heightIn(min = (66 * scale).dp).clip(RoundedCornerShape((11 * scale).dp)).background(Color(0xFFF7F6FF))
                .border((1 * scale).dp, if (chosen) FlowPurple else Color(0xFFCBC4FF), RoundedCornerShape((11 * scale).dp))
                .clickable(enabled) { onSelect(tactic) }.padding(horizontal = (10 * scale).dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size((33 * scale).dp).background(if (chosen) FlowPurple else FlowPale, CircleShape), contentAlignment = Alignment.Center) {
                    Image(painterResource(icons[index]), null, Modifier.size((20 * scale).dp),
                        colorFilter = ColorFilter.tint(if (chosen) Color.White else FlowMuted))
                }
                Column(Modifier.padding(start = (10 * scale).dp).weight(1f)) {
                    Text(tactic.label.lowercase(), color = FlowPurple, fontSize = (20 * scale).sp, lineHeight = (24 * scale).sp, fontWeight = FontWeight.Bold)
                    Text(descriptions[index], color = FlowMuted, fontSize = (14 * scale).sp, lineHeight = (18 * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
