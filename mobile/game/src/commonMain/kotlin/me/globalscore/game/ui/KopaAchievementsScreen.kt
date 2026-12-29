package me.globalscore.game.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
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
import me.globalscore.game.career.*
import me.globalscore.game.presentation.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.painterResource
import kotlin.math.roundToInt

@Composable
fun KopaAchievementsScreen(controller: MatchController, cloud: CareerCloudController, onProfile: () -> Unit, onSettings: () -> Unit, onExit: () -> Unit,
    onClub: () -> Unit, onTeam: () -> Unit, onRank: () -> Unit, onCalendar: () -> Unit, onTrade: () -> Unit) {
    val season = controller.season ?: return
    var section by rememberSaveable(season.id) { mutableIntStateOf(0) }
    val book = controller.book
    val categories = remember(book, season.careerId) { CareerAchievements.categories(book, season.careerId) }
    val trophies = CareerAchievements.leagueTrophies(controller.book)
    val enabled = !controller.busy && !controller.externalBusy && controller.error == null
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val navigation = careerNavigationGeometry(maxWidth, maxHeight)
        val scale = navigation.scale
        Column(Modifier.fillMaxSize().padding(bottom = navigation.reservedHeight),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size((402 * scale).dp, (105 * scale).dp)) {
                FlowHeader(cloud.trainerName, scale, true, onProfile, onSettings, onExit, enabled)
            }
            Row(Modifier.width((234 * scale).dp).padding(top = (14 * scale).dp, bottom = (25 * scale).dp),
                horizontalArrangement = Arrangement.spacedBy((16 * scale).dp)) {
                listOf(Res.drawable.kopa_target, Res.drawable.huge_award_01).forEachIndexed { index, icon ->
                    val chosen = section == index
                    Box(Modifier.weight(1f).height((40 * scale).dp).clip(RoundedCornerShape((5 * scale).dp))
                        .background(if (chosen) FlowPurple else Color.White)
                        .border((1 * scale).dp, Color(0xFFCBC4FF), RoundedCornerShape((5 * scale).dp))
                        .semantics { selected = chosen; contentDescription = if (index == 0) "Objetivos" else "Trofeos" }
                        .clickable(role = Role.Tab) { section = index }, contentAlignment = Alignment.Center) {
                        FlowIcon(icon, null, Modifier.size((21 * scale).dp), if (chosen) Color.White else FlowPurple)
                    }
                }
            }
            if (section == 0) Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally) {
                ObjectiveCollection(categories, scale)
                Spacer(Modifier.height((22 * scale).dp))
            } else Box(Modifier.weight(1f).fillMaxWidth()) {
                TrophyAlbum(trophies, controller.book.seasons.filter { it.cup?.champion(it.seed) == 0 },
                    controller.book.seasons.filter { it.kopa?.champion?.id == 0 }, season)
            }
            controller.error?.let {
                Text(it, Modifier.padding((14 * scale).dp), color = FlowPurple)
                TextButton(controller::retry, enabled = !controller.busy) { Text("Reintentar", color = FlowPurple) }
            }
        }
        CareerNavigationDock(-1, { index ->
            when (index) {
                0 -> onClub()
                1 -> onTeam()
                2 -> onRank()
                3 -> onCalendar()
                4 -> onTrade()
            }
        }, navigation, enabled)
    }
}

