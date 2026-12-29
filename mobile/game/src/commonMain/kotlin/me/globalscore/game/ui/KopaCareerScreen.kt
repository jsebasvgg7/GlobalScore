package me.globalscore.game.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.LocalDensity
import globalscore.game.generated.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs
import kotlin.math.min

private val CareerPurple = Color(0xFF694AFF)
private val CareerMuted = Color(0xFF9B87FF)
private val CareerBorder = Color(0xFFD4C9FF)

data class KopaSeasonTrophy(val label: String, val icon: DrawableResource, val won: Boolean)

data class KopaCareerOverview(
    val username: String,
    val clubName: String,
    val rivalName: String,
    val leagueName: String,
    val primary: Int,
    val secondary: Int,
    val rivalPrimary: Int,
    val rivalSecondary: Int,
    val rank: Int,
    val points: Int,
    val round: Int,
    val totalRounds: Int = 13,
    val home: Boolean,
    val finished: Boolean,
    val enabled: Boolean,
    val cupRound: String? = null,
    val seasonLabel: String,
    val seasonNumber: Int,
    val seasonLimit: Int,
    val canAdvanceSeason: Boolean,
    val marketAvailable: Boolean,
    val hasSeasonHistory: Boolean,
    val squadProgress: String,
    val objectiveProgress: String,
    val seasonTrophies: List<KopaSeasonTrophy> = emptyList()
)

