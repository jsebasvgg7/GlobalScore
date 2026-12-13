package me.globalscore.app.features.logbook

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.shared.generated.resources.Res
import globalscore.shared.generated.resources.huge_arrow_right_01
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs

@Composable
internal fun LogbookRecord(team: LogbookTeam, enabled: Boolean, onTopScorer: (String) -> Unit, onChange: (LogbookCounter, Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val played = team.played
    val wins = team.count(LogbookCounter.Wins)
    val winRate = if (played == 0L) 0 else (wins * 100L + played / 2) / played
    val accessible = LocalDensity.current.fontScale > 1.5f
    val metrics = listOf("Ganados" to LogbookCounter.Wins, "Empatados" to LogbookCounter.Draws, "Perdidos" to LogbookCounter.Losses)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(20.dp))
        Text("$played partidos jugados · $winRate% de victorias", maxLines = 1, fontSize = 12.sp, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp), color = colors.primary.copy(alpha = 0.65f), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        if (accessible) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                metrics.forEach { (label, counter) ->
                    LogbookRecordRing(label, team.count(counter), enabled, maximum = 160.dp) { onChange(counter, it) }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                metrics.forEach { (label, counter) ->
                    LogbookRecordRing(label, team.count(counter), enabled, Modifier.weight(1f)) { onChange(counter, it) }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = colors.primary.copy(alpha = 0.35f))
        Spacer(Modifier.height(12.dp))
        Text("Goles", Modifier.fillMaxWidth().padding(horizontal = 14.dp), color = colors.primary, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        if (accessible) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LogbookGoalRow("GA", team.goalsFor)
                LogbookGoalRow("GC", team.count(LogbookCounter.Conceded).toLong())
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    LogbookStep("−", "Restar goles en contra", enabled && team.count(LogbookCounter.Conceded) > 0) { onChange(LogbookCounter.Conceded, -1) }
                    LogbookCounterHandle(true, enabled) { onChange(LogbookCounter.Conceded, it) }
                    LogbookStep("+", "Sumar goles en contra", enabled && team.count(LogbookCounter.Conceded) < Int.MAX_VALUE) { onChange(LogbookCounter.Conceded, 1) }
                }
                LogbookDifference(team, Modifier.fillMaxWidth())
            }
        } else Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.width(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                LogbookStep("+", "Sumar goles en contra", enabled && team.count(LogbookCounter.Conceded) < Int.MAX_VALUE) { onChange(LogbookCounter.Conceded, 1) }
                LogbookCounterHandle(true, enabled) { onChange(LogbookCounter.Conceded, it) }
                LogbookStep("−", "Restar goles en contra", enabled && team.count(LogbookCounter.Conceded) > 0) { onChange(LogbookCounter.Conceded, -1) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LogbookGoalRow("GA", team.goalsFor)
                LogbookGoalRow("GC", team.count(LogbookCounter.Conceded).toLong())
            }
            LogbookDifference(team, Modifier.width(100.dp))
        }
        Spacer(Modifier.height(8.dp))
        val top = logbookTopScorer(team)
        Surface(
            onClick = { top?.let { onTopScorer(it.id) } }, enabled = top != null,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp), shape = RoundedCornerShape(12.dp),
            color = colors.surfaceVariant, border = BorderStroke(1.dp, colors.outline),
        ) {
            Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LogbookGlyph(LogbookSymbol.Ball, Modifier.size(24.dp))
                Column(Modifier.weight(1f)) {
                    Text("Máximo goleador", color = colors.primary.copy(alpha = 0.65f), style = MaterialTheme.typography.bodySmall)
                    Text(top?.let { "${it.name} · ${it.count(LogbookCounter.Goals)}" } ?: "Sin goles registrados", color = colors.primary, fontWeight = FontWeight.Bold)
                }
                Icon(painterResource(Res.drawable.huge_arrow_right_01), null, Modifier.size(18.dp), tint = colors.primary)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun LogbookDifference(team: LogbookTeam, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier.heightIn(min = 100.dp), shape = RoundedCornerShape(8.dp), color = colors.primary, contentColor = colors.onPrimary) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Diferencia", style = MaterialTheme.typography.bodySmall)
            val difference = if (team.difference > 0) "+${team.difference}" else team.difference.toString()
            Text(difference, color = colors.onPrimary.copy(alpha = 0.65f), style = MaterialTheme.typography.headlineLarge, fontSize = if (difference.length > 5) 22.sp else 30.sp)
        }
    }
}

