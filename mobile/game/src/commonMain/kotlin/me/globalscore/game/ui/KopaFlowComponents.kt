package me.globalscore.game.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.game.generated.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import kotlin.math.min

internal val FlowPurple = Color(0xFF694AFF)
internal val FlowMuted = Color(0xFF9B87FF)
internal val FlowPale = Color(0xFFF0ECFF)
internal val FlowBorder = Color(0xFFD4C9FF)

@Composable
internal fun KopaFlowFrame(content: @Composable BoxScope.(Float) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
        val scale = min(maxWidth.value / 402f, maxHeight.value / 874f)
        Box(Modifier.size((402 * scale).dp, (874 * scale).dp)) { content(scale) }
    }
}

@Composable
internal fun FlowIcon(resource: DrawableResource, label: String?, modifier: Modifier, tint: Color = FlowPurple) {
    Image(painterResource(resource), label, modifier, colorFilter = ColorFilter.tint(tint))
}

internal val LocalKopaTrainerAvatar = androidx.compose.runtime.staticCompositionLocalOf<
    (@Composable (Modifier, @Composable () -> Unit) -> Unit)?
> { null }

@Composable
internal fun KopaTrainerAvatar(fallback: @Composable () -> Unit = {}) {
    val avatar = LocalKopaTrainerAvatar.current
    if (avatar == null) fallback() else avatar(Modifier.fillMaxSize().clip(CircleShape), fallback)
}

@Composable
internal fun KopaProfileAvatar(scale: Float, outline: Color, enabled: Boolean, onProfile: () -> Unit) {
    Box(
        Modifier.offset((20 * scale).dp, (20 * scale).dp).size((61 * scale).dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF4630EE), Color(0xFF8064FF))))
            .border((1.5f * scale).dp, outline, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onProfile)
            .semantics { contentDescription = "Abrir perfil" }
    ) { KopaTrainerAvatar() }
}

@Composable
internal fun FlowHeader(username: String, scale: Float, director: Boolean, onProfile: () -> Unit, onAccount: () -> Unit, onExit: () -> Unit, enabled: Boolean = true) {
    KopaProfileAvatar(scale, FlowBorder, enabled, onProfile)
    Column(Modifier.offset((96 * scale).dp, (26 * scale).dp).width((164 * scale).dp)) {
        Text(username, color = FlowPurple, fontSize = (26 * scale).sp, lineHeight = (29 * scale).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (director) "Director técnico" else "temp. 26/27", color = FlowMuted, fontSize = (15 * scale).sp, lineHeight = (19 * scale).sp)
    }
    listOf(Triple(if (director) Res.drawable.kopa_settings else Res.drawable.kopa_badge, if (director) "Ajustes" else "Plus", onAccount), Triple(if (director) Res.drawable.kopa_home else Res.drawable.kopa_notification, if (director) "Volver al inicio de KOPA" else "Notificaciones", onExit)).forEachIndexed { index, (icon, label, action) ->
        Box(Modifier.offset(((if (index == 0) 270 else 331) * scale).dp, (27 * scale).dp).size((51 * scale).dp).clip(CircleShape).border((.7f * scale).dp, FlowBorder.copy(alpha = .5f), CircleShape).clickable(enabled = enabled, onClick = action), contentAlignment = Alignment.Center) {
            FlowIcon(icon, label, Modifier.size((28 * scale).dp))
        }
    }
    if (!director) Box(Modifier.offset((301 * scale).dp, (29 * scale).dp).size((26 * scale).dp, (16 * scale).dp).background(FlowPurple, CircleShape), contentAlignment = Alignment.Center) {
        Text("plus", color = Color.White, fontSize = (9 * scale).sp, lineHeight = (11 * scale).sp)
    }
}

@Composable
internal fun FlowGameNavigation(scale: Float, onExit: () -> Unit, onAccount: () -> Unit, onUnavailable: () -> Unit) {
    Box(Modifier.offset((22 * scale).dp, (796 * scale).dp).size((358 * scale).dp, (60 * scale).dp).background(FlowBorder, CircleShape))
    Row(Modifier.offset((22 * scale).dp, (793 * scale).dp).size((358 * scale).dp, (59 * scale).dp).background(Color.White, CircleShape).border((1 * scale).dp, FlowBorder, CircleShape).padding((7 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(Triple(Res.drawable.kopa_home, "Inicio", onExit), Triple(Res.drawable.kopa_ranking, "Ranking", onUnavailable), Triple(Res.drawable.kopa_stats, "Estadísticas", onUnavailable), Triple(Res.drawable.kopa_user, "Cuenta", onAccount)).forEach { (icon, label, action) ->
            Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).clickable(onClick = action), contentAlignment = Alignment.Center) { FlowIcon(icon, label, Modifier.size((26 * scale).dp)) }
        }
        Row(Modifier.width((115 * scale).dp).fillMaxHeight().background(FlowPurple, CircleShape), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            FlowIcon(Res.drawable.kopa_football, null, Modifier.size((27 * scale).dp), Color.White)
            Spacer(Modifier.width((7 * scale).dp))
            Text("Game", color = Color.White, fontSize = (21 * scale).sp)
        }
    }
}

@Composable
internal fun FlowProcessActions(scale: Float, onBack: () -> Unit, onHome: () -> Unit) {
    Box(Modifier.offset((20 * scale).dp, (24 * scale).dp).size((48 * scale).dp).clip(CircleShape).border((1 * scale).dp, FlowBorder.copy(alpha = .5f), CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
        FlowIcon(Res.drawable.kopa_arrow, "Retroceder", Modifier.size((25 * scale).dp).graphicsLayer { scaleX = -1f })
    }
    Box(Modifier.offset((334 * scale).dp, (24 * scale).dp).size((48 * scale).dp).clip(CircleShape).background(FlowPurple).border((2 * scale).dp, FlowBorder, CircleShape).clickable(onClick = onHome), contentAlignment = Alignment.Center) {
        FlowIcon(Res.drawable.kopa_home, "Volver a la zona de juegos", Modifier.size((26 * scale).dp), Color.White)
    }
}

internal fun cardClubName(name: String): String = if (name.length <= 10) name else name.take(10) + "."

internal fun Modifier.fullClubName(name: String): Modifier = clearAndSetSemantics {
    contentDescription = name
}
