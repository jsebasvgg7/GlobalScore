package me.globalscore.game.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.game.generated.resources.*
import kotlinx.coroutines.launch
import me.globalscore.game.career.*
import me.globalscore.game.presentation.*
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.painterResource

@Composable
fun KopaCalendarScreen(controller: MatchController, cloud: CareerCloudController, onProfile: () -> Unit, onSettings: () -> Unit, onExit: () -> Unit,
    onClub: () -> Unit, onTeam: () -> Unit, onRank: () -> Unit, onTrade: () -> Unit) {
    val season = controller.season ?: return
    val initialMonth = CareerCalendar.currentMonth(season)
    var year by rememberSaveable(season.id) { mutableIntStateOf(initialMonth.year) }
    var monthNumber by rememberSaveable(season.id) { mutableIntStateOf(initialMonth.month) }
    val month = CareerMonth(year, monthNumber)
    val fixtures = CareerCalendar.fixtures(season, month)
    val results = remember(season) { CareerCalendar.results(season) }
    val (played, pending) = fixtures.partition { it.id in results }
    val matchesByDay = fixtures.associateBy { CareerCalendar.date(season, it).day }
    var focusedId by rememberSaveable(season.id, year, monthNumber) { mutableStateOf((pending.firstOrNull() ?: played.lastOrNull())?.id) }
    var scrollToMatch by remember(season.id, month) { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable(season.id, year, monthNumber) { mutableStateOf(false) }
    var selectedDay by rememberSaveable(season.id, year, monthNumber) { mutableStateOf<Int?>(null) }
    val standings = CareerRules.standings(season)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val enabled = !controller.busy && !controller.externalBusy && controller.error == null
    val title = FontFamily(Font(Res.font.outfit, FontWeight.ExtraBold))
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val navigation = careerNavigationGeometry(maxWidth, maxHeight)
        val scale = minOf(maxWidth.value / 402f, maxHeight.value / 930f)
        Column(Modifier.fillMaxSize().padding(bottom = navigation.reservedHeight).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size((402 * scale).dp, (100 * scale).dp)) {
                FlowHeader(cloud.trainerName, scale, true, onProfile, onSettings, onExit, enabled)
            }
            Box(Modifier.size((350 * scale).dp, (88 * scale).dp)) {
                Column(Modifier.align(Alignment.Center).offset(y = (10 * scale).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(month.title, color = FlowPurple, fontFamily = title, fontWeight = FontWeight.ExtraBold,
                        fontSize = (30 * scale).sp, lineHeight = (36 * scale).sp)
                    Text("$year", color = FlowMuted, fontSize = (20 * scale).sp, lineHeight = (25 * scale).sp)
                }
                listOf(-1, 1).forEach { direction ->
                    val available = if (direction < 0) year > 1 || monthNumber > 1 else year < 9999 || monthNumber < 12
                    Box(Modifier.align(if (direction < 0) Alignment.CenterStart else Alignment.CenterEnd)
                        .offset(y = (10 * scale).dp).padding(horizontal = (22 * scale).dp).size((30 * scale).dp).clip(CircleShape).background(FlowPale)
                        .semantics { contentDescription = if (direction < 0) "Mes anterior" else "Mes siguiente" }
                        .clickable(available, role = Role.Button) {
                            val next = month.shifted(direction)
                            year = next.year
                            monthNumber = next.month
                        }, contentAlignment = Alignment.Center) {
                        FlowIcon(Res.drawable.kopa_arrow, null, Modifier.size((15 * scale).dp).rotate(if (direction < 0) 180f else 0f), FlowPurple)
                    }
                }
            }
            Spacer(Modifier.height((18 * scale).dp))
            Column(Modifier.width((350 * scale).dp).clip(RoundedCornerShape((11 * scale).dp)).background(Color(0xFFFBFAFF))
                .border((1 * scale).dp, Color(0xFFCBC4FF), RoundedCornerShape((11 * scale).dp)).padding((10 * scale).dp)) {
                Row(Modifier.fillMaxWidth().height((44 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("D", "L", "M", "M", "J", "V", "S").forEach {
                        Text(it, Modifier.weight(1f), color = FlowMuted, fontSize = (18 * scale).sp,
                            lineHeight = (23 * scale).sp, textAlign = TextAlign.Center)
                    }
                }
                month.cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth().height((54 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                        week.forEach { day ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                if (day != null) {
                                    val fixture = matchesByDay[day]
                                    val result = fixture?.let { results[it.id]?.score }
                                    val marked = fixture != null
                                    val chosen = selectedDay == day
                                    val date = CareerDate(year, monthNumber, day)
                                    Box(Modifier.size((38 * scale).dp).clip(CircleShape)
                                        .background(if (marked) FlowPurple else if (chosen) FlowPale else Color.Transparent)
                                        .then(if (marked || chosen) Modifier.border((1 * scale).dp, FlowPurple, CircleShape) else Modifier)
                                        .semantics { selected = chosen; contentDescription = when {
                                            result != null -> "${date.label}, resultado ${result.homeGoals} a ${result.awayGoals}"
                                            marked -> "${date.label}, día de partido"
                                            else -> date.label
                                        } }
                                        .clickable(role = Role.Button) {
                                            selectedDay = day
                                            focusedId = fixture?.id
                                            expanded = false
                                            scrollToMatch = fixture?.id
                                        }, contentAlignment = Alignment.Center) {
                                        if (marked) Box(Modifier.fillMaxSize().padding((2 * scale).dp).border((1 * scale).dp, Color.White, CircleShape))
                                        Text("$day", color = if (marked) Color.White else FlowPurple, fontSize = (18 * scale).sp,
                                            lineHeight = (23 * scale).sp, fontWeight = if (marked) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val sections = listOf("PRÓX. PARTIDOS" to pending, "PARTIDOS JUGADOS" to played)
            if (fixtures.isEmpty()) {
                Text("No hay partidos este mes.", Modifier.width((350 * scale).dp).padding(vertical = (18 * scale).dp),
                    color = FlowMuted, fontSize = (15 * scale).sp, textAlign = TextAlign.Center)
            }
            sections.filter { it.second.isNotEmpty() }.forEach { (heading, matches) ->
                Text(heading, Modifier.width((330 * scale).dp).padding(top = (20 * scale).dp, bottom = (9 * scale).dp),
                    color = FlowPurple, fontFamily = title, fontWeight = FontWeight.ExtraBold, fontSize = (16 * scale).sp, lineHeight = (20 * scale).sp)
                matches.forEach { fixture ->
                    key(fixture.id) {
                        val requester = remember { BringIntoViewRequester() }
                        Box(Modifier.bringIntoViewRequester(requester)) {
                            CalendarMatchCard(season, fixture, results[fixture.id], standings, fixture.id == focusedId, expanded && fixture.id == focusedId, scale) {
                                expanded = if (fixture.id == focusedId) !expanded else true
                                focusedId = fixture.id
                                selectedDay = CareerCalendar.date(season, fixture).day
                            }
                        }
                        LaunchedEffect(scrollToMatch) {
                            if (scrollToMatch == fixture.id) {
                                requester.bringIntoView()
                                scrollToMatch = null
                            }
                        }
                    }
                    Spacer(Modifier.height((6 * scale).dp))
                }
            }
            controller.error?.let {
                Text(it, Modifier.padding((16 * scale).dp), color = FlowPurple)
                TextButton(controller::retry, enabled = !controller.busy) { Text("Reintentar", color = FlowPurple) }
            }
            Spacer(Modifier.height((20 * scale).dp))
        }
        CareerNavigationDock(3, { index ->
                when (index) {
                    0 -> onClub()
                    1 -> onTeam()
                    2 -> onRank()
                    3 -> Unit
                    else -> onTrade()
                }
            }, navigation, enabled)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = navigation.reservedHeight))
    }
}

@Composable
private fun CalendarMatchCard(season: Season, fixture: Fixture, result: CupResult?, standings: List<Standing>, chosen: Boolean,
    expanded: Boolean, scale: Float, onClick: () -> Unit) {
    val tournament = season.kopa.takeIf { fixture.kopaStage != null }
    val clubs = tournament?.clubs ?: season.clubs
    val positions = tournament?.standings() ?: standings
    val roundLabel = fixture.takeIf { it.kopaStage != null }?.let { CareerKopa.label(it) }
        ?: fixture.takeIf { it.cupStage != null }?.let(CareerCup.Companion::label) ?: "Jornada ${fixture.round + 1}"
    val home = clubs.first { it.id == fixture.home }
    val away = clubs.first { it.id == fixture.away }
    val score = result?.score?.let { "${it.homeGoals}–${it.awayGoals}" }
    val penalties = result?.penaltiesWinner?.let { winner ->
        "${clubs.first { it.id == winner }.squad.team.name} por penales"
    }
    val date = CareerCalendar.date(season, fixture)
    val foreground = if (chosen) Color.White else FlowPurple
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, tween(420), label = "calendar-card-flip")
    val backVisible = rotation >= 90f
    val density = LocalDensity.current.density
    val shape = CareerTicketShape(11 * scale, 6 * scale)
    Box(Modifier.size((350 * scale).dp, (70 * scale).dp).graphicsLayer {
            rotationY = if (backVisible) rotation - 180f else rotation
            cameraDistance = 14f * density
        }.clip(shape).background(if (chosen) FlowPurple else Color(0xFFFBFAFF))
        .border((1 * scale).dp, Color(0xFFCBC4FF), shape)
        .semantics {
            selected = chosen
            contentDescription = listOfNotNull(date.label, "${home.squad.team.name} contra ${away.squad.team.name}",
                roundLabel, score?.let { "Marcador final $it" }, penalties).joinToString(", ")
        }
        .clickable(role = Role.Button, onClick = onClick)) {
        val seam = if (backVisible) 142 else 134
        if (backVisible || result == null) Box(Modifier.offset((seam * scale).dp, (10 * scale).dp).size((1 * scale).dp, (50 * scale).dp).background(if (chosen) Color.White.copy(alpha = .55f) else Color(0xFFCBC4FF)))
        if (backVisible) {
            val trophy = if (tournament != null) Res.drawable.kopa_championship_trophy else when (season.leagueId) {
                "spain" -> if (fixture.cupStage != null) Res.drawable.kopa_spain_cup_trophy else Res.drawable.kopa_spain_league_trophy
                "anglo" -> if (fixture.cupStage != null) Res.drawable.kopa_anglo_cup_trophy else Res.drawable.kopa_anglo_league_trophy
                "germa" -> if (fixture.cupStage != null) Res.drawable.kopa_germa_cup_trophy else Res.drawable.kopa_germa_league_trophy
                "calcio" -> if (fixture.cupStage != null) Res.drawable.kopa_calcio_cup_trophy else Res.drawable.kopa_calcio_league_trophy
                "jogo" -> if (fixture.cupStage != null) Res.drawable.kopa_jogo_cup_trophy else Res.drawable.kopa_jogo_league_trophy
                else -> Res.drawable.kopa_football
            }
            Text(if (tournament != null) "KOPA\nLeague" else if (fixture.cupStage != null) season.cupName else season.leagueName?.replace(" League", "\nLeague") ?: "Liga\nKOPA",
                Modifier.offset((18 * scale).dp, (15 * scale).dp).width((69 * scale).dp), color = foreground,
                fontSize = (18 * scale).sp, lineHeight = (20 * scale).sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Image(painterResource(trophy), null, Modifier.offset((86 * scale).dp, (5 * scale).dp).size((49 * scale).dp, (60 * scale).dp),
                colorFilter = ColorFilter.tint(foreground))
            Column(Modifier.offset((155 * scale).dp, (11 * scale).dp).width((179 * scale).dp)) {
                Text(roundLabel, color = foreground, fontSize = (if (roundLabel.length > 16) 15 else 18).times(scale).sp,
                    lineHeight = (20 * scale).sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(score?.let { "Final · $it" } ?: "${positions.first { it.club.id == home.id }.rank}.° vs ${positions.first { it.club.id == away.id }.rank}.°",
                    color = foreground, fontSize = (15 * scale).sp, lineHeight = (20 * scale).sp)
                if (penalties != null) Text(penalties, color = foreground, fontSize = (11 * scale).sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else if (result != null) {
            Row(Modifier.fillMaxSize().padding(horizontal = (15 * scale).dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size((116 * scale).dp, (54 * scale).dp)) {
                    CalendarVersus(foreground, scale, Modifier.align(Alignment.Center))
                    listOf(home, away).forEachIndexed { index, club ->
                        val outline = if (chosen || !isLightCrest(club.color) && !isLightCrest(club.secondaryColor)) Color.White else Color(0xFF242424)
                        KiryxCrest(club.color, club.secondaryColor, null,
                            Modifier.align(if (index == 0) Alignment.TopStart else Alignment.BottomEnd)
                                .padding(horizontal = (8 * scale).dp, vertical = (4 * scale).dp)
                                .size((30 * scale).dp, (34 * scale).dp),
                            outlineWidth = (.7f * scale).dp, outlineColor = outline)
                    }
                }
                Box(Modifier.padding(start = (6 * scale).dp, end = (13 * scale).dp)
                    .size((1 * scale).dp, (40 * scale).dp).background(foreground.copy(alpha = .30f)))
                Column(Modifier.weight(1f)) {
                    listOf(home to result.score.homeGoals, away to result.score.awayGoals).forEach { (club, goals) ->
                        Row(Modifier.fillMaxWidth().heightIn(min = (19 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(club.squad.team.name, Modifier.weight(1f).fullClubName(club.squad.team.name),
                                color = foreground, fontSize = (14 * scale).sp, lineHeight = (17 * scale).sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("$goals", Modifier.width((28 * scale).dp).offset(y = (5 * scale).dp), color = foreground,
                                fontSize = (17 * scale).sp, lineHeight = (20 * scale).sp,
                                fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                        }
                    }
                    Text(date.label, color = foreground.copy(alpha = .77f), fontSize = (10 * scale).sp, lineHeight = (12 * scale).sp)
                }
            }
        } else {
            val outline = (.7f * scale).dp
            val homeOutline = if (chosen) Color.White else if (isLightCrest(home.color) || isLightCrest(home.secondaryColor)) Color(0xFF242424) else Color.White
            val awayOutline = if (chosen) Color.White else if (isLightCrest(away.color) || isLightCrest(away.secondaryColor)) Color(0xFF242424) else Color.White
            KiryxCrest(home.color, home.secondaryColor, null,
                Modifier.offset((20 * scale).dp, (14 * scale).dp).size((30 * scale).dp, (36 * scale).dp),
                outlineWidth = outline, outlineColor = homeOutline)
            KiryxCrest(away.color, away.secondaryColor, null,
                Modifier.offset((80 * scale).dp, (25 * scale).dp).size((30 * scale).dp, (36 * scale).dp),
                outlineWidth = outline, outlineColor = awayOutline)
            CalendarVersus(foreground, scale, Modifier.offset((49 * scale).dp, (11 * scale).dp))
            Column(Modifier.offset((152 * scale).dp, (13 * scale).dp).width((185 * scale).dp)) {
                Text(date.label, color = foreground, fontSize = (20 * scale).sp, lineHeight = (24 * scale).sp, fontWeight = FontWeight.Bold)
                Text("${home.squad.team.name} - ${away.squad.team.name}",
                    Modifier.fullClubName("${home.squad.team.name} - ${away.squad.team.name}"), color = foreground, fontSize = (15 * scale).sp,
                    lineHeight = (19 * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}


@Composable
private fun CalendarVersus(color: Color, scale: Float, modifier: Modifier) {
    Box(modifier.size((32 * scale).dp, (48 * scale).dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            fun point(fraction: Float) = Offset(size.width * fraction, size.height * (1f - fraction))
            val stroke = (.7f * scale).dp.toPx()
            drawLine(color, point(0f), point(.32f), stroke)
            drawLine(color, point(.68f), point(1f), stroke)
        }
        Text("vs", color = color, fontSize = (10 * scale).sp, lineHeight = (13 * scale).sp)
    }
}

private fun isLightCrest(color: Int): Boolean {
    val red = (color ushr 16) and 255
    val green = (color ushr 8) and 255
    val blue = color and 255
    return red >= 220 && green >= 220 && blue >= 220
}