@Composable
private fun LogbookGoalRow(label: String, value: Long) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = colors.surfaceVariant, border = BorderStroke(1.dp, colors.outline)) {
        Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = colors.primary.copy(alpha = 0.65f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(value.toString(), color = colors.primary, style = MaterialTheme.typography.headlineLarge, fontSize = if (value.toString().length > 4) 24.sp else 30.sp)
        }
    }
}

@Composable
private fun LogbookRecordRing(label: String, value: Int, enabled: Boolean, modifier: Modifier = Modifier, maximum: Dp = 100.dp, onChange: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.widthIn(max = maximum).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val diameter = minOf(maxWidth, maximum)
            Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val stroke = 8.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                    drawArc(colors.primary.copy(alpha = 0.12f), 270f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    drawArc(colors.primary, 270f, logbookProgress(value.toLong()).fraction * 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                }
                val digits = value.toString().length
                Text(value.toString(), color = colors.primary, style = MaterialTheme.typography.headlineLarge, fontSize = (32f * 3 / digits.coerceAtLeast(3)).coerceAtLeast(12f).sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints {
            Text(label, color = colors.primary.copy(alpha = 0.65f), fontWeight = FontWeight.Bold, fontSize = if (maxWidth < 96.dp) 14.sp else 16.sp, lineHeight = 20.sp, maxLines = 1)
        }
        Row(Modifier.wrapContentWidth(unbounded = true), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            LogbookStep("−", "Restar $label", enabled && value > 0) { onChange(-1) }
            LogbookCounterHandle(false, enabled, onChange = onChange)
            LogbookStep("+", "Sumar $label", enabled && value < Int.MAX_VALUE) { onChange(1) }
        }
    }
}

@Composable
internal fun LogbookStep(symbol: String, label: String, enabled: Boolean, large: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(if (large) 42.dp else 32.dp).semantics { contentDescription = label }.clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center,
    ) { Text(symbol, color = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 0.7f else 0.25f), fontSize = if (large) 22.sp else 16.sp) }
}

@Composable
internal fun LogbookCounterHandle(vertical: Boolean, enabled: Boolean, large: Boolean = false, onChange: (Int) -> Unit) {
    val threshold = with(LocalDensity.current) { 22.dp.toPx() }
    var distance by remember { mutableFloatStateOf(0f) }
    val latestChange by rememberUpdatedState(onChange)
    fun finish() {
        val delta = if (distance > 0) 1 else -1
        if (enabled && abs(distance) >= threshold) latestChange(if (vertical) -delta else delta)
        distance = 0f
    }
    Box(
        Modifier.size(if (large) 42.dp else 32.dp).semantics { contentDescription = if (vertical) "Desliza arriba para sumar o abajo para restar GC" else "Desliza a la derecha para sumar o a la izquierda para restar" }
            .pointerInput(vertical, enabled, threshold) {
                if (enabled) {
                    if (vertical) detectVerticalDragGestures(onDragEnd = ::finish, onDragCancel = { distance = 0f }) { change, amount -> change.consume(); distance += amount }
                    else detectHorizontalDragGestures(onDragEnd = ::finish, onDragCancel = { distance = 0f }) { change, amount -> change.consume(); distance += amount }
                }
            }, contentAlignment = Alignment.Center,
    ) {
        LogbookGlyph(LogbookSymbol.Handle, Modifier.size(if (large) 26.dp else 20.dp).graphicsLayer {
            rotationZ = if (vertical) 90f else 0f
            if (vertical) translationY = distance.coerceIn(-12.dp.toPx(), 12.dp.toPx()) else translationX = distance.coerceIn(-12.dp.toPx(), 12.dp.toPx())
        })
    }
}
