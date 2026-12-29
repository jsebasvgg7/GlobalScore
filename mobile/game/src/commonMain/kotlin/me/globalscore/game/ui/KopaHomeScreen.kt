package me.globalscore.game.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.game.generated.resources.*
import me.globalscore.game.career.Season
import me.globalscore.game.career.penaltyShootout
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import kotlin.math.min

private val KopaPurple = Color(0xFF694AFF)
private val KopaSoftPurple = Color(0xFF9B87FF)
private val KopaBorder = Color(0xFFD4C9FF)

internal enum class KopaHomeAction(val label: String) {
    NEW_CAREER("Crear nueva carrera"),
    CONTINUE_CAREER("Continuar carrera"),
    RESUME_MATCH("Reanudar partido"),
    CONFIRM_RESULT("Confirmar resultado")
}

internal fun kopaHomeAction(season: Season?): KopaHomeAction {
    if (season == null) return KopaHomeAction.NEW_CAREER
    val active = season.active ?: return KopaHomeAction.CONTINUE_CAREER
    val shootout = season.penaltyShootout(active)
    return if (!active.finished || shootout != null && active.penaltyKicksPlayed < shootout.kicks.size) {
        KopaHomeAction.RESUME_MATCH
    } else KopaHomeAction.CONFIRM_RESULT
}

