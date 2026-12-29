package me.globalscore.game.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.game.generated.resources.*
import kotlinx.coroutines.launch
import me.globalscore.game.career.*
import me.globalscore.game.presentation.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.painterResource

private const val rankCompetitionWidth = 338

@Composable
fun KopaRankScreen(controller: MatchController, cloud: CareerCloudController, onProfile: () -> Unit, onSettings: () -> Unit, onExit: () -> Unit,
    onClub: () -> Unit, onTeam: () -> Unit, onPlay: () -> Unit, onCalendar: () -> Unit, onTrade: () -> Unit) {
    val season = controller.season ?: return
    var competition by rememberSaveable(season.id) { mutableIntStateOf(0) }
    var leaderboardMetric by rememberSaveable(season.id, competition) { mutableStateOf<KopaLeaderboardMetric?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val enabled = !controller.busy && !controller.externalBusy && controller.error == null
    val leagueTrophy = rankLeagueTrophy(season.leagueId)
    val cupTrophy = rankCupTrophy(season.leagueId)
    val region = season.leagueName?.removeSuffix(" League") ?: "Regional"
    val competitionNames = listOf(season.leagueName ?: "Liga KOPA", "$region Cup", "KOPA League")
    val competitionLabels = listOf("$region\nLeague", "$region\nCup", "KOPA\nLeague")
    val trophies = listOf(leagueTrophy, cupTrophy, Res.drawable.kopa_championship_trophy)
    val standings = CareerRules.standings(season)
    val showRegionalCup = competition == 1 && season.cup != null
    val kopaKnockoutsStarted = season.kopa?.rounds()?.any { it.index >= 6 } == true
    var showKopaBracket by rememberSaveable(season.id, kopaKnockoutsStarted) { mutableStateOf(kopaKnockoutsStarted) }
    val compactHeader = showRegionalCup || (competition == 2 && kopaKnockoutsStarted)
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val navigation = careerNavigationGeometry(maxWidth, maxHeight)
        val scale = maxWidth.value / 402f
        val bottomPadding = navigation.reservedHeight
        Column(Modifier.fillMaxSize().padding(bottom = bottomPadding)
            .blur(if (leaderboardMetric != null) 3.dp else 0.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size((402 * scale).dp, ((if (compactHeader) 362 else 374) * scale).dp)) {
                FlowHeader(cloud.trainerName, scale, true, onProfile, onSettings, onExit, enabled)
                RankUpcomingMatch(season, matchCompetitionTrophy(season), scale, enabled, onPlay)
                Row(Modifier.offset((44 * scale).dp, (263 * scale).dp).size((314 * scale).dp, (14 * scale).dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(Modifier.weight(1f), color = FlowMuted, thickness = (1 * scale).dp)
                    Image(painterResource(trophies[competition]), null, Modifier.padding(horizontal = (16 * scale).dp).size((12 * scale).dp),
                        colorFilter = ColorFilter.tint(FlowMuted))
                    HorizontalDivider(Modifier.weight(1f), color = FlowMuted, thickness = (1 * scale).dp)
                }
                Row(Modifier.align(Alignment.TopCenter).offset(y = (297 * scale).dp).width((rankCompetitionWidth * scale).dp),
                    horizontalArrangement = Arrangement.spacedBy((12 * scale).dp)) {
                    competitionNames.forEachIndexed { index, name ->
                        val chosen = competition == index
                        Box(Modifier.weight(1f).height((58 * scale).dp).clip(RoundedCornerShape((11 * scale).dp))
                            .background(if (chosen) FlowPurple else Color(0xFFF7F6FF))
                            .border((1 * scale).dp, Color(0xFFCBC4FF), RoundedCornerShape((11 * scale).dp))
                            .semantics { selected = chosen; contentDescription = name }
                            .clickable(role = Role.Tab) { competition = index }
                        ) {
                            Text(competitionLabels[index], Modifier.align(Alignment.CenterStart).padding(start = (6 * scale).dp, end = (43 * scale).dp),
                                color = if (chosen) Color.White else FlowPurple,
                                fontSize = ((if (index == 2) 13 else 15) * scale).sp,
                                lineHeight = (17 * scale).sp, fontFamily = FontFamily(Font(Res.font.elms_bold, FontWeight.Bold)),
                                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Image(painterResource(trophies[index]), null,
                                Modifier.align(Alignment.BottomEnd).offset(x = (5 * scale).dp, y = (9 * scale).dp)
                                    .size((49 * scale).dp, (59 * scale).dp),
                                contentScale = ContentScale.Fit,
                                colorFilter = ColorFilter.tint(if (chosen) Color.White else FlowPurple))
                        }
                    }
                }
            }
            if (competition == 0) {
                RankLeagueTable(season.leagueName ?: "Liga KOPA", standings, scale, season.leagueId?.let { CareerKopa.quota(it) })
            } else if (showRegionalCup) {
                RankCupBracket(season, cupTrophy, scale)
            } else if (competition == 2 && season.kopa != null) {
                RankKopa(season, season.kopa, trophies[2], scale, kopaKnockoutsStarted, showKopaBracket) { showKopaBracket = it }
            } else {
                Column(Modifier.width((340 * scale).dp).padding(top = (40 * scale).dp, bottom = (60 * scale).dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(painterResource(trophies[competition]), competitionNames[competition], Modifier.size((90 * scale).dp),
                        colorFilter = ColorFilter.tint(FlowPurple))
                    Text(competitionNames[competition], Modifier.padding(top = (18 * scale).dp), color = FlowPurple,
                        fontSize = (24 * scale).sp, lineHeight = (29 * scale).sp, fontWeight = FontWeight.Bold)
                    val message = when {
                        competition != 2 -> "Esta competición aún no ha comenzado."
                        season.seasonNumber == 1 -> "La primera KOPA se juega en la segunda temporada."
                        else -> "Todavía no hay una edición de KOPA en esta temporada."
                    }
                    Text(message, Modifier.padding(top = (8 * scale).dp), color = FlowMuted,
                        fontSize = (14 * scale).sp, lineHeight = (19 * scale).sp, textAlign = TextAlign.Center)
                }
            }
            KopaLeaderboardActions(rankCompetitionWidth.toFloat(), scale) { leaderboardMetric = it }
            controller.error?.let {
                Text(it, Modifier.padding((16 * scale).dp), color = FlowPurple)
                TextButton(controller::retry, enabled = !controller.busy) { Text("Reintentar", color = FlowPurple) }
            }
            Spacer(Modifier.height((20 * scale).dp))
        }
        CareerNavigationDock(2, { index ->
                when (index) {
                    0 -> onClub()
                    1 -> onTeam()
                    2 -> Unit
                    3 -> onCalendar()
                    else -> onTrade()
                }
            }, navigation, enabled)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomPadding))
        leaderboardMetric?.let { metric ->
            val leaderboard = remember(season, competition) {
                CareerLeaderboard.forSeason(season, CareerCompetition.entries[competition])
            }
            KopaLeaderboardDialog(leaderboard, metric, trophies[competition], competitionNames[competition],
                season.seasonLabel) { leaderboardMetric = null }
        }
    }
}

@Composable
private fun RankUpcomingMatch(season: Season, trophy: DrawableResource, scale: Float, enabled: Boolean, onPlay: () -> Unit) {
    val fixture = season.next
    val heading = when {
        fixture == null -> "TEMPORADA FINALIZADA"
        fixture.cupStage != null || fixture.kopaStage != null -> season.nextRoundLabel.uppercase()
        else -> "JORNADA ${fixture.round + 1}"
    }
    Text(heading, Modifier.offset(y = (106 * scale).dp).fillMaxWidth(), color = FlowPurple,
        fontSize = (19 * scale).sp, lineHeight = (25 * scale).sp, fontFamily = FontFamily(Font(Res.font.outfit, FontWeight.ExtraBold)), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    if (fixture == null) {
        TeamSeasonSummary(season.prepared, season.userClub.color, season.userClub.secondaryColor, season.seasonLabel, scale)
        return
    }
    val clubs = season.matchClubs
    val home = clubs.first { it.id == fixture.home }
    val away = clubs.first { it.id == fixture.away }
    TeamFixtureCard(
        if (home.id == 0) season.prepared else home.squad, home.color, home.secondaryColor,
        if (away.id == 0) season.prepared else away.squad, away.color, away.secondaryColor,
        scale, Modifier.offset((31 * scale).dp, (141 * scale).dp)
    )
    val playShape = RoundedCornerShape((12 * scale).dp)
    val playPress = remember { MutableInteractionSource() }
    Box(Modifier.offset((271 * scale).dp, (141 * scale).dp).size((100 * scale).dp)
        .kopaPressFeedback(playPress).clip(playShape)
        .background(FlowPurple).border((1 * scale).dp, FlowMuted, playShape)
        .semantics { contentDescription = "Jugar partido de ${season.nextCompetition}" }
        .clickable(interactionSource = playPress, enabled = enabled, role = Role.Button, onClick = onPlay)) {
        Text("Jugar", Modifier.padding(start = (12 * scale).dp, top = (10 * scale).dp),
            color = Color.White, fontSize = (20 * scale).sp,
            lineHeight = (25 * scale).sp, fontWeight = FontWeight.Bold)
        Image(painterResource(trophy), null, Modifier.offset((6 * scale).dp, (37 * scale).dp).size((65 * scale).dp, (71 * scale).dp),
            contentScale = ContentScale.FillWidth, colorFilter = ColorFilter.tint(Color.White))
        Box(Modifier.align(Alignment.BottomEnd).padding((6 * scale).dp).size((25 * scale).dp)
            .background(Color.White.copy(alpha = .14f), CircleShape), contentAlignment = Alignment.Center) {
            FlowIcon(Res.drawable.kopa_arrow, null, Modifier.size((14 * scale).dp), Color.White)
        }
    }
}

@Composable
private fun RankLeagueTable(name: String, standings: List<Standing>, scale: Float, qualifyingPlaces: Int? = null) {
    Column(Modifier.width((326 * scale).dp)) {
        Row(Modifier.fillMaxWidth().height((46 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name.uppercase(), Modifier.width((150 * scale).dp), color = FlowPurple, fontSize = (15 * scale).sp,
                lineHeight = (19 * scale).sp, fontFamily = FontFamily(Font(Res.font.elms_bold, FontWeight.Bold)), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.width((32 * scale).dp), contentAlignment = Alignment.Center) {
                Image(painterResource(Res.drawable.kopa_target), "Puntos", Modifier.size((15 * scale).dp), colorFilter = ColorFilter.tint(FlowMuted))
            }
            listOf("J", "G", "E", "P").forEach { label ->
                Text(label, Modifier.width((29 * scale).dp), color = FlowMuted, fontSize = (14 * scale).sp,
                    lineHeight = (18 * scale).sp, textAlign = TextAlign.Center)
            }
            Text("+/-", Modifier.width((28 * scale).dp), color = FlowMuted, fontSize = (14 * scale).sp,
                lineHeight = (18 * scale).sp, textAlign = TextAlign.Center)
        }
        HorizontalDivider(color = Color(0xFFCBC4FF), thickness = (.7f * scale).dp)
        standings.forEachIndexed { index, standing ->
            val qualifies = qualifyingPlaces != null && index < qualifyingPlaces
            val ownClub = standing.club.id == 0
            val difference = if (standing.difference > 0) "+${standing.difference}" else standing.difference.toString()
            Box(Modifier.fillMaxWidth().height((37.5f * scale).dp)
                .background(if (ownClub) FlowPurple.copy(alpha = .09f) else Color.Transparent)
                .semantics { contentDescription = "${standing.rank}. ${standing.club.squad.team.name}, ${standing.points} puntos, ${standing.played} jugados, ${standing.won} ganados, ${standing.drawn} empatados, ${standing.lost} perdidos, diferencia $difference" +
                    (if (qualifies) ", zona de clasificación" else "") + (if (ownClub) ", tu equipo" else "") }) {
                if (qualifies) Box(Modifier.align(Alignment.CenterStart).offset(x = (-4 * scale).dp)
                    .size((2 * scale).dp, (29 * scale).dp).background(FlowPurple, RoundedCornerShape((1 * scale).dp)))
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.width((150 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${standing.rank}.", Modifier.width((29 * scale).dp).padding(start = (5 * scale).dp), color = FlowPurple,
                            fontSize = (14 * scale).sp, lineHeight = (18 * scale).sp, fontWeight = FontWeight.Bold)
                        Text(standing.club.squad.team.name, Modifier.weight(1f).padding(end = (5 * scale).dp), color = FlowPurple,
                            fontSize = (14 * scale).sp, lineHeight = (18 * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${standing.points}", Modifier.width((32 * scale).dp), color = FlowPurple,
                        fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    listOf(standing.played, standing.won, standing.drawn, standing.lost).forEach {
                        Text("$it", Modifier.width((29 * scale).dp), color = FlowPurple, fontSize = (14 * scale).sp,
                            lineHeight = (18 * scale).sp, textAlign = TextAlign.Center)
                    }
                    Text(difference, Modifier.width((28 * scale).dp), color = FlowPurple,
                        fontSize = (13 * scale).sp, lineHeight = (18 * scale).sp, textAlign = TextAlign.Center)
                }
            }
            HorizontalDivider(color = Color(0xFFCBC4FF), thickness = (.7f * scale).dp)
        }
    }
}

private data class CupBoardMatch(val stage: Int, val slot: Int, val x: Int, val y: Int)

@Composable
private fun RankCupBracket(season: Season, trophy: DrawableResource, scale: Float, tournament: CareerKopa? = null) {
    val cup = season.cup.takeIf { tournament == null }
    val byeClubs = cup?.draw?.take(2).orEmpty()
    val clubs = (tournament?.clubs ?: season.clubs).associateBy { it.id }
    val rounds = remember(season, tournament) {
        (tournament?.rounds()?.mapNotNull { round -> round.knockout?.copy(index = round.index - 6) }
            ?: season.cupRounds).groupBy { it.index }
    }
    val champion = tournament?.champion ?: cup?.champion(season.seed)?.let(clubs::get)
    val labels = if (tournament == null) CareerCup.labels else CareerKopa.knockoutLabels
    val twoLegs = tournament?.twoLegs ?: requireNotNull(cup).twoLegs
    val quarterY = if (tournament == null) listOf(258, 110, 110, 274) else listOf(118, 302, 118, 302)
    val quarters = quarterY.mapIndexed { slot, y -> CupBoardMatch(1, slot, if (slot < 2) 276 else 1132, y) }
    val topQuarter = if (byeClubs.isEmpty()) 0 else 1
    val legSpacing = if (tournament == null) 40 else 42
    val opening = (0 until (4 - topQuarter) * 2).map { slot ->
        val quarter = quarters[slot / 2 + topQuarter]
        CupBoardMatch(0, slot, if (quarter.slot < 2) 98 else 1310,
            quarter.y + if (slot % 2 == 0) -legSpacing else legSpacing)
    }
    val finalY = if (tournament == null) 184 else 210
    val semifinals = listOf(CupBoardMatch(2, 0, 454, finalY), CupBoardMatch(2, 1, 954, finalY))
    val finalMatch = CupBoardMatch(3, 0, 704, finalY)
    val matches = opening + quarters + semifinals + finalMatch
    val lastUserMatch = matches.lastOrNull { match ->
        rounds[match.stage]?.firstOrNull()?.fixtures?.getOrNull(match.slot)?.involvesUser == true
    }
    val focus = lastUserMatch ?: if (byeClubs.isNotEmpty()) quarters.first() else opening.first()
    val latestRound = rounds[focus.stage]?.lastOrNull()
    val winner = latestRound?.winner(focus.slot)
    val phase = labels[focus.stage]
    val status = when {
        champion?.id == 0 -> "Campeón"
        winner != null && winner != 0 -> "Eliminado en $phase"
        lastUserMatch == null && byeClubs.isNotEmpty() -> "Pase directo a $phase"
        lastUserMatch == null -> "Fuera de octavos"
        else -> phase
    }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val titleFont = FontFamily(Font(Res.font.outfit, FontWeight.ExtraBold))
    val viewport = 378
    val boardInset = viewport / 2 - opening.first().x
    val focusOffset = with(LocalDensity.current) { ((focus.x + boardInset - viewport / 2) * scale).dp.roundToPx() }
    LaunchedEffect(season.id, focus, scroll.maxValue) {
        if (scroll.maxValue != Int.MAX_VALUE) scroll.scrollTo(focusOffset.coerceIn(0, scroll.maxValue))
    }

    fun winnerOf(stage: Int, slot: Int): Int? = rounds[stage]?.lastOrNull()?.winner(slot)
    fun entrants(match: CupBoardMatch): Pair<Int?, Int?>? = when (match.stage) {
        1 -> if (match.slot < topQuarter) byeClubs[0] to byeClubs[1]
            else winnerOf(0, (match.slot - topQuarter) * 2) to winnerOf(0, (match.slot - topQuarter) * 2 + 1)
        2 -> winnerOf(1, match.slot * 2) to winnerOf(1, match.slot * 2 + 1)
        3 -> winnerOf(2, 0) to winnerOf(2, 1)
        else -> null
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width((rankCompetitionWidth * scale).dp).height((44 * scale).dp)) {
            HorizontalDivider(Modifier.align(Alignment.Center), color = FlowPurple, thickness = (1 * scale).dp)
            val markerX = (focus.x * rankCompetitionWidth / 1408).coerceIn(24, rankCompetitionWidth - 24)
            Box(Modifier.align(Alignment.CenterStart).offset(x = ((markerX - 21) * scale).dp)
                .size((42 * scale).dp).background(Color.White, CircleShape)
                .semantics { contentDescription = "Tu club · $status. Centrar el cuadro" }
                .clickable(role = Role.Button) { scope.launch { scroll.animateScrollTo(focusOffset.coerceIn(0, scroll.maxValue)) } },
                contentAlignment = Alignment.Center) {
                KiryxCrest(season.userClub.color, season.userClub.secondaryColor, null, Modifier.size((25 * scale).dp))
            }
        }
        if (focus.stage != 3) CupHeading(status.uppercase(), titleFont, scale, 19)
        if (twoLegs && focus.stage != 3) Text("IDA  ·  VUELTA", Modifier.padding(top = (5 * scale).dp),
            color = FlowMuted, fontSize = (11 * scale).sp, fontWeight = FontWeight.Bold)
        Box(Modifier.width((viewport * scale).dp).horizontalScroll(scroll).padding(horizontal = (boardInset * scale).dp)) {
            Box(Modifier.size((1408 * scale).dp, ((if (tournament == null) 368 else 394) * scale).dp)) {
                Canvas(Modifier.matchParentSize()) {
                    val unit = scale.dp.toPx()
                    fun connect(from: CupBoardMatch, to: CupBoardMatch) {
                        val direction = if (from.x < to.x) 1 else -1
                        val start = (from.x + direction * 80) * unit
                        val end = (to.x - direction * if (to.stage == 3) 158 else 80) * unit
                        val mid = (start + end) / 2
                        val y = from.y * unit
                        val targetY = to.y * unit
                        val color = FlowBorder
                        if (to.stage == 3) {
                            drawLine(color, Offset(start, y), Offset(end, y), unit)
                            return
                        }
                        drawLine(color, Offset(start, y), Offset(mid, y), unit)
                        drawLine(color, Offset(mid, y), Offset(mid, targetY), unit)
                        drawLine(color, Offset(mid, targetY), Offset(end, targetY), unit)
                    }
                    opening.forEach { connect(it, quarters[it.slot / 2 + topQuarter]) }
                    quarters.forEach { connect(it, semifinals[it.slot / 2]) }
                    semifinals.forEach { connect(it, finalMatch) }
                }
                matches.filter { it.stage < 3 }.forEach { match ->
                    val stage = rounds[match.stage]
                    val first = stage?.firstOrNull()
                    val second = stage?.getOrNull(1)
                    CupMatchCard(first?.fixtures?.getOrNull(match.slot), first?.results?.getOrNull(match.slot),
                        clubs, scale, Modifier.offset(((match.x - 80) * scale).dp, ((match.y - 32) * scale).dp)
                            .width((160 * scale).dp),
                        doubleMatch = twoLegs, secondResult = second?.results?.getOrNull(match.slot),
                        advancingClub = second?.winner(match.slot), entrants = entrants(match),
                        mirrored = match.x > finalMatch.x)
                }
                val final = rounds[3]?.firstOrNull()
                Column(Modifier.offset((546 * scale).dp, ((finalY - 100) * scale).dp).width((316 * scale).dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy((7 * scale).dp)) {
                    CupHeading(if (champion != null) "CAMPEÓN" else "FINAL", titleFont, scale, 19)
                    CupFinalBoard(final?.fixtures?.firstOrNull(), final?.results?.firstOrNull(), clubs, champion, trophy, scale,
                        entrants(finalMatch))
                }
            }
        }
    }
}

@Composable
private fun RankKopa(
    season: Season, kopa: CareerKopa, trophy: DrawableResource, scale: Float,
    knockoutsStarted: Boolean, showBracket: Boolean, onShowBracket: (Boolean) -> Unit
) {
    if (knockoutsStarted) {
        val tabWidth = rankCompetitionWidth * scale / 2
        val underline = (42 * scale).dp
        val indicator = animateDpAsState(
            (tabWidth / 2 + if (showBracket) tabWidth else 0f).dp - underline / 2,
            tween(200), label = "Pestaña de KOPA League"
        )
        Box(Modifier.width((rankCompetitionWidth * scale).dp)) {
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                listOf(false to "Tabla", true to "Eliminatorias").forEach { (bracket, label) ->
                    val active = showBracket == bracket
                    Box(
                        Modifier.weight(1f).heightIn(min = (36 * scale).dp)
                            .selectable(selected = active, role = Role.Tab) { onShowBracket(bracket) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, Modifier.padding(horizontal = (6 * scale).dp, vertical = (8 * scale).dp),
                            color = FlowPurple, fontSize = (14 * scale).sp, lineHeight = (18 * scale).sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomStart).offset { IntOffset(indicator.value.roundToPx(), 0) }
                .width(underline).height((2 * scale).dp).background(FlowPurple, CircleShape))
        }
    }
    val bracketVisible = knockoutsStarted && showBracket
    key(bracketVisible) {
        KopaReveal {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (bracketVisible) {
                    RankCupBracket(season, trophy, scale, kopa)
                } else {
                    val pending = kopa.pending
                    val heading = if (pending != null && pending.index < 6) "KOPA League · J${pending.index + 1}/6" else "KOPA League"
                    RankLeagueTable(heading, kopa.standings(), scale, qualifyingPlaces = 16)
                    Text("Los primeros 16 avanzan a octavos", color = FlowPurple, fontSize = (13 * scale).sp)
                }
            }
        }
    }
}

@Composable
private fun CupFinalBoard(
    fixture: Fixture?, result: CupResult?, clubs: Map<Int, Club>, champion: Club?,
    trophy: DrawableResource, scale: Float, entrants: Pair<Int?, Int?>?
) {
    champion?.let {
        Text(it.squad.team.name, Modifier.fullClubName(it.squad.team.name), color = FlowPurple,
            fontSize = (18 * scale).sp, textAlign = TextAlign.Center)
    }
    Image(painterResource(trophy), null, Modifier.size((70 * scale).dp), colorFilter = ColorFilter.tint(FlowPurple))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Top) {
        val finalists = listOf(fixture?.home ?: entrants?.first, fixture?.away ?: entrants?.second)
        finalists.forEachIndexed { index, clubId ->
            val club = clubId?.let(clubs::get)
            if (index == 1) Text(
                result?.score?.let { "${it.homeGoals}  ▪  ${it.awayGoals}" } ?: "–  ▪  –",
                Modifier.padding(top = (9 * scale).dp).width((80 * scale).dp), color = FlowPurple,
                fontSize = (22 * scale).sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center
            )
            Column(Modifier.width((94 * scale).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (club != null) KiryxCrest(club.color, club.secondaryColor, null, Modifier.size((42 * scale).dp))
                else Box(Modifier.size((42 * scale).dp).background(FlowPale, CircleShape))
                Text(club?.squad?.team?.name ?: "Por definir", Modifier.padding(top = (4 * scale).dp),
                    color = FlowPurple, fontSize = (12 * scale).sp, textAlign = TextAlign.Center, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (champion != null && clubId != champion.id) TextDecoration.LineThrough else TextDecoration.None)
            }
        }
    }
    if (result?.penaltiesWinner != null) Text("Definido por penales", color = FlowPurple, fontSize = (12 * scale).sp)
}

@Composable
private fun CupHeading(label: String, font: FontFamily, scale: Float, fontSize: Int = 23) {
    Text(label, color = FlowPurple, fontFamily = font, fontWeight = FontWeight.ExtraBold, fontSize = (fontSize * scale).sp)
}

@Composable
private fun CupMatchCard(
    fixture: Fixture?,
    result: CupResult?,
    clubs: Map<Int, Club>,
    scale: Float,
    modifier: Modifier = Modifier.fillMaxWidth(),
    doubleMatch: Boolean = false,
    secondResult: CupResult? = null,
    advancingClub: Int? = null,
    entrants: Pair<Int?, Int?>? = null,
    mirrored: Boolean = false
) {
    val winner = if (doubleMatch) advancingClub else fixture?.let { result?.winner(it) }
    val shape = RoundedCornerShape((11 * scale).dp)
    Column(
        modifier.clip(shape).background(Color(0xFFF6F3FF))
            .then(if (fixture?.involvesUser == true || entrants?.first == 0 || entrants?.second == 0) Modifier.border((1 * scale).dp, FlowMuted, shape) else Modifier)
            .heightIn(min = (56 * scale).dp)
            .padding(horizontal = (8 * scale).dp, vertical = (6 * scale).dp),
        verticalArrangement = Arrangement.Center
    ) {
        repeat(2) { side ->
            val clubId = if (side == 0) fixture?.home ?: entrants?.first else fixture?.away ?: entrants?.second
            val club = clubId?.let(clubs::get)
            val goals = result?.score?.let { if (side == 0) it.homeGoals else it.awayGoals }
            val eliminated = winner != null && club?.id != winner
            val returnGoals = secondResult?.score?.let { if (side == 0) it.awayGoals else it.homeGoals }
            val crest: @Composable () -> Unit = {
                if (club != null) KiryxCrest(club.color, club.secondaryColor, null, Modifier.size((16 * scale).dp))
            }
            val scores: @Composable () -> Unit = {
                Text(goals?.toString() ?: "–", color = FlowPurple, fontSize = (13 * scale).sp, fontWeight = FontWeight.Bold)
                if (doubleMatch) Text(returnGoals?.toString() ?: "–", color = FlowPurple,
                    fontSize = (13 * scale).sp, fontWeight = FontWeight.Bold)
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = (22 * scale).dp),
                horizontalArrangement = Arrangement.spacedBy((5 * scale).dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (mirrored) scores() else crest()
                Text(
                    club?.squad?.team?.name?.let(::cardClubName) ?: "Por definir",
                    Modifier.fullClubName(club?.squad?.team?.name ?: "Por definir").weight(1f), color = if (club == null || eliminated) FlowMuted else FlowPurple,
                    fontSize = (12 * scale).sp, lineHeight = (15 * scale).sp,
                    fontWeight = if (club != null && club.id == winner) FontWeight.Bold else FontWeight.Normal,
                    textDecoration = if (eliminated) TextDecoration.LineThrough else TextDecoration.None,
                    textAlign = if (mirrored) TextAlign.End else TextAlign.Start,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (mirrored) crest() else scores()
            }
        }
        if ((if (doubleMatch) secondResult else result)?.penaltiesWinner != null) {
            Text("Por penales", color = FlowPurple, fontSize = (10 * scale).sp, lineHeight = (13 * scale).sp)
        }
    }
}

private fun rankLeagueTrophy(leagueId: String?): DrawableResource = when (leagueId) {
    "spain" -> Res.drawable.kopa_spain_league_trophy
    "anglo" -> Res.drawable.kopa_anglo_league_trophy
    "germa" -> Res.drawable.kopa_germa_league_trophy
    "calcio" -> Res.drawable.kopa_calcio_league_trophy
    "jogo" -> Res.drawable.kopa_jogo_league_trophy
    else -> Res.drawable.kopa_football
}

private fun rankCupTrophy(leagueId: String?): DrawableResource = when (leagueId) {
    "spain" -> Res.drawable.kopa_spain_cup_trophy
    "anglo" -> Res.drawable.kopa_anglo_cup_trophy
    "germa" -> Res.drawable.kopa_germa_cup_trophy
    "calcio" -> Res.drawable.kopa_calcio_cup_trophy
    "jogo" -> Res.drawable.kopa_jogo_cup_trophy
    else -> Res.drawable.kopa_football
}

internal fun matchCompetitionTrophy(season: Season): DrawableResource {
    val fixture = season.next
    return when {
        fixture?.kopaStage != null -> Res.drawable.kopa_championship_trophy
        fixture?.cupStage != null -> rankCupTrophy(season.leagueId)
        else -> rankLeagueTrophy(season.leagueId)
    }
}
