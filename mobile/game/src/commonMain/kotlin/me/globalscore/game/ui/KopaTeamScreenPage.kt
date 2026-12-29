package me.globalscore.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.game.generated.resources.*
import kotlinx.coroutines.launch
import me.globalscore.game.career.CareerRules
import me.globalscore.game.career.MarketRules
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.domain.*
import me.globalscore.game.presentation.*
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.painterResource
import kotlin.math.min

@Composable
fun KopaTeamPage(controller: MatchController, cloud: CareerCloudController, catalog: KopaCatalog?, onProfile: () -> Unit, onSettings: () -> Unit, onExit: () -> Unit, onPlay: () -> Unit, onRank: () -> Unit, onCalendar: () -> Unit, onTrade: () -> Unit) {
    val season = controller.season ?: return
    val squad = controller.preparation
    val own = catalog?.teams?.firstOrNull { it.id == season.userClub.teamId }
    val fixture = season.next
    val opposingClub = fixture?.let { match ->
        season.matchClubs.first { it.id == if (match.home == 0) match.away else match.home }
    }
    val opposing = catalog?.teams?.firstOrNull { it.id == opposingClub?.teamId }
    val primary = own?.primary ?: season.userClub.color
    val secondary = own?.secondary ?: season.userClub.secondaryColor
    val competitionIcon = matchCompetitionTrophy(season)
    val enabled = !controller.busy && !controller.externalBusy && controller.error == null
    val editable = enabled && fixture != null
    var tab by rememberSaveable(season.id) { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var selectedPlayer by rememberSaveable(season.id, season.round) { mutableStateOf<Int?>(null) }
    val onPlayerTap: (Int) -> Unit = tap@{ id ->
        if (!editable) return@tap
        val current = controller.preparation
        if (current.team.players.none { it.id == id } || id in current.retired) return@tap
        val first = selectedPlayer
        if (first == id) {
            selectedPlayer = null
            return@tap
        }
        if (first == null || current.team.players.none { it.id == first }) {
            selectedPlayer = id
            tab = 0
            return@tap
        }
        val firstSlot = current.lineup.indexOf(first)
        val secondSlot = current.lineup.indexOf(id)
        val firstKeeper = current.team.player(first).position == Position.GK
        val secondKeeper = current.team.player(id).position == Position.GK
        if ((firstSlot >= 0 || secondSlot >= 0) && firstKeeper != secondKeeper) {
            scope.launch { snackbar.showSnackbar("El portero solo puede intercambiarse con otro portero.") }
        } else if (controller.swapPreparation(first, id)) selectedPlayer = null
    }
    Box(Modifier.fillMaxSize().background(Color.White)) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
            val navigation = careerNavigationGeometry(maxWidth, maxHeight)
            val scale = min(maxWidth.value / 402f, maxHeight.value / 930f)
            Box(Modifier.size((402 * scale).dp, (930 * scale).dp)) {
                FlowHeader(cloud.trainerName, scale, true, onProfile, onSettings, onExit, enabled)
                Text(if (fixture == null) "TEMPORADA FINALIZADA" else if (fixture.cupStage != null || fixture.kopaStage != null) season.nextRoundLabel.uppercase() else "JORNADA ${season.round + 1}", Modifier.offset(y = (106 * scale).dp).fillMaxWidth(), color = FlowPurple,
                    fontSize = (19 * scale).sp, lineHeight = (25 * scale).sp, fontFamily = FontFamily(Font(Res.font.outfit, FontWeight.ExtraBold)), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                if (opposingClub == null) {
                    TeamSeasonSummary(squad, primary, secondary, season.seasonLabel, scale)
                } else {
                    TeamFixtureCard(
                        squad, primary, secondary, opposingClub.squad,
                        opposing?.primary ?: opposingClub.color, opposing?.secondary ?: opposingClub.secondaryColor,
                        scale, Modifier.offset((31 * scale).dp, (141 * scale).dp)
                    )
                    val playShape = RoundedCornerShape((12 * scale).dp)
                    val playPress = remember { MutableInteractionSource() }
                    Box(Modifier.offset((271 * scale).dp, (141 * scale).dp).size((100 * scale).dp)
                        .kopaPressFeedback(playPress).clip(playShape)
                        .background(FlowPurple).border((1 * scale).dp, FlowMuted, playShape)
                        .semantics { contentDescription = "Jugar partido" }
                        .clickable(interactionSource = playPress, enabled = editable, role = Role.Button, onClick = onPlay)) {
                        Text("Jugar", Modifier.offset((12 * scale).dp, (10 * scale).dp), color = Color.White, fontSize = (20 * scale).sp,
                            lineHeight = (25 * scale).sp, fontWeight = FontWeight.Bold)
                        Image(painterResource(competitionIcon), "Trofeo de ${season.nextCompetition}",
                            Modifier.offset((6 * scale).dp, (34 * scale).dp).size((68 * scale).dp, (84 * scale).dp), contentScale = ContentScale.FillWidth, colorFilter = ColorFilter.tint(Color.White))
                        Box(Modifier.align(Alignment.BottomEnd).padding((6 * scale).dp).size((25 * scale).dp).background(Color.White.copy(alpha = .14f), CircleShape), contentAlignment = Alignment.Center) {
                            FlowIcon(Res.drawable.kopa_arrow, null, Modifier.size((14 * scale).dp), Color.White)
                        }
                    }
                }
                Box(Modifier.offset((44 * scale).dp, (269 * scale).dp).size((134 * scale).dp, (1 * scale).dp).background(FlowMuted))
                Box(Modifier.offset((222 * scale).dp, (269 * scale).dp).size((134 * scale).dp, (1 * scale).dp).background(FlowMuted))
                Box(Modifier.offset((179 * scale).dp, (263 * scale).dp).size((44 * scale).dp, (12 * scale).dp),
                    contentAlignment = Alignment.Center) {
                    if (controller.busy) {
                        KopaLoadingDots(Modifier.semantics {
                            contentDescription = "Guardando plantilla"
                            liveRegion = LiveRegionMode.Polite
                            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                        }, scale)
                    } else {
                        Image(painterResource(competitionIcon), null, Modifier.size((12 * scale).dp),
                            colorFilter = ColorFilter.tint(FlowMuted))
                    }
                }
                Text("TEAM · ${squad.formation.label.replace('–', '-')} · ${squad.tactic.label.uppercase()}", Modifier.offset(y = (289 * scale).dp).fillMaxWidth(), color = FlowPurple, fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                val pitch = painterResource(Res.drawable.kopa_team_pitch)
                Image(pitch, null, Modifier.offset((34 * scale).dp, (324 * scale).dp).size((334 * scale).dp, (251 * scale).dp), colorFilter = ColorFilter.tint(Color(0xFF83877F)))
                Image(pitch, "Cancha y alineación ${squad.formation.label}", Modifier.offset((34 * scale).dp, (319 * scale).dp).size((334 * scale).dp, (251 * scale).dp))
                val locations = formationLocations(squad.formation)
                locations.forEachIndexed { slot, (x, y) ->
                    val player = squad.team.player(squad.lineup[slot])
                    val keeper = slot == 0
                    val role = squad.formation.positions[slot]
                    Box(Modifier.offset(((201 + x * (220 + y * 72) - 17) * scale).dp, ((319 + y * 251 - 20) * scale).dp).size((34 * scale).dp, (40 * scale).dp)
                        .semantics { contentDescription = "${player.name}, dorsal ${player.number}, ${positionLabel(player.position)}, puesto ${positionLabel(role)}, media efectiva ${squad.matchRating(slot)}, media natural ${player.rating}, base ${player.baseRating}, proyección ${player.projection}"; selected = selectedPlayer == player.id }
                        .clickable(editable, role = Role.Button) { onPlayerTap(player.id) }) {
                        PitchPlayer(if (keeper) 0xFF41CBD4.toInt() else primary, if (keeper) 0xFF41CBD4.toInt() else secondary, Modifier.fillMaxSize())
                        Column(Modifier.offset((-21 * scale).dp, (6 * scale).dp).width((19 * scale).dp), horizontalAlignment = Alignment.End) {
                            Text("${player.number}.", color = Color.White, fontSize = (10 * scale).sp, lineHeight = (11 * scale).sp)
                            Text(positionLabel(player.position), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (10 * scale).sp, lineHeight = (11 * scale).sp)
                        }
                        PlayerRating(squad.matchRating(slot), scale, Modifier.offset((37 * scale).dp, (9 * scale).dp),
                            energy = squad.energy.getValue(player.id))
                        if (selectedPlayer == player.id) SelectionMarker(scale, Modifier.align(Alignment.TopCenter).offset(y = (-9 * scale).dp), FlowMuted)
                    }
                    Text(playerDisplayName(player.name),
                        Modifier.offset(((201 + x * (220 + y * 72) - 40) * scale).dp, ((319 + y * 251 + 22) * scale).dp).width((80 * scale).dp),
                        color = Color.White, fontSize = (9 * scale).sp, lineHeight = (10 * scale).sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
                Row(Modifier.offset((41 * scale).dp, (590 * scale).dp).size((320 * scale).dp, (34 * scale).dp).clip(RoundedCornerShape((11 * scale).dp)).background(FlowPale.copy(alpha = .5f)).border((1 * scale).dp, FlowBorder, RoundedCornerShape((11 * scale).dp))) {
                    listOf("Plantilla", "Formación", "Mentalidad").forEachIndexed { index, title ->
                        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape((10 * scale).dp)).background(if (tab == index) FlowPurple else Color.Transparent).clickable(enabled) { tab = index }, contentAlignment = Alignment.Center) {
                            Text(title, color = if (tab == index) Color.White else FlowPurple, fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp, fontWeight = if (tab == index) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
                when (tab) {
                    0 -> Bench(squad, primary, secondary, scale, selectedPlayer, editable, onPlayerTap)
                    1 -> FormationChoices(squad.formation, editable, controller::formation, scale)
                    else -> MentalityChoices(squad.tactic, editable, controller::tactic, scale)
                }
                if (controller.error != null) Column(Modifier.offset((32 * scale).dp, (770 * scale).dp).size((338 * scale).dp, (72 * scale).dp).background(Color.White).verticalScroll(rememberScrollState())) { SaveStatus(controller) }
            }
            CareerNavigationDock(1, { index ->
                    when (index) {
                        0 -> controller.club()
                        1 -> Unit
                        2 -> onRank()
                        3 -> onCalendar()
                        else -> onTrade()
                    }
                }, navigation, enabled)

        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing))
    }
}

internal fun positionLabel(position: Position) = when (position) { Position.GK -> "PT"; Position.DEF -> "DF"; Position.MID -> "MC"; Position.ATT -> "DC" }

internal fun formationLocations(formation: Formation): List<Pair<Float, Float>> = buildList {
    add(0f to .82f)
    formation.lines.forEachIndexed { row, count -> repeat(count) { column -> add(((column + .5f) / count - .5f) to (.60f - row * .235f)) } }
}

@Composable
internal fun TeamFixtureCard(
    squad: Squad, primary: Int, secondary: Int,
    rival: Squad, rivalPrimary: Int, rivalSecondary: Int, scale: Float, modifier: Modifier
) {
    val shape = RoundedCornerShape((12 * scale).dp)
    Box(
        modifier.size((228 * scale).dp, (100 * scale).dp)
            .background(Color(0xFFF6F3FF), shape).border((1 * scale).dp, FlowPurple, shape),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.matchParentSize().padding((2 * scale).dp)
            .border((.7f * scale).dp, FlowPurple, RoundedCornerShape((10 * scale).dp)))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = (12 * scale).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeamFixtureSide(squad, primary, secondary, scale)
            Column(
                Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy((3 * scale).dp)
            ) {
                TeamFixtureName(squad.team.name, scale)
                Row(Modifier.fillMaxWidth().padding(horizontal = (4 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(Modifier.weight(1f), color = FlowMuted)
                    Text("VS", Modifier.padding(horizontal = (4 * scale).dp), color = FlowMuted,
                        fontSize = (10 * scale).sp, lineHeight = (12 * scale).sp)
                    HorizontalDivider(Modifier.weight(1f), color = FlowMuted)
                }
                TeamFixtureName(rival.team.name, scale)
            }
            TeamFixtureSide(rival, rivalPrimary, rivalSecondary, scale)
        }
    }
}

@Composable
internal fun TeamSeasonSummary(squad: Squad, primary: Int, secondary: Int, seasonLabel: String, scale: Float) {
    val shape = RoundedCornerShape((12 * scale).dp)
    Box(Modifier.offset((31 * scale).dp, (141 * scale).dp).size((340 * scale).dp, (100 * scale).dp)
        .background(Color(0xFFF6F3FF), shape).border((1 * scale).dp, FlowPurple, shape)) {
        Box(Modifier.matchParentSize().padding((2 * scale).dp)
            .border((.7f * scale).dp, FlowPurple, RoundedCornerShape((10 * scale).dp)))
        Row(
            Modifier.fillMaxSize().padding(horizontal = (16 * scale).dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((13 * scale).dp)
        ) {
            KiryxCrest(primary, secondary, null, Modifier.size((46 * scale).dp, (50 * scale).dp),
                outlineWidth = (.5f * scale).dp, eyeOutlineWidth = 0.dp, outlineColor = FlowBorder)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy((4 * scale).dp)) {
                Text(squad.team.name, color = FlowPurple,
                    fontSize = (22 * scale).sp, lineHeight = (25 * scale).sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("Temporada $seasonLabel", color = FlowPurple, fontSize = (12 * scale).sp,
                    lineHeight = (16 * scale).sp, maxLines = 1)
            }
            Column(
                Modifier.width((77 * scale).dp).clip(RoundedCornerShape((9 * scale).dp))
                    .background(FlowPurple).padding(vertical = (7 * scale).dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(squad.rating.toString(), color = Color.White, fontSize = (26 * scale).sp,
                    lineHeight = (29 * scale).sp, fontWeight = FontWeight.Bold)
                Text("Media final", color = Color.White, fontSize = (11 * scale).sp, lineHeight = (14 * scale).sp)
            }
        }
    }
}

@Composable
private fun TeamFixtureSide(squad: Squad, primary: Int, secondary: Int, scale: Float) {
    Column(Modifier.width((43 * scale).dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy((4 * scale).dp)) {
        KiryxCrest(primary, secondary, null, Modifier.size((31 * scale).dp, (34 * scale).dp),
            outlineWidth = (.5f * scale).dp, eyeOutlineWidth = 0.dp, outlineColor = FlowBorder)
        Text(squad.rating.toString(), Modifier.semantics { contentDescription = "Media de ${squad.team.name}: ${squad.rating}" },
            color = FlowPurple, fontSize = (21 * scale).sp, lineHeight = (24 * scale).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TeamFixtureName(name: String, scale: Float, modifier: Modifier = Modifier) {
    Text(cardClubName(name), modifier.fullClubName(name), color = FlowPurple,
        fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp, letterSpacing = 0.sp,
        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun PitchPlayer(primary: Int, secondary: Int, modifier: Modifier) {
    val body = painterResource(Res.drawable.kopa_player_body)
    val eyes = painterResource(Res.drawable.kopa_player_eyes)
    Canvas(modifier) {
        with(body) { draw(size = size, colorFilter = ColorFilter.tint(Color(primary))) }
        clipRect(left = size.width / 2) { with(body) { draw(size = size, colorFilter = ColorFilter.tint(Color(secondary))) } }
        with(eyes) { draw(size = size, colorFilter = ColorFilter.tint(Color.Black)) }
    }
}

@Composable
private fun SelectionMarker(scale: Float, modifier: Modifier, color: Color = FlowPurple) {
    Canvas(modifier.size((8 * scale).dp, (6 * scale).dp)) {
        val triangle = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width / 2, size.height)
            close()
        }
        drawPath(triangle, color)
    }
}

@Composable
private fun BoxScope.Bench(squad: Squad, primary: Int, secondary: Int, scale: Float, selectedId: Int?, enabled: Boolean, onSelect: (Int) -> Unit) {
    val bench = squad.bench
    val shape = RoundedCornerShape((12 * scale).dp)
    Column(
        Modifier.offset((32 * scale).dp, (638 * scale).dp).size((339 * scale).dp, (198 * scale).dp)
            .clip(shape).background(FlowPale.copy(alpha = .5f)).border((1 * scale).dp, FlowBorder, shape)
            .padding(horizontal = (12 * scale).dp)
    ) {
        Text(
            "Banco · ${bench.size}/${MarketRules.maxBenchPlayers}",
            Modifier.fillMaxWidth().padding(top = (6 * scale).dp, bottom = (4 * scale).dp),
            color = FlowPurple, fontSize = (11 * scale).sp,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
        )
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(top = (7 * scale).dp, bottom = (8 * scale).dp),
            verticalArrangement = Arrangement.spacedBy((10 * scale).dp)
        ) {
            bench.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { player ->
                        val keeper = player.position == Position.GK
                        Column(
                            Modifier.weight(1f).semantics {
                                selected = selectedId == player.id
                                contentDescription = "${player.name}, dorsal ${player.number}, ${positionLabel(player.position)}, media ${squad.benchRating(player)}, media natural ${player.rating}, base ${player.baseRating}, proyección ${player.projection}"
                            }.clickable(enabled, role = Role.Button) { onSelect(player.id) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(Modifier.size((72 * scale).dp, (36 * scale).dp)) {
                                Text("${player.number}.\n${positionLabel(player.position)}", Modifier.align(Alignment.CenterStart), color = FlowPurple, fontSize = (10 * scale).sp, lineHeight = (12 * scale).sp)
                                PitchPlayer(if (keeper) 0xFF41CBD4.toInt() else primary, if (keeper) 0xFF41CBD4.toInt() else secondary, Modifier.align(Alignment.Center).size((28 * scale).dp, (35 * scale).dp))
                                PlayerRating(squad.benchRating(player), scale, Modifier.align(Alignment.CenterEnd).offset(x = (4 * scale).dp),
                                    energy = squad.energy.getValue(player.id))
                                if (selectedId == player.id) SelectionMarker(scale, Modifier.align(Alignment.TopCenter).offset(y = (-9 * scale).dp))
                            }
                            Text(playerDisplayName(player.name), color = FlowPurple, fontWeight = FontWeight.Bold, fontSize = (10 * scale).sp, lineHeight = (13 * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

internal fun formationPreviewLocations(formation: Formation): List<Pair<Float, Float>> = when (formation) {
    Formation.F212 -> listOf(.30f to .67f, .70f to .67f, .50f to .44f, .30f to .21f, .70f to .21f)
    Formation.F221 -> listOf(.33f to .69f, .67f to .69f, .29f to .40f, .71f to .40f, .50f to .18f)
    Formation.F122 -> listOf(.49f to .70f, .27f to .46f, .69f to .46f, .36f to .19f, .62f to .19f)
    Formation.F113 -> listOf(.50f to .67f, .50f to .43f, .24f to .24f, .50f to .20f, .76f to .24f)
    Formation.F131 -> listOf(.50f to .70f, .22f to .43f, .50f to .42f, .77f to .43f, .50f to .18f)
    Formation.F311 -> listOf(.21f to .67f, .49f to .70f, .77f to .67f, .49f to .46f, .49f to .19f)
}

@Composable
private fun BoxScope.FormationChoices(selected: Formation, enabled: Boolean, onSelect: (Formation) -> Unit, scale: Float) {
    val options = listOf(Formation.F212, Formation.F221, Formation.F122, Formation.F113, Formation.F131, Formation.F311)
    options.forEachIndexed { index, formation ->
        Column(Modifier.offset(((23 + index % 3 * 123) * scale).dp, ((638 + index / 3 * 100) * scale).dp).size((108 * scale).dp, (99 * scale).dp).clickable(enabled, role = Role.RadioButton) { onSelect(formation) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size((108 * scale).dp, (75 * scale).dp)) {
                Image(painterResource(Res.drawable.kopa_team_pitch), null, Modifier.fillMaxSize())
                formationPreviewLocations(formation).forEach { (x, y) ->
                    Box(Modifier.offset(((x * 108 - 5) * scale).dp, ((y * 75 - 5) * scale).dp).size((10 * scale).dp).background(Color(0xFFD71920), CircleShape))
                }
            }
            Spacer(Modifier.height((5 * scale).dp))
            Text(formation.label.replace("–", " - "), Modifier.background(if (selected == formation) FlowPurple else Color.White, RoundedCornerShape((4 * scale).dp)).border((1 * scale).dp, FlowBorder, RoundedCornerShape((4 * scale).dp)).padding(horizontal = (9 * scale).dp), color = if (selected == formation) Color.White else FlowMuted, fontWeight = FontWeight.Bold, fontSize = (12 * scale).sp, lineHeight = (19 * scale).sp)
        }
    }
}

@Composable
private fun BoxScope.MentalityChoices(selected: Tactic, enabled: Boolean, onSelect: (Tactic) -> Unit, scale: Float) {
    val icons = listOf(Res.drawable.kopa_shield, Res.drawable.kopa_strategy, Res.drawable.kopa_double_right)
    val descriptions = listOf("mayor seguridad atrás, menos ataque", "balance entre ataque y defensa", "más ataque, mayor exposición defensiva")
    Tactic.entries.forEachIndexed { index, tactic ->
        val chosen = selected == tactic
        Row(Modifier.offset((32 * scale).dp, ((638 + index * 66) * scale).dp).size((339 * scale).dp, (60 * scale).dp).clip(RoundedCornerShape((12 * scale).dp)).background(FlowPale.copy(alpha = .4f)).border((1 * scale).dp, if (chosen) FlowPurple else FlowBorder, RoundedCornerShape((12 * scale).dp)).clickable(enabled, role = Role.RadioButton) { onSelect(tactic) }.padding(horizontal = (9 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size((35 * scale).dp).background(if (chosen) FlowPurple else FlowPale, CircleShape), contentAlignment = Alignment.Center) { FlowIcon(icons[index], null, Modifier.size((20 * scale).dp), if (chosen) Color.White else FlowMuted) }
            Spacer(Modifier.width((10 * scale).dp))
            Column(Modifier.weight(1f)) {
                Text(tactic.label.lowercase(), color = FlowPurple, fontWeight = FontWeight.Bold, fontSize = (22 * scale).sp, lineHeight = (26 * scale).sp)
                Text(descriptions[index], color = FlowMuted, fontSize = (13 * scale).sp, lineHeight = (17 * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