@Composable
fun KopaHomeScreen(
    username: String,
    seasonLabel: String,
    seasonYear: String?,
    progressLabel: String,
    progress: Float?,
    actionLabel: String,
    enabled: Boolean,
    titleFont: FontFamily,
    onContinue: () -> Unit,
    onPlus: () -> Unit,
    onNotifications: () -> Unit,
    onHome: () -> Unit,
    onRanking: () -> Unit,
    onStats: () -> Unit,
    modifier: Modifier = Modifier,
    hostHeader: (@Composable () -> Unit)? = null,
    preparationStatus: (@Composable () -> Unit)? = null,
    reviewSync: (() -> Unit)? = null,
    showNavigation: Boolean = true,
    dark: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val background = if (dark) colors.background else Color.White
    val heading = if (dark) colors.primary else KopaPurple
    val supporting = if (dark) colors.onSurfaceVariant else KopaSoftPurple
    val progressTrack = if (dark) colors.surface else Color(0xFFF0ECFF)
    val progressBorder = if (dark) colors.primary.copy(alpha = .35f) else KopaBorder
    BoxWithConstraints(modifier.fillMaxSize().background(background).windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
        val scale = min(maxWidth.value / 402f, maxHeight.value / 874f)
        val textStyle = MaterialTheme.typography.bodyLarge.copy(color = supporting, fontSize = (16 * scale).sp, lineHeight = (21 * scale).sp)
        Box(Modifier.size((402 * scale).dp, (874 * scale).dp)) {
            if (hostHeader == null) {
                Box(Modifier.offset((20 * scale).dp, (20 * scale).dp).size((61 * scale).dp).background(Brush.verticalGradient(listOf(Color(0xFF4630EE), Color(0xFF8064FF))), CircleShape).border((1.5f * scale).dp, KopaBorder, CircleShape))
                Column(Modifier.offset((96 * scale).dp, (26 * scale).dp).width((164 * scale).dp)) {
                    Text(username, color = KopaPurple, fontSize = (26 * scale).sp, lineHeight = (29 * scale).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(seasonYear?.let { "temp. $it" } ?: "Director técnico",
                        style = textStyle.copy(fontSize = (16 * scale).sp, lineHeight = (20 * scale).sp))
                }
                Box(Modifier.offset((265 * scale).dp, (27 * scale).dp).size((51 * scale).dp).border((.7f * scale).dp, KopaBorder.copy(alpha = .5f), CircleShape).clip(CircleShape).clickable(onClick = onPlus), contentAlignment = Alignment.Center) {
                    KopaIcon(Res.drawable.kopa_badge, "Plus", Modifier.size((29 * scale).dp))
                }
                Box(Modifier.offset((301 * scale).dp, (29 * scale).dp).size((26 * scale).dp, (16 * scale).dp).background(KopaPurple, CircleShape), contentAlignment = Alignment.Center) {
                    Text("plus", color = Color.White, fontSize = (9 * scale).sp, lineHeight = (11 * scale).sp)
                }
                Box(Modifier.offset((331 * scale).dp, (27 * scale).dp).size((51 * scale).dp).border((.7f * scale).dp, KopaBorder.copy(alpha = .5f), CircleShape).clip(CircleShape).clickable(onClick = onNotifications), contentAlignment = Alignment.Center) {
                    KopaIcon(Res.drawable.kopa_notification, "Notificaciones", Modifier.size((27 * scale).dp))
                }
            }
            Text("KOPA", Modifier.offset(y = (120 * scale).dp).fillMaxWidth(), color = heading, fontFamily = titleFont, fontSize = (76 * scale).sp, lineHeight = (84 * scale).sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text("Kiryx · Objetivos · Partidos · Ascenso", Modifier.offset(y = (220 * scale).dp).fillMaxWidth(), style = textStyle.copy(fontSize = (14 * scale).sp, lineHeight = (18 * scale).sp), textAlign = TextAlign.Center)
            Image(painterResource(Res.drawable.kopa_tactics), null, Modifier.offset((91 * scale).dp, (294 * scale).dp).size((63 * scale).dp, (75 * scale).dp))
            Image(painterResource(Res.drawable.kopa_kiryx), "Kiryx", Modifier.offset((143 * scale).dp, (310 * scale).dp).size((120 * scale).dp, (127 * scale).dp))
            Image(painterResource(Res.drawable.kopa_ball), null, Modifier.offset((258 * scale).dp, (397 * scale).dp).size((42 * scale).dp, (45 * scale).dp))
            Text("Modo carrera", Modifier.offset(y = (488 * scale).dp).fillMaxWidth(), color = heading, fontWeight = FontWeight.Bold, fontSize = (30 * scale).sp, lineHeight = (36 * scale).sp, textAlign = TextAlign.Center)
            if (preparationStatus != null) {
                Column(Modifier.offset(y = (537 * scale).dp).fillMaxWidth().padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) { preparationStatus() }
            } else {
                Text(seasonLabel, Modifier.offset((24 * scale).dp, (537 * scale).dp).width((354 * scale).dp), style = textStyle, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(progressLabel, Modifier.offset((24 * scale).dp, (558 * scale).dp).width((354 * scale).dp), style = textStyle, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (progress != null) {
                    Box(
                        Modifier.align(Alignment.TopCenter).offset(y = (593 * scale).dp)
                            .size((164 * scale).dp, (8 * scale).dp).clip(CircleShape)
                            .background(progressTrack).border((.7f * scale).dp, progressBorder, CircleShape)
                            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) }
                    ) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(progress)
                            .background(Brush.horizontalGradient(listOf(KopaPurple, KopaSoftPurple)), CircleShape))
                    }
                }
            }
            val careerPress = remember { MutableInteractionSource() }
            if (preparationStatus == null) Button(
                onClick = onContinue, interactionSource = careerPress, enabled = enabled,
                modifier = Modifier.align(Alignment.TopCenter).offset(y = ((if (hostHeader != null) 635 else if (progress == null) 651 else 667) * scale).dp)
                    .width(((if (hostHeader == null) 268 else 230) * scale).dp)
                    .then(if (hostHeader == null) Modifier.heightIn(min = 48.dp)
                        else Modifier.minimumInteractiveComponentSize().height(40.dp))
                    .kopaPressFeedback(careerPress),
                contentPadding = PaddingValues(horizontal = (15 * scale).dp, vertical = (6 * scale).dp),
                colors = ButtonDefaults.buttonColors(containerColor = KopaPurple, contentColor = Color.White), shape = CircleShape
            ) {
                Text(actionLabel, fontSize = ((if (hostHeader == null) 21 else 19) * scale).sp, lineHeight = (26 * scale).sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased((16 * scale).sp, (21 * scale).sp, (1 * scale).sp))
            }
            if (reviewSync != null) {
                TextButton(reviewSync, Modifier.align(Alignment.TopCenter).offset(y = (699 * scale).dp)) {
                    Text("Revisar guardados")
                }
            }
            if (showNavigation) {
                Box(Modifier.offset((22 * scale).dp, (796 * scale).dp).size((358 * scale).dp, (60 * scale).dp).background(KopaBorder, CircleShape))
                Row(Modifier.offset((22 * scale).dp, (793 * scale).dp).size((358 * scale).dp, (59 * scale).dp).background(Color.White, CircleShape).border((1 * scale).dp, KopaBorder, CircleShape).padding((7 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(Triple(Res.drawable.kopa_home, "Inicio", onHome), Triple(Res.drawable.kopa_ranking, "Ranking", onRanking), Triple(Res.drawable.kopa_stats, "Estadísticas", onStats)).forEach { (icon, label, action) ->
                        Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).clickable(onClick = action), contentAlignment = Alignment.Center) { KopaIcon(icon, label, Modifier.size((26 * scale).dp)) }
                    }
                    Row(Modifier.width((115 * scale).dp).fillMaxHeight().background(KopaPurple, CircleShape), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        KopaIcon(Res.drawable.kopa_football, null, Modifier.size((27 * scale).dp), Color.White)
                        Spacer(Modifier.width((7 * scale).dp))
                        Text("Game", color = Color.White, fontSize = (21 * scale).sp)
                    }
                }
            }
        }
        if (hostHeader != null) Box(Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp)) { hostHeader() }
    }
}

@Composable
private fun KopaIcon(resource: DrawableResource, label: String?, modifier: Modifier, tint: Color = KopaPurple) {
    Image(painterResource(resource), label, modifier, colorFilter = ColorFilter.tint(tint))
}
