package me.globalscore.app.features.logbook

import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import globalscore.shared.generated.resources.*
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun LogbookRoomCard(room: LogbookRoom, userId: String, section: LogbookRoomSection) {
    var side by rememberSaveable(userId, room.code) { mutableStateOf(LogbookRoomSide.Mine) }
    val progress by androidx.compose.animation.core.animateFloatAsState(
        if (side == LogbookRoomSide.Mine) 0f else 1f,
        animationSpec = tween(380),
    )
    val standings = remember(room) { logbookRoomStandings(room) }
    val entries = listOf(LogbookRoomSide.Mine, LogbookRoomSide.Rival).map { cardSide ->
        val member = logbookRoomMember(room, userId, cardSide)
        standings.firstOrNull { it.stats.member.id == member?.id }
    }
    if (entries.any { it == null }) return
    val sectionOffsets = remember(room.code, section) { mutableStateListOf(0, 0) }
    val colors = MaterialTheme.colorScheme
    val mineMascot = painterResource(Res.drawable.logbook_mascot_mine)
    val rivalMascot = painterResource(Res.drawable.logbook_mascot_rival)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        LogbookRoomLink(if (side == LogbookRoomSide.Mine) "Ver rival" else "Volver a mí", true) {
            side = if (side == LogbookRoomSide.Mine) LogbookRoomSide.Rival else LogbookRoomSide.Mine
        }
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().layout { measurable, constraints ->
            val cards = measurable.measure(constraints)
            val scale = 0.9f
            layout(cards.width, (cards.height * scale).roundToInt()) {
                cards.placeWithLayer(((cards.width * (1f - scale)) / 2).roundToInt(), 0) {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
        }) {
            val shiftX = minOf(58.dp, maxWidth * 0.18f)
            val cardWidth = minOf(270.dp, maxWidth - shiftX)
            androidx.compose.ui.layout.Layout(
                modifier = Modifier.fillMaxWidth(),
                content = {
                    entries.forEachIndexed { index, entry ->
                        val cardSide = if (index == 0) LogbookRoomSide.Mine else LogbookRoomSide.Rival
                        val mascot = if (index == 0) mineMascot else rivalMascot
                        Box(
                            Modifier.width(cardWidth)
                                .clickable(role = Role.Button,
                                    onClickLabel = if (index == 0) "Mostrar mi tarjeta" else "Mostrar tarjeta rival") {
                                    if (side != cardSide) side = cardSide
                                },
                        ) {
                            LogbookCardFace(requireNotNull(entry), mascot, section, recessed = side != cardSide) { offset ->
                                if (sectionOffsets[index] != offset) sectionOffsets[index] = offset
                            }
                            if (side != cardSide) {
                                Image(mascot, null, Modifier.align(Alignment.TopEnd).padding(12.dp).size(32.dp))
                            }
                        }
                    }
                },
            ) { measurables, constraints ->
                val cardConstraints = constraints.copy(
                    minWidth = cardWidth.roundToPx(), maxWidth = cardWidth.roundToPx(),
                    minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity,
                )
                val cards = measurables.map { it.measure(cardConstraints) }
                val cardHeight = cards.maxOf { it.height }
                val shiftY = if (sectionOffsets.all { it > 0 }) {
                    (cardHeight - sectionOffsets.min() + 8.dp.roundToPx()).coerceAtLeast(0)
                } else 118.dp.roundToPx()
                val height = cardHeight + shiftY
                val start = (constraints.maxWidth - cardWidth.roundToPx() - shiftX.roundToPx()) / 2
                layout(constraints.maxWidth, height) {
                    cards.forEachIndexed { index, card ->
                        val depth = if (index == 0) progress else 1f - progress
                        card.placeRelative(
                            x = start + (shiftX.toPx() * depth).toInt(),
                            y = (shiftY * depth).toInt(),
                            zIndex = 1f - depth,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("1 vs 1. Código: ${room.code}", color = colors.primary.copy(alpha = 0.65f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun LogbookCardFace(entry: LogbookRoomStanding, mascot: Painter, section: LogbookRoomSection, recessed: Boolean, onSectionOffset: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val stats = entry.stats
    val large = LocalDensity.current.fontScale > 1.5f
    Surface(
        Modifier.fillMaxWidth().heightIn(min = 385.dp), shape = RoundedCornerShape(20.dp),
        color = colors.surface, contentColor = colors.primary, border = BorderStroke(2.dp, colors.primary), shadowElevation = 4.dp,
    ) {
        Box {
            Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.fillMaxWidth().padding(top = 32.dp, start = 54.dp, end = 54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stats.team.name, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${stats.member.name} · ${entry.points?.toString() ?: "—"} pts", color = colors.primary.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(12.dp))
                Image(
                    mascot,
                    null, Modifier.width(170.dp).height(160.dp).offset(x = 10.dp),
                )
                Spacer(Modifier.height(6.dp))
                LogbookCardDecoration(recessed)
                Spacer(Modifier.height(6.dp))
                Text(when (section) { LogbookRoomSection.Data -> "Datos"; LogbookRoomSection.Goals -> "Goles"; LogbookRoomSection.Stats -> "Stats" }, modifier = Modifier.onGloballyPositioned { onSectionOffset(it.positionInParent().y.toInt()) },
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                when (section) {
                    LogbookRoomSection.Data -> {
                        if (large) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                LogbookCardMetric("JUG", stats.team.played.toString())
                                LogbookCardMetric("PG", stats.wins.toString(), awarded = 0 in entry.awarded)
                                LogbookCardMetric("PP", stats.losses.toString(), awarded = 1 in entry.awarded)
                                LogbookCardMetric("PE", stats.draws.toString())
                                LogbookCardMetric("%V", stats.winRate.toString(), awarded = 2 in entry.awarded)
                            }
                        } else Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            LogbookCardMetric("JUG", stats.team.played.toString(), Modifier.weight(1.5f), prominent = true)
                            listOf("PG" to stats.wins, "PP" to stats.losses, "PE" to stats.draws, "%V" to stats.winRate).forEach { (label, value) ->
                                LogbookCardMetric(label, value.toString(), Modifier.weight(1f), compact = true, awarded = when (label) { "PG" -> 0; "PP" -> 1; "%V" -> 2; else -> -1 } in entry.awarded)
                            }
                        }
                    }
                    LogbookRoomSection.Goals -> {
                        val difference = if (stats.team.difference > 0) "+${stats.team.difference}" else stats.team.difference.toString()
                        val metrics = listOf("GA" to stats.team.goalsFor.toString(), "GC" to stats.against.toString(), "DIF" to difference)
                        if (large) Column { metrics.forEachIndexed { index, (label, value) -> LogbookCardMetric(label, value, awarded = index + 3 in entry.awarded, goals = true) } }
                        else Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) { metrics.forEachIndexed { index, (label, value) -> LogbookCardMetric(label, value, Modifier.weight(1f), awarded = index + 3 in entry.awarded, goals = true) } }
                    }
                    LogbookRoomSection.Stats -> {
                        val metrics = listOf(Triple("Goleador", stats.scorer, LogbookCounter.Goals), Triple("Asistidor", stats.assister, LogbookCounter.Assists), Triple("MVP", stats.mvp, LogbookCounter.Mvp))
                        if (large) Column { metrics.forEachIndexed { index, (label, player, counter) -> LogbookCardMetric(label, (player?.count(counter) ?: 0).toString(), name = player?.name, labelAbove = true, awarded = index + 6 in entry.awarded) } }
                        else Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) { metrics.forEachIndexed { index, (label, player, counter) -> LogbookCardMetric(label, (player?.count(counter) ?: 0).toString(), Modifier.weight(1f), player?.name, labelAbove = true, awarded = index + 6 in entry.awarded) } }
                    }
                }
            }
            Box(
                Modifier.padding(start = 24.dp).width(34.dp).height(80.dp)
                    .clip(RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp)).background(colors.primary),
            ) {
                Column(Modifier.fillMaxSize().padding(top = 21.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                    Text(entry.position, color = colors.onPrimary, fontSize = 26.sp, lineHeight = 28.sp, fontWeight = FontWeight.Black)
                    Canvas(Modifier.size(20.dp)) {
                        drawCircle(colors.onPrimary, radius = size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
                        drawCircle(colors.onPrimary, radius = 4.dp.toPx())
                    }
                }
            }
        }
    }
}

@Composable
private fun LogbookCardDecoration(recessed: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(25.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HorizontalDivider(Modifier.weight(1f), thickness = 1.5.dp, color = colors.primary)
        listOf(
            Res.drawable.logbook_roster_circle_check,
            Res.drawable.logbook_card_cancel_circle,
            Res.drawable.logbook_card_minus_sign_circle,
            Res.drawable.logbook_card_activity_circle,
        ).forEach { icon ->
            Box(Modifier.size(16.dp).background(colors.primary), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), null, Modifier.size(12.dp), tint = colors.onPrimary)
            }
        }
        HorizontalDivider(Modifier.weight(1f).alpha(if (recessed) 0f else 1f), thickness = 1.5.dp, color = colors.primary)
    }
}

@Composable
private fun LogbookCardMetric(
    label: String, value: String, modifier: Modifier = Modifier, name: String? = null,
    prominent: Boolean = false, compact: Boolean = false, labelAbove: Boolean = false, awarded: Boolean = false, goals: Boolean = false,
) {
    val color = MaterialTheme.colorScheme.primary.copy(alpha = if (awarded) 1f else 0.65f)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (labelAbove) Text(label, color = MaterialTheme.colorScheme.primary, fontSize = 8.sp, lineHeight = 10.sp, fontWeight = FontWeight.Black, maxLines = 1)
        val font = if (prominent) 40 else if (compact) 20 else if (value.length > 4) 22 else if (goals) 29 else 31
        Text(
            value, modifier = Modifier.fillMaxWidth(), color = color, fontSize = font.sp,
            autoSize = if (prominent) androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = font.sp) else null,
            lineHeight = (font + 5).sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 1,
        )
        if (!labelAbove) Text(label, color = color, fontSize = if (compact) 8.sp else 12.sp, lineHeight = if (compact) 10.sp else 16.sp, textAlign = TextAlign.Center)
        if (labelAbove) Text(name ?: "—", Modifier.height(with(LocalDensity.current) { 24.sp.toDp() }), color = color, fontSize = 9.sp, lineHeight = 12.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Box(Modifier.fillMaxWidth().height(with(LocalDensity.current) { 16.sp.toDp() }), contentAlignment = Alignment.Center) {
            if (awarded) Text("✓", Modifier.semantics { contentDescription = "$label aporta un punto" }, color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}