@Composable
private fun ObjectiveCollection(categories: List<CareerAchievementCategory>, scale: Float) {
    var category by rememberSaveable { mutableIntStateOf(0) }
    val names = categories.mapIndexed { index, item -> if (index == 0) "PARTIDOS" else item.title.uppercase() }
    val icons = listOf(Res.drawable.kopa_strategy, Res.drawable.kopa_football, Res.drawable.kopa_calendar,
        Res.drawable.huge_award_01, Res.drawable.kopa_shield)
    val artwork = listOf(Res.drawable.kopa_objetivo_victorias, Res.drawable.kopa_objetivo_goles,
        Res.drawable.kopa_objetivo_temporada, Res.drawable.kopa_objetivo_trofeos, Res.drawable.kopa_objetivo_defensa)
    val selectedCategory = categories[category]
    var viewedLevel by rememberSaveable(category) { mutableIntStateOf(-1) }
    val level = viewedLevel.takeIf { it in 0..selectedCategory.activeLevel } ?: selectedCategory.activeLevel
    val milestones = selectedCategory.levels[level]
    val next = milestones.firstOrNull { !it.completed }
    val titleFont = FontFamily(Font(Res.font.outfit, FontWeight.ExtraBold))
    val cardShape = RoundedCornerShape((20 * scale).dp)
    Box(Modifier.size((330 * scale).dp, (397 * scale).dp)) {
        for (layer in 3 downTo 1) {
            Box(
                Modifier.offset(((12 + layer * 10) * scale).dp, ((5 + layer * 3) * scale).dp)
                    .rotate((1 + layer * 2).toFloat()).size((270 * scale).dp, (380 * scale).dp)
                    .shadow((3 * scale).dp, cardShape).background(Color.White, cardShape)
                    .border((1.4f * scale).dp, FlowPurple, cardShape)
            )
        }
        Box(Modifier.offset((9 * scale).dp, (5 * scale).dp).rotate(-2f)
            .size((270 * scale).dp, (380 * scale).dp).shadow((3 * scale).dp, cardShape)
            .clip(cardShape).background(Color.White).border((2 * scale).dp, FlowPurple, cardShape)) {
            Box(Modifier.offset((18 * scale).dp).size((40 * scale).dp, (90 * scale).dp)
                .clip(RoundedCornerShape(bottomStart = (20 * scale).dp, bottomEnd = (20 * scale).dp)).background(FlowPurple),
                contentAlignment = Alignment.BottomCenter) {
                Text("${level + 1}\nLv.", Modifier.padding(bottom = (10 * scale).dp), color = Color.White,
                    fontSize = (15 * scale).sp, lineHeight = (18 * scale).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
            Column(Modifier.align(Alignment.TopCenter).padding(top = (25 * scale).dp).width((146 * scale).dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(names[category], Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = FlowPurple,
                    fontFamily = titleFont, fontSize = (20 * scale).sp, lineHeight = (24 * scale).sp,
                    fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${milestones.count { it.completed }}/${milestones.size} Objetivos", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = FlowMuted,
                    fontSize = (14 * scale).sp, lineHeight = (18 * scale).sp, fontWeight = FontWeight.Bold)
            }
            Image(painterResource(artwork[category]), null,
                Modifier.offset((60 * scale).dp, (92 * scale).dp).size((150 * scale).dp))
            Row(Modifier.offset((29 * scale).dp, (255 * scale).dp).width((212 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                HorizontalDivider(Modifier.weight(1f), color = FlowMuted)
                FlowIcon(Res.drawable.kopa_target, null, Modifier.padding(horizontal = (18 * scale).dp).size((10 * scale).dp), FlowMuted)
                HorizontalDivider(Modifier.weight(1f), color = FlowMuted)
            }
            Text(if (next == null) "Nivel completado" else "En progreso",
                Modifier.offset((30 * scale).dp, (278 * scale).dp), color = FlowPurple, fontSize = (13 * scale).sp, lineHeight = (17 * scale).sp)
            if (next != null) Row(Modifier.offset((25 * scale).dp, (305 * scale).dp).size((223 * scale).dp, (38 * scale).dp)
                .clip(RoundedCornerShape(topStart = (6 * scale).dp, bottomStart = (6 * scale).dp,
                    topEnd = (21 * scale).dp, bottomEnd = (21 * scale).dp)).background(FlowPurple),
                verticalAlignment = Alignment.CenterVertically) {
                Text(next.label, Modifier.weight(1f).padding(horizontal = (10 * scale).dp), color = Color.White,
                    fontSize = (13 * scale).sp, lineHeight = (15 * scale).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                FlowIcon(Res.drawable.huge_arrow_right_01, null, Modifier.size((16 * scale).dp), Color.White)
                Box(
                    Modifier.padding(horizontal = (3 * scale).dp).size((42 * scale).dp, (32 * scale).dp)
                        .background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("${(next.progress * 100).roundToInt()}%", color = FlowPurple,
                        fontSize = (12 * scale).sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    Text("TIPOS DE OBJETIVOS", Modifier.padding(top = (28 * scale).dp, bottom = (19 * scale).dp),
        color = FlowPurple, fontFamily = titleFont, fontSize = (20 * scale).sp, lineHeight = (25 * scale).sp, fontWeight = FontWeight.ExtraBold)
    Row(Modifier.width((350 * scale).dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        val visibleCategories = categories.indices.drop((category - 3).coerceAtLeast(0)).take(4)
        (listOf(-1) + visibleCategories + categories.size).forEach { item ->
            if (item !in categories.indices) {
                Box(Modifier.size((24 * scale).dp, (76 * scale).dp).semantics {
                    contentDescription = if (item < 0) "Categoría anterior" else "Categoría siguiente"
                }.clickable(role = Role.Button) {
                    category = (category + if (item < 0) categories.lastIndex else 1) % categories.size
                }, contentAlignment = Alignment.Center) {
                    FlowIcon(if (item < 0) Res.drawable.kopa_double_left else Res.drawable.kopa_double_right, null,
                        Modifier.size((15 * scale).dp), FlowMuted)
                }
            } else {
                val chosen = category == item
                Box(Modifier.size((60 * scale).dp, (85 * scale).dp).shadow((3 * scale).dp, RoundedCornerShape((11 * scale).dp))
                    .clip(RoundedCornerShape((11 * scale).dp)).background(if (chosen) FlowPurple else Color.White)
                    .border((2 * scale).dp, FlowPurple, RoundedCornerShape((11 * scale).dp))
                    .semantics { selected = chosen; contentDescription = names[item] }
                    .clickable(role = Role.Tab) { category = item }, contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxSize().padding((3 * scale).dp).border((.7f * scale).dp, if (chosen) Color.White else FlowPurple, RoundedCornerShape((8 * scale).dp)))
                    ObjectiveCategoryIcon(item, icons[item], Modifier.size((27 * scale).dp), if (chosen) Color.White else FlowPurple)
                }
            }
        }
    }
    Row(Modifier.width((340 * scale).dp).padding(top = (26 * scale).dp, bottom = (14 * scale).dp),
        horizontalArrangement = Arrangement.spacedBy((8 * scale).dp)) {
        selectedCategory.levels.indices.forEach { index ->
            val unlocked = index <= selectedCategory.activeLevel
            TextButton(onClick = { viewedLevel = index }, enabled = unlocked,
                modifier = Modifier.weight(1f).semantics { selected = index == level }) {
                Text("Nivel ${index + 1}", color = when {
                    !unlocked -> FlowMuted.copy(alpha = .55f)
                    index == level -> FlowPurple
                    else -> FlowMuted
                }, fontWeight = if (index == level) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
    Text("Objetivos", Modifier.width((340 * scale).dp).padding(bottom = (13 * scale).dp),
        color = FlowPurple, fontSize = (17 * scale).sp, lineHeight = (21 * scale).sp, fontWeight = FontWeight.SemiBold)
    milestones.forEach { milestone ->
        ObjectiveRow(milestone.label, milestone.value, milestone.completed, milestone.progress, scale)
    }
    Text("${categories.sumOf { it.completed }}/${categories.sumOf { it.milestones.size }} logros completados",
        Modifier.width((330 * scale).dp).padding(top = (9 * scale).dp),
        color = FlowMuted, fontSize = (12 * scale).sp, lineHeight = (17 * scale).sp, textAlign = TextAlign.Center)
}

@Composable
private fun ObjectiveCategoryIcon(category: Int, icon: DrawableResource, modifier: Modifier, tint: Color) {
    if (category != 0) FlowIcon(icon, null, modifier, tint)
    else Canvas(modifier) {
        val unit = size.minDimension / 24f
        val stroke = Stroke(1.2f * unit)
        drawRoundRect(tint, Offset(unit, 3f * unit), Size(22f * unit, 18f * unit), CornerRadius(2f * unit), style = stroke)
        drawLine(tint, Offset(12f * unit, 3f * unit), Offset(12f * unit, 21f * unit), 1.2f * unit)
        drawCircle(if (tint == Color.White) FlowPurple else Color.White, 2f * unit, Offset(12f * unit, 12f * unit))
        drawCircle(tint, 2f * unit, Offset(12f * unit, 12f * unit), style = stroke)
        drawRect(tint, Offset(unit, 8f * unit), Size(4f * unit, 8f * unit), style = stroke)
        drawRect(tint, Offset(19f * unit, 8f * unit), Size(4f * unit, 8f * unit), style = stroke)
    }
}

@Composable
private fun ObjectiveRow(label: String, value: String, completed: Boolean, progress: Float, scale: Float) {
    Row(Modifier.width((340 * scale).dp).padding(bottom = (15 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size((25 * scale).dp).clip(CircleShape).background(if (completed) FlowPurple else Color(0xFFF7F6FF))
            .border((1 * scale).dp, FlowMuted, CircleShape), contentAlignment = Alignment.Center) {
            if (completed) FlowIcon(Res.drawable.kopa_tick, null, Modifier.size((16 * scale).dp), Color.White)
        }
        Column(Modifier.weight(1f).padding(start = (12 * scale).dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), color = FlowPurple, fontSize = (17 * scale).sp, lineHeight = (22 * scale).sp)
                Text(value, color = FlowPurple, fontSize = (17 * scale).sp, lineHeight = (22 * scale).sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.fillMaxWidth().padding(top = (5 * scale).dp).height((10 * scale).dp).clip(CircleShape)
                .background(Color(0xFFF7F6FF)).border((1 * scale).dp, FlowPurple, CircleShape)) {
                if (progress > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(if (completed) FlowPurple else FlowMuted, CircleShape))
            }
        }
    }
}

@Composable
private fun TrophyAlbum(leagueTrophies: List<Season>, cupTrophies: List<Season>, kopaTrophies: List<Season>, current: Season) {
    val position = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCompetition by rememberSaveable { mutableIntStateOf(0) }
    var savedPage by rememberSaveable { mutableIntStateOf(0) }
    val trophies = when (selectedCompetition) {
        0 -> leagueTrophies
        1 -> cupTrophies
        else -> kopaTrophies
    }
    val pages = maxOf(1, (trophies.size + 8) / 9)
    val page = savedPage.coerceIn(0, pages - 1)
    val titleFont = FontFamily(Font(Res.font.outfit, FontWeight.ExtraBold))
    val names = listOf("League", "Cup", "KOPA")
    val icons = listOf(achievementTrophy(current.leagueId), achievementCup(current.leagueId), Res.drawable.kopa_championship_trophy)
    val selectedTrophy = trophies.drop(page * 9).take(9).let { items -> items.firstOrNull { it.id == selectedId } ?: items.firstOrNull() }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val scale = minOf(maxWidth.value / 424f, maxHeight.value / 736f)
        val viewportWidth = maxWidth
        val bookTop = (maxHeight - (736 * scale).dp) / 2
        val viewportPixels = with(density) { viewportWidth.toPx() }
        Box(Modifier.fillMaxSize().draggable(
            state = rememberDraggableState { delta ->
                scope.launch { position.snapTo((position.value - delta / viewportPixels).coerceIn(0f, 1f)) }
            },
            orientation = Orientation.Horizontal,
            onDragStopped = { velocity ->
                val destination = when {
                    velocity < -400f -> 1f
                    velocity > 400f -> 0f
                    position.value >= .5f -> 1f
                    else -> 0f
                }
                position.animateTo(destination, tween(320))
            }
        )) {
            val bookOrigin = Modifier.offset(viewportWidth * (1f - position.value) - (424 * scale).dp,
                bookTop)
            Box(Modifier.fillMaxSize()) {
                Image(painterResource(Res.drawable.kopa_achievement_album_book), null,
                    bookOrigin.wrapContentSize(Alignment.TopStart, unbounded = true).size((847 * scale).dp, (736 * scale).dp))
                Text(names[selectedCompetition], bookOrigin.offset((270 * scale).dp, (126 * scale).dp).size((90 * scale).dp, (27 * scale).dp), color = FlowPurple,
                    fontSize = (18 * scale).sp, lineHeight = (25 * scale).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Box(bookOrigin.offset((141 * scale).dp, (170 * scale).dp).size((220 * scale).dp, (215 * scale).dp),
                    contentAlignment = Alignment.Center) {
                    FlowIcon(icons[selectedCompetition], null, Modifier.size((135 * scale).dp), FlowPurple)
                }
                icons.forEachIndexed { index, icon ->
                    Column(bookOrigin.offset(((listOf(108, 216, 316)[index]) * scale).dp, (446 * scale).dp).size(((if (index == 0) 90 else 86) * scale).dp, (90 * scale).dp)
                        .border((1.5f * scale).dp, if (index == selectedCompetition) FlowPurple else Color(0xFFD4D4D4))
                        .semantics { selected = index == selectedCompetition; contentDescription = "Seleccionar ${names[index]}" }
                        .clickable(role = Role.Button) { selectedCompetition = index; savedPage = 0 },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        FlowIcon(icon, null, Modifier.size((53 * scale).dp), FlowPurple)
                        Text(when (index) { 0 -> "×${leagueTrophies.size}"; 1 -> "×${cupTrophies.size}"; else -> "×${kopaTrophies.size}" }, color = FlowPurple,
                            fontSize = (12 * scale).sp, lineHeight = (16 * scale).sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(bookOrigin.offset((188 * scale).dp, (565 * scale).dp).size((130 * scale).dp, (38 * scale).dp).background(FlowPurple)
                    .border((2 * scale).dp, FlowMuted).clickable { scope.launch { position.animateTo(1f, tween(320)) } }, contentAlignment = Alignment.Center) {
                    Text("Siguiente", color = Color.White, fontSize = (18 * scale).sp, fontWeight = FontWeight.Bold)
                }
                Text(if (selectedCompetition == 0) "Leagues" else names[selectedCompetition], bookOrigin.offset((462 * scale).dp, (102 * scale).dp).width((282 * scale).dp),
                    color = FlowPurple, fontFamily = titleFont, fontSize = (23 * scale).sp, lineHeight = (28 * scale).sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                repeat(9) { index ->
                    val trophy = trophies.getOrNull(page * 9 + index)
                    val icon = trophy?.let {
                        when (selectedCompetition) {
                            0 -> achievementTrophy(it.leagueId)
                            1 -> achievementCup(it.leagueId)
                            else -> Res.drawable.kopa_championship_trophy
                        }
                    } ?: icons[selectedCompetition]
                    Box(bookOrigin.offset(((457 + index % 3 * 98) * scale).dp, ((148 + index / 3 * 100) * scale).dp)
                        .size((86 * scale).dp, (87 * scale).dp)
                        .then(if (trophy != null) Modifier.clickable { selectedId = trophy.id } else Modifier)
                        .semantics { selected = trophy != null && trophy.id == selectedTrophy?.id; contentDescription = trophy?.let { "${it.leagueName ?: "Liga KOPA"}, ${it.userClub.squad.team.name}, temporada ${it.seasonLabel}" } ?: "Sin trofeo" },
                        contentAlignment = Alignment.Center) {
                        FlowIcon(icon, null, Modifier.size((54 * scale).dp).alpha(if (trophy == null) .12f else 1f), FlowPurple)
                        if (trophy != null) {
                            val seasonYears = trophy.seasonLabel.split('/')
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                seasonYears.forEach { year ->
                                    Text(year.padStart(2, '0'), Modifier.width((16 * scale).dp),
                                        color = FlowPurple, fontSize = (8 * scale).sp, lineHeight = (11 * scale).sp,
                                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
                                }
                            }
                        }
                        if (trophy != null && trophy.id == selectedTrophy?.id) Box(Modifier.fillMaxSize().border((1.5f * scale).dp, FlowPurple))
                    }
                }
                Column(bookOrigin.offset((500 * scale).dp, (497 * scale).dp).size((194 * scale).dp, (48 * scale).dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(selectedTrophy?.let {
                        val competition = when (selectedCompetition) {
                            0 -> it.leagueName ?: "Liga KOPA"
                            1 -> it.cupName
                            else -> "KOPA League"
                        }
                        "$competition ${it.seasonLabel}"
                    } ?: "Aún sin trofeos",
                        color = FlowPurple, fontSize = (14 * scale).sp, lineHeight = (18 * scale).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(if (selectedCompetition == 2) selectedTrophy?.userClub?.squad?.team?.name ?: "Gana la final de KOPA"
                    else if (selectedCompetition == 1) selectedTrophy?.userClub?.squad?.team?.name ?: "Gana la final de copa"
                    else selectedTrophy?.let {
                        val row = CareerRules.standings(it).first { row -> row.club.id == 0 }
                        "${it.userClub.squad.team.name}\nSumaste ${row.points} pts y ${row.goalsFor} goles"
                    } ?: "Termina una liga como líder único",
                        color = FlowPurple, fontSize = (11 * scale).sp, lineHeight = (15 * scale).sp, textAlign = TextAlign.Center)
                }
                Row(
                    bookOrigin.offset((535 * scale).dp, (571 * scale).dp).height((48 * scale).dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val previousEnabled = page > 0
                    val nextEnabled = page + 1 < pages
                    Box(
                        Modifier.size((48 * scale).dp)
                            .semantics { contentDescription = "Página anterior de trofeos" }
                            .clickable(enabled = previousEnabled, role = Role.Button) { savedPage = page - 1 },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("«", color = FlowPurple.copy(alpha = if (previousEnabled) 1f else .35f), fontSize = (18 * scale).sp)
                    }
                    Text(
                        (page + 1).toString().padStart(2, '0'),
                        Modifier.widthIn(min = (30 * scale).dp),
                        color = FlowPurple,
                        fontFamily = titleFont,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = (15 * scale).sp,
                        textAlign = TextAlign.Center
                    )
                    Box(
                        Modifier.size((48 * scale).dp)
                            .semantics { contentDescription = "Página siguiente de trofeos" }
                            .clickable(enabled = nextEnabled, role = Role.Button) { savedPage = page + 1 },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("»", color = FlowPurple.copy(alpha = if (nextEnabled) 1f else .35f), fontSize = (18 * scale).sp)
                    }
                }
                Box(bookOrigin.offset((25 * scale).dp, (550 * scale).dp).size((66 * scale).dp)
                    .semantics { contentDescription = "Abrir colección de trofeos" }
                    .clickable { scope.launch { position.animateTo(1f, tween(320)) } })
                Box(bookOrigin.offset((759 * scale).dp, (94 * scale).dp).size((66 * scale).dp)
                    .semantics { contentDescription = "Cerrar álbum" }
                    .clickable { scope.launch { position.animateTo(0f, tween(320)) } })
                Box(bookOrigin.offset((759 * scale).dp, (550 * scale).dp).size((66 * scale).dp)
                    .semantics { contentDescription = "Siguiente página del álbum" }
                    .clickable {
                        if (page + 1 < pages) savedPage = page + 1
                        else scope.launch {
                            position.animateTo(0f, tween(320))
                            selectedCompetition = (selectedCompetition + 1) % 3
                            savedPage = 0
                        }
                    })
            }
        }
    }
}

internal fun achievementTrophy(league: String?): DrawableResource = when (league) {
    "spain" -> Res.drawable.kopa_spain_league_trophy
    "anglo" -> Res.drawable.kopa_anglo_league_trophy
    "germa" -> Res.drawable.kopa_germa_league_trophy
    "calcio" -> Res.drawable.kopa_calcio_league_trophy
    "jogo" -> Res.drawable.kopa_jogo_league_trophy
    else -> Res.drawable.huge_award_01
}

internal fun achievementCup(league: String?): DrawableResource = when (league) {
    "spain" -> Res.drawable.kopa_spain_cup_trophy
    "anglo" -> Res.drawable.kopa_anglo_cup_trophy
    "germa" -> Res.drawable.kopa_germa_cup_trophy
    "calcio" -> Res.drawable.kopa_calcio_cup_trophy
    "jogo" -> Res.drawable.kopa_jogo_cup_trophy
    else -> Res.drawable.huge_award_01
}