@Composable
fun KopaCareerScreen(
    overview: KopaCareerOverview,
    titleFont: FontFamily,
    selectedTab: Int,
    detailRows: List<Pair<String, String>>,
    onProfile: () -> Unit,
    onSettings: () -> Unit,
    onExit: () -> Unit,
    onPlay: () -> Unit,
    onReviewSquad: (() -> Unit)?,
    onSeasonHistory: () -> Unit,
    onSquad: () -> Unit,
    onAchievements: () -> Unit,
    onTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
        val navigation = careerNavigationGeometry(maxWidth, maxHeight)
        val scale = min(maxWidth.value / 402f, maxHeight.value / 930f)
        val body = MaterialTheme.typography.bodyLarge.copy(color = CareerPurple)
        val frameHeight = (930 * scale).dp
        val frameTop = (maxHeight - frameHeight) / 2
        val dockTop = maxHeight - navigation.reservedHeight + (12 * scale).dp
        val headerBottom = frameTop + (81 * scale).dp
        val contentTop = frameTop + (100 * scale).dp
        val contentBottom = frameTop + ((if (selectedTab == 0) 814 else 765) * scale).dp
        val contentOffset = ((dockTop - contentBottom - (contentTop - headerBottom)) / 2).coerceAtLeast(0.dp)
        val equipmentBottom = frameTop + (771 * scale).dp + contentOffset
        val availableSpacing = (dockTop - equipmentBottom - (24 * scale).dp).coerceAtLeast(0.dp)
        val clubSpacing = ((maxHeight - 600.dp) * .2f).coerceIn(0.dp, 36.dp).coerceAtMost(availableSpacing)
        val clubIdentityOffset = if (selectedTab == 0) clubSpacing / 3f else 0.dp
        val matchSpacing = clubSpacing * (2f / 9f)
        Box(Modifier.size((402 * scale).dp, frameHeight)) {
            KopaProfileAvatar(scale, CareerBorder, overview.enabled, onProfile)
            Column(Modifier.offset((96 * scale).dp, (26 * scale).dp).width((163 * scale).dp)) {
                Text(overview.username, style = body.copy(fontSize = (26 * scale).sp, lineHeight = (29 * scale).sp, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Director técnico", style = body.copy(color = CareerMuted, fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp))
            }
            CareerHeaderAction(Res.drawable.kopa_settings, "Ajustes y guardados", onSettings, Modifier.offset((270 * scale).dp, (27 * scale).dp), scale)
            CareerHeaderAction(Res.drawable.kopa_home, "Volver al inicio de KOPA", onExit, Modifier.offset((331 * scale).dp, (27 * scale).dp), scale)
            Box(Modifier.matchParentSize().offset(y = contentOffset + clubIdentityOffset)) {
                FittedClubName(
                    overview.clubName, titleFont, scale,
                    Modifier.offset((20 * scale).dp, (100 * scale).dp).width((237 * scale).dp)
                ) {
                    Text("${overview.leagueName} · ${overview.seasonLabel} · ${overview.seasonNumber}/${overview.seasonLimit}",
                        Modifier.padding(start = (7 * scale).dp, top = (4 * scale).dp)
                            .clickable(enabled = overview.hasSeasonHistory && overview.enabled, role = Role.Button, onClick = onSeasonHistory)
                            .semantics { if (overview.hasSeasonHistory) contentDescription = "Historial de temporadas, ${overview.seasonLabel}" },
                        style = body.copy(color = CareerMuted, fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp,
                            textDecoration = if (overview.hasSeasonHistory) TextDecoration.Underline else TextDecoration.None),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                KiryxCrest(overview.primary, overview.secondary, "Kiryx de tu club", Modifier.offset((272 * scale).dp, (100 * scale).dp).size((105 * scale).dp, (112 * scale).dp), outlineWidth = (.7f * scale).dp, outlineColor = CareerPurple)
                Row(Modifier.offset((20 * scale).dp, (244 * scale).dp).size((362 * scale).dp, (66 * scale).dp).border((1 * scale).dp, CareerBorder, androidx.compose.foundation.shape.RoundedCornerShape((12 * scale).dp)).padding(vertical = (7 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                    val stats = listOf("${overview.rank}.º" to "posición", "${overview.points}" to "puntos", "${overview.round}/${overview.totalRounds}" to "jornada")
                    stats.forEachIndexed { index, (value, label) ->
                        if (index > 0) Box(Modifier.width((1 * scale).dp).fillMaxHeight().background(CareerBorder))
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(value, style = body.copy(fontSize = (21 * scale).sp, lineHeight = (24 * scale).sp, fontWeight = FontWeight.Bold))
                            Text(label, style = body.copy(color = CareerMuted, fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp))
                        }
                    }
                }
                if (selectedTab == 0) {
                    MatchTicket(overview, titleFont, onPlay, scale, Modifier.offset((20 * scale).dp, (330 * scale).dp + matchSpacing))
                    Box(
                        Modifier.offset((20 * scale).dp, (548 * scale).dp + matchSpacing).size((362 * scale).dp, (77 * scale).dp)
                            .clip(CareerTicketShape(8 * scale, 8 * scale)).background(Color(0xFFF0ECFF))
                            .then(if (onReviewSquad == null) Modifier else Modifier.clickable(
                                enabled = overview.enabled, role = Role.Button, onClickLabel = "Abrir previa del partido", onClick = onReviewSquad
                            ))
                    ) {
                        Image(painterResource(Res.drawable.kopa_kiryx), null, Modifier.align(Alignment.CenterStart).offset(x = (18 * scale).dp).size((35 * scale).dp, (37 * scale).dp))
                        Column(Modifier.align(Alignment.CenterStart).offset(x = (68 * scale).dp).width((246 * scale).dp)) {
                            Text("Kiryx · asistente", style = body.copy(fontSize = (21 * scale).sp, lineHeight = (25 * scale).sp, fontWeight = FontWeight.Bold))
                            Text(if (overview.finished) "Temporada finalizada" else "Revisa tu plantilla", style = body.copy(color = CareerMuted, fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (onReviewSquad != null) {
                            CareerIcon(
                                Res.drawable.huge_arrow_right_01, null,
                                Modifier.align(Alignment.CenterEnd).padding(end = (18 * scale).dp).size((17 * scale).dp),
                                CareerPurple
                            )
                        }
                    }
                    Column(
                        Modifier.offset((24 * scale).dp, (640 * scale).dp + clubSpacing - clubIdentityOffset).width((354 * scale).dp),
                        verticalArrangement = Arrangement.spacedBy((6 * scale).dp)
                    ) {
                        Text(
                            "Equipo", Modifier.offset(y = (-4 * scale).dp).padding(start = (8 * scale).dp),
                            style = body.copy(fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp)
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy((12 * scale).dp)) {
                            ClubEquipmentCard(
                                "Plantilla", "Stats", overview.squadProgress, scale, overview.enabled,
                                Modifier.weight(183f), Res.drawable.huge_user_group, onSquad
                            )
                            ClubEquipmentCard(
                                "Objetivos", "Trofeos", overview.objectiveProgress, scale, overview.enabled,
                                Modifier.weight(159f), onClick = onAchievements
                            )
                        }
                    }
                } else {
                    Column(Modifier.offset((20 * scale).dp, (330 * scale).dp).size((362 * scale).dp, (435 * scale).dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy((10 * scale).dp)) {
                        Text(if (selectedTab == 2) "Clasificación" else "Calendario", style = body.copy(fontSize = (24 * scale).sp, fontWeight = FontWeight.Bold))
                        detailRows.forEach { (label, value) -> Row(Modifier.fillMaxWidth().background(Color(0xFFF6F3FF)).padding((9 * scale).dp)) {
                            Text(label, Modifier.weight(1f), style = body.copy(fontSize = (15 * scale).sp))
                            Text(value, Modifier.padding(start = (8 * scale).dp), style = body.copy(fontSize = (15 * scale).sp, fontWeight = FontWeight.Bold))
                        } }
                    }
                }
            }
        }
        CareerNavigationDock(selectedTab, onTab, navigation, overview.enabled)
    }
}

@Composable
private fun ClubEquipmentCard(
    title: String, subtitle: String, progress: String, scale: Float, enabled: Boolean,
    modifier: Modifier, icon: DrawableResource? = null, onClick: () -> Unit
) {
    val featured = icon != null
    val tint = if (featured) Color.White else CareerPurple
    val shape = RoundedCornerShape((9 * scale).dp)
    Box(
        modifier.height((104 * scale).dp).clip(shape)
            .background(if (featured) CareerPurple else Color(0xFFFBFAFF))
            .border((1 * scale).dp, if (featured) CareerPurple else CareerBorder, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    ) {
        if (icon != null) {
            Box(Modifier.matchParentSize().padding((2 * scale).dp)
                .border((.7f * scale).dp, Color.White, RoundedCornerShape((7 * scale).dp)))
            CareerIcon(icon, null, Modifier.align(Alignment.CenterStart).padding(start = (18 * scale).dp)
                .size((26 * scale).dp), tint)
        }
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = ((if (featured) 60 else 17) * scale).dp),
            verticalArrangement = Arrangement.spacedBy((2 * scale).dp)
        ) {
            Text(
                "$title\n$subtitle", color = tint, fontSize = (18 * scale).sp,
                lineHeight = (21 * scale).sp, fontWeight = FontWeight.Bold
            )
            Text(progress, color = if (featured) Color(0xFFE6DFFF) else tint,
                fontSize = (14 * scale).sp, lineHeight = (17 * scale).sp)
        }
        CareerIcon(Res.drawable.huge_arrow_right_01, null,
            Modifier.align(Alignment.BottomEnd).padding(end = (18 * scale).dp, bottom = (20 * scale).dp)
                .size((12 * scale).dp), tint)
    }
}

@Composable
private fun FittedClubName(
    name: String, font: FontFamily, scale: Float, modifier: Modifier, seasonLabel: @Composable () -> Unit
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val width = with(density) { (237 * scale).dp.roundToPx() }
    val height = with(density) { (105 * scale).dp.roundToPx() }
    val baseStyle = TextStyle(fontFamily = font, fontWeight = FontWeight.ExtraBold, color = CareerPurple)
    val size = (58 downTo 12).firstOrNull { candidate ->
        val style = baseStyle.copy(fontSize = (candidate * scale).sp, lineHeight = (candidate * .84f * scale).sp)
        val wordsFit = name.split(Regex("\\s+")).all { word -> measurer.measure(word, style, softWrap = false).size.width <= width }
        val measured = measurer.measure(name, style, maxLines = 2, constraints = Constraints(maxWidth = width, maxHeight = height))
        wordsFit && !measured.hasVisualOverflow
    } ?: 12
    val style = baseStyle.copy(fontSize = (size * scale).sp, lineHeight = (size * .84f * scale).sp)
    val nameHeight = measurer.measure(name, style, maxLines = 2, constraints = Constraints(maxWidth = width)).size.height
    val top = with(density) { ((height - nameHeight).coerceAtLeast(0) / 2).toDp() }
    Column(modifier.padding(top = top)) {
        Text(name, style = style, maxLines = 2)
        seasonLabel()
    }
}

@Composable
private fun MatchTicket(overview: KopaCareerOverview, titleFont: FontFamily, onPlay: () -> Unit, scale: Float, modifier: Modifier) {
    Box(
        modifier.size((362 * scale).dp, (203 * scale).dp).clip(CareerTicketShape(12 * scale, 15 * scale))
            .background(Brush.verticalGradient(listOf(Color(0xFF4325EE), Color(0xFF8060FF))))
    ) {
        if (overview.finished) SeasonEndTicket(overview, titleFont, onPlay, scale)
        else UpcomingMatchTicket(overview, titleFont, onPlay, scale)
    }
}

@Composable
private fun BoxScope.UpcomingMatchTicket(overview: KopaCareerOverview, titleFont: FontFamily, onPlay: () -> Unit, scale: Float) {
    val body = MaterialTheme.typography.bodyLarge.copy(color = Color.White)
    val ownFirst = overview.home
    val firstName = if (ownFirst) overview.clubName else overview.rivalName
    val secondName = if (ownFirst) overview.rivalName else overview.clubName
    val firstPrimary = if (ownFirst) overview.primary else overview.rivalPrimary
    val firstSecondary = if (ownFirst) overview.secondary else overview.rivalSecondary
    val secondPrimary = if (ownFirst) overview.rivalPrimary else overview.primary
    val secondSecondary = if (ownFirst) overview.rivalSecondary else overview.secondary
    Row(
        Modifier.fillMaxWidth().padding(start = (14 * scale).dp, end = (14 * scale).dp, top = (11 * scale).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("PRÓX. PARTIDO", Modifier.widthIn(max = (192 * scale).dp),
            style = body.copy(fontFamily = titleFont, fontSize = (21 * scale).sp, lineHeight = (25 * scale).sp,
                fontWeight = FontWeight.ExtraBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width((10 * scale).dp))
        Text("${overview.cupRound ?: "jornada ${overview.round}"} ·", Modifier.weight(1f),
            style = body.copy(color = Color(0xFFC4BAFF), fontSize = (12 * scale).sp, lineHeight = (15 * scale).sp,
                textAlign = TextAlign.End),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width((5 * scale).dp))
        CareerIcon(if (overview.home) Res.drawable.kopa_home else Res.drawable.kopa_airplane, if (overview.home) "Local" else "Visitante", Modifier.size((13 * scale).dp), Color(0xFFC4BAFF))
    }
    KiryxCrest(firstPrimary, firstSecondary, null, Modifier.offset((58 * scale).dp, (51 * scale).dp).size((68 * scale).dp, (73 * scale).dp), outlineWidth = 1.5.dp)
    KiryxCrest(secondPrimary, secondSecondary, null, Modifier.offset((239 * scale).dp, (51 * scale).dp).size((68 * scale).dp, (73 * scale).dp), outlineWidth = 1.5.dp)
    Box(Modifier.offset((164 * scale).dp, (79 * scale).dp).size((35 * scale).dp).border((1 * scale).dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
        Text("VS", style = body.copy(fontSize = (15 * scale).sp, fontWeight = FontWeight.Bold))
    }
    Text(cardClubName(firstName), Modifier.fullClubName(firstName).offset((18 * scale).dp, (127 * scale).dp).width((146 * scale).dp), style = body.copy(fontSize = (16 * scale).sp, lineHeight = (20 * scale).sp, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(cardClubName(secondName), Modifier.fullClubName(secondName).offset((199 * scale).dp, (127 * scale).dp).width((146 * scale).dp), style = body.copy(fontSize = (16 * scale).sp, lineHeight = (20 * scale).sp, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    MatchTicketAction("Preparar partido", overview.enabled, onPlay, scale,
        Modifier.offset((51 * scale).dp, (154 * scale).dp).width((260 * scale).dp))
}

@Composable
private fun BoxScope.SeasonEndTicket(overview: KopaCareerOverview, titleFont: FontFamily, onPlay: () -> Unit, scale: Float) {
    val completed = overview.seasonNumber == overview.seasonLimit
    val body = MaterialTheme.typography.bodyLarge.copy(color = Color.White)
    Text(
        if (completed) "CARRERA COMPLETADA" else "FIN DE TEMPORADA",
        Modifier.align(Alignment.TopCenter).padding(top = (12 * scale).dp).width((306 * scale).dp),
        style = body.copy(fontFamily = titleFont, fontSize = (21 * scale).sp, lineHeight = (25 * scale).sp,
            fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center),
        maxLines = 1, overflow = TextOverflow.Ellipsis
    )
    CareerIcon(Res.drawable.kopa_home, null, Modifier.align(Alignment.TopStart)
        .padding(start = (15 * scale).dp, top = (16 * scale).dp).size((12 * scale).dp), Color.White)
    CareerIcon(Res.drawable.kopa_home, null, Modifier.align(Alignment.TopEnd)
        .padding(end = (15 * scale).dp, top = (16 * scale).dp).size((12 * scale).dp), Color.White)

    Row(
        Modifier.align(Alignment.TopCenter).offset(y = ((if (overview.canAdvanceSeason) 53 else 66) * scale).dp)
            .width((315 * scale).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        overview.seasonTrophies.forEachIndexed { index, trophy ->
            if (index > 0) {
                Box(Modifier.size((1 * scale).dp, (52 * scale).dp).background(Color.White.copy(alpha = .8f)))
            }
            Column(
                Modifier.weight(1f).semantics {
                    contentDescription = "${trophy.label}: ${if (trophy.won) "título ganado" else "título no ganado"}"
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy((5 * scale).dp)
            ) {
                CareerIcon(trophy.icon, null, Modifier.size((72 * scale).dp), Color.White)
                Box(
                    Modifier.size((13 * scale).dp).border((1.1f * scale).dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    CareerIcon(
                        if (trophy.won) Res.drawable.huge_check else Res.drawable.huge_cancel_01,
                        null, Modifier.size((9 * scale).dp), Color.White
                    )
                }
            }
        }
    }
    if (overview.canAdvanceSeason) {
        MatchTicketAction(
            if (overview.marketAvailable) "Abrir Trade" else "Empezar nueva",
            overview.enabled, onPlay, scale,
            Modifier.align(Alignment.BottomCenter).padding(bottom = (5 * scale).dp).width((238 * scale).dp)
        )
    }
}

@Composable
private fun MatchTicketAction(label: String, enabled: Boolean, onClick: () -> Unit, scale: Float, modifier: Modifier) {
    val body = MaterialTheme.typography.bodyLarge.copy(color = Color.White)
    val press = remember { MutableInteractionSource() }
    Row(
        modifier.height((44 * scale).dp).kopaPressFeedback(press).clip(CircleShape)
            .clickable(interactionSource = press, enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
    ) {
        CareerIcon(Res.drawable.kopa_double_left, null, Modifier.size((20 * scale).dp), Color.White)
        Text(label, style = body.copy(fontSize = (19 * scale).sp, lineHeight = (24 * scale).sp,
            fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline))
        CareerIcon(Res.drawable.kopa_double_right, null, Modifier.size((20 * scale).dp), Color.White)
    }
}

internal data class CareerNavigationGeometry(val scale: Float, val reservedHeight: Dp)

internal fun careerNavigationGeometry(width: Dp, height: Dp): CareerNavigationGeometry {
    val scale = min(width.value / 402f, height.value / 930f)
    val frameTop = (height.value - 930f * scale) / 2f
    val top = frameTop + 851f * scale
    return CareerNavigationGeometry(scale, (height.value - top + 12f * scale).dp)
}

@Composable
internal fun BoxScope.CareerNavigationDock(selected: Int, onTab: (Int) -> Unit, geometry: CareerNavigationGeometry,
    enabled: Boolean = true, background: Color = Color.White
) {
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(geometry.reservedHeight).background(background),
        contentAlignment = Alignment.TopCenter) {
        CareerNavigation(selected, onTab, geometry.scale, Modifier.padding(top = (12 * geometry.scale).dp), enabled)
    }
}

@Composable
private fun CareerNavigation(selected: Int, onTab: (Int) -> Unit, scale: Float, modifier: Modifier, enabled: Boolean = true) {
    val indicator = LocalCareerDockIndicator.current ?: remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected, indicator) {
        if (selected < 0 || indicator.value < 0f) indicator.snapTo(selected.toFloat())
        else indicator.animateTo(selected.toFloat(), tween(220))
    }
    val highlighted by remember(indicator, selected) {
        derivedStateOf { indicator.value < 0f || abs(indicator.value - selected) < .14f }
    }
    Box(modifier.size((358 * scale).dp, (63 * scale).dp)) {
        Box(Modifier.offset(y = (3 * scale).dp).fillMaxSize().background(CareerBorder, CircleShape))
        Box(Modifier.fillMaxSize().background(Color.White, CircleShape).border((1 * scale).dp, CareerBorder, CircleShape)
            .padding((7 * scale).dp)) {
            if (selected >= 0) {
                Box(Modifier.offset {
                    val position = indicator.value.takeIf { it >= 0f } ?: selected.toFloat()
                    IntOffset((position * 57 * scale).dp.roundToPx(), 0)
                }.width((116 * scale).dp).fillMaxHeight().drawBehind {
                    val position = indicator.value.takeIf { it >= 0f } ?: selected.toFloat()
                    val strength = (1f - abs(position - selected) / .28f).coerceIn(0f, 1f)
                    drawRoundRect(CareerPurple.copy(alpha = .16f + .84f * strength),
                        cornerRadius = CornerRadius(size.height / 2))
                })
            }
            Row(Modifier.fillMaxSize().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                val icons = listOf(Res.drawable.kopa_shield, Res.drawable.kopa_strategy, Res.drawable.huge_chart_analysis, Res.drawable.kopa_calendar, Res.drawable.huge_circle_arrow_data_transfer_horizontal)
                val labels = listOf("Club", "Team", "Clasificación", "Calendario", "Trade")
                icons.forEachIndexed { index, icon ->
                    val chosen = selected == index
                    val tint = if (chosen && highlighted) Color.White else CareerPurple
                    Row((if (chosen) Modifier.width((116 * scale).dp) else Modifier.weight(1f))
                        .fillMaxHeight().clip(CircleShape)
                        .selectable(chosen, enabled = enabled, role = Role.Tab) { onTab(index) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        CareerIcon(icon, labels[index], Modifier.size((27 * scale).dp), tint)
                        if (chosen) {
                            Spacer(Modifier.width((7 * scale).dp))
                            Text(listOf("Club", "Team", "rank", "fechas", "Trade")[index], color = tint, fontSize = (21 * scale).sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CareerHeaderAction(icon: DrawableResource, label: String, onClick: () -> Unit, modifier: Modifier, scale: Float) {
    Box(modifier.size((51 * scale).dp).clip(CircleShape).border((.7f * scale).dp, CareerBorder.copy(alpha = .5f), CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        CareerIcon(icon, label, Modifier.size((28 * scale).dp))
    }
}

@Composable
private fun CareerIcon(resource: DrawableResource, label: String?, modifier: Modifier, tint: Color = CareerPurple) {
    Image(painterResource(resource), label, modifier, colorFilter = ColorFilter.tint(tint))
}

internal class CareerTicketShape(private val corner: Float, private val notch: Float) : Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = with(density) { corner.dp.toPx() }
        val cut = with(density) { notch.dp.toPx() }
        val path = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(radius))) }
        val holes = Path().apply {
            addOval(Rect(-cut, size.height / 2 - cut, cut, size.height / 2 + cut))
            addOval(Rect(size.width - cut, size.height / 2 - cut, size.width + cut, size.height / 2 + cut))
        }
        return Outline.Generic(Path.combine(PathOperation.Difference, path, holes))
    }
}
