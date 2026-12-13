package me.globalscore.app.features.logbook

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.shared.generated.resources.*
import me.globalscore.app.features.home.RemoteImage
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.painterResource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val logbookGames = listOf("FIFA", "FC Mobile", "EA FC", "PES", "eFootball", "DLS", "Otro")
internal val logbookFormations = listOf("4-3-3", "4-4-2", "4-2-3-1", "3-5-2", "5-3-2", "4-1-4-1", "3-4-3", "4-5-1")

@Composable
internal fun LogbookTheme(dark: Boolean, content: @Composable () -> Unit) {
    val font = FontFamily(Font(Res.font.elms_regular), Font(Res.font.elms_bold, FontWeight.Bold))
    val type = Typography().let {
        it.copy(
            headlineLarge = it.headlineLarge.copy(fontFamily = font, fontWeight = FontWeight.Black, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.5).sp),
            headlineSmall = it.headlineSmall.copy(fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 29.sp),
            titleLarge = it.titleLarge.copy(fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 29.sp),
            titleMedium = it.titleMedium.copy(fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 23.sp),
            bodyLarge = it.bodyLarge.copy(fontFamily = font, fontSize = 16.sp, lineHeight = 22.sp),
            bodyMedium = it.bodyMedium.copy(fontFamily = font, fontSize = 14.sp, lineHeight = 20.sp),
            bodySmall = it.bodySmall.copy(fontFamily = font, fontSize = 12.sp, lineHeight = 16.sp),
            labelLarge = it.labelLarge.copy(fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp),
            labelMedium = it.labelMedium.copy(fontFamily = font, fontSize = 12.sp, lineHeight = 16.sp),
            labelSmall = it.labelSmall.copy(fontFamily = font, fontSize = 10.sp, lineHeight = 13.sp),
        )
    }
    val colors = if (dark) darkColorScheme(
        primary = Color(0xFFB9AAFF), onPrimary = Color(0xFF201A34), primaryContainer = Color(0xFF3A2C55),
        background = Color(0xFF151024), surface = Color(0xFF201A34), surfaceVariant = Color(0xFF2D2443),
        onBackground = Color(0xFFEDE7FF), onSurface = Color(0xFFEDE7FF), onSurfaceVariant = Color(0xFFD5CAE9),
        outline = Color(0xFF51465E), tertiary = Color(0xFF674FFF), onTertiary = Color.White,
    ) else lightColorScheme(
        primary = Color(0xFF674FFF), onPrimary = Color.White, primaryContainer = Color(0xFFE4DAFF),
        background = Color.White, surface = Color.White, surfaceVariant = Color(0xFFF7F4FD),
        onBackground = Color(0xFF292333), onSurface = Color(0xFF292333), onSurfaceVariant = Color(0xFF9281C8),
        outline = Color(0xFFDFDCE4), tertiary = Color(0xFF674FFF), onTertiary = Color.White,
    )
    MaterialTheme(colorScheme = colors, typography = type, content = content)
}

internal enum class LogbookSymbol { Back, Delete, Switch, Edit, Finish, Gamepad, Handle, FlipPrevious, FlipNext, Pitch, Ball, Player, Sort, Down, Copy }

@Composable
internal fun LogbookGlyph(symbol: LogbookSymbol, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val resource = when (symbol) {
        LogbookSymbol.Back -> Res.drawable.logbook_back
        LogbookSymbol.Delete -> Res.drawable.logbook_trash
        LogbookSymbol.Switch -> Res.drawable.logbook_switch
        LogbookSymbol.Sort -> Res.drawable.logbook_sort
        LogbookSymbol.Edit -> Res.drawable.profile_pencil
        LogbookSymbol.Pitch -> Res.drawable.logbook_pitch
        LogbookSymbol.Ball -> Res.drawable.huge_football
        LogbookSymbol.Player -> Res.drawable.huge_user_warning_02
        LogbookSymbol.Down -> Res.drawable.logbook_disclosure
        LogbookSymbol.Finish -> Res.drawable.logbook_finish
        LogbookSymbol.Gamepad -> Res.drawable.logbook_gamepad
        LogbookSymbol.Handle -> Res.drawable.logbook_counter_handle
        LogbookSymbol.FlipPrevious -> Res.drawable.logbook_flip_previous
        LogbookSymbol.FlipNext -> Res.drawable.logbook_flip_next
        LogbookSymbol.Copy -> Res.drawable.logbook_copy
    }
    Icon(painterResource(resource), null, modifier, tint = color)
}

@Composable
internal fun LogbookAction(
    symbol: LogbookSymbol, label: String, enabled: Boolean = true, circle: Boolean = true, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(48.dp).semantics { contentDescription = label }
            .clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(40.dp).border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape).background(if (circle) Color.Black.copy(alpha = 0.32f) else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            LogbookGlyph(symbol, Modifier.size(22.dp), Color.White.copy(alpha = if (enabled) 1f else 0.4f))
        }
    }
}

@Composable
internal fun LogbookHeader(
    team: LogbookTeam?, avatar: String?, banner: String?, room: Boolean = false,
    enabled: Boolean = true, onBack: () -> Unit, onAdd: (() -> Unit)?, backEnabled: Boolean = true,
    pinnedCode: String? = null, onPinned: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val overlap = if (room) 89.dp else 74.dp
    val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    if (room) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(80.dp + statusInset).background(colors.tertiary)) {
                RemoteImage(banner, Modifier.matchParentSize().graphicsLayer { alpha = 0.65f }, ContentScale.Crop)
                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.35f)))
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(24.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, colors.background))))
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp + statusInset),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    LogbookAction(LogbookSymbol.Back, "Volver", backEnabled, onClick = onBack)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), content = actions)
                }
            }
            if (pinnedCode != null) {
                Row(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = onPinned != null, role = Role.Button) { onPinned?.invoke() }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    LogbookStar(false, Modifier.size(17.dp))
                    Text(pinnedCode, color = colors.primary, fontWeight = FontWeight.Bold,
                        textDecoration = TextDecoration.Underline, maxLines = 1)
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(299.dp - overlap + statusInset)) {
            Box(Modifier.fillMaxWidth().height(176.dp + statusInset).background(colors.tertiary)) {
                RemoteImage(banner, Modifier.matchParentSize().graphicsLayer { alpha = 0.9f }, ContentScale.Crop)
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(48.dp).background(Brush.verticalGradient(listOf(Color.Transparent, colors.background))))
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp + statusInset),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    LogbookAction(LogbookSymbol.Back, "Volver", backEnabled, onClick = onBack)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), content = actions)
                }
            }
            Box(Modifier.align(Alignment.TopCenter).offset(y = 176.dp + statusInset - overlap).size(123.dp)) {
                Surface(
                    Modifier.fillMaxSize(), shape = CircleShape, color = colors.tertiary,
                    border = BorderStroke(3.dp, colors.background),
                ) { RemoteImage(avatar, Modifier.fillMaxSize(), ContentScale.Crop) }
                if (onAdd != null) {
                    Box(
                        Modifier.align(Alignment.BottomEnd).offset(y = 4.dp).size(40.dp)
                            .semantics { contentDescription = "Crear nuevo equipo" }
                            .clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onAdd),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(shape = CircleShape, color = colors.surface, border = BorderStroke(1.dp, colors.outline)) {
                            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                                Canvas(Modifier.size(12.dp)) {
                                    drawLine(colors.primary, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.5.dp.toPx(), StrokeCap.Round)
                                    drawLine(colors.primary, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.5.dp.toPx(), StrokeCap.Round)
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            team?.name ?: "Mi equipo", modifier = Modifier.padding(horizontal = 20.dp),
            style = MaterialTheme.typography.titleLarge, color = colors.primary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(2.dp))
        Row(
            Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LogbookGlyph(LogbookSymbol.Pitch, Modifier.size(19.dp))
            Text(team?.formation ?: "—", color = colors.primary.copy(alpha = 0.7f), fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            LogbookGlyph(LogbookSymbol.Gamepad, Modifier.size(20.dp))
            Text(team?.game ?: "—", color = colors.primary.copy(alpha = 0.7f), fontWeight = FontWeight.Bold)
            if (pinnedCode != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = onPinned != null, role = Role.Button) { onPinned?.invoke() }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LogbookStar(false, Modifier.size(17.dp))
                    Text(pinnedCode, color = colors.primary, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun <T> LogbookTabs(
    options: List<Pair<T, String>>, selected: T, enabled: Boolean = true,
    modifier: Modifier = Modifier, onSelect: (T) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val vertical = LocalDensity.current.fontScale > 1.5f
    val container = modifier.fillMaxWidth().heightIn(min = 40.dp).clip(if (vertical) RoundedCornerShape(20.dp) else CircleShape)
            .background(colors.surfaceVariant).selectableGroup()
            .border(BorderStroke(1.dp, colors.outline), if (vertical) RoundedCornerShape(20.dp) else CircleShape).padding(4.dp)
    if (vertical) {
        Column(container) {
            options.forEach { (value, label) ->
                LogbookTab(label, value == selected, enabled, Modifier.fillMaxWidth()) { onSelect(value) }
            }
        }
    } else {
        Row(container) {
            options.forEach { (value, label) ->
                LogbookTab(label, value == selected, enabled, Modifier.weight(1f)) { onSelect(value) }
            }
        }
    }
}

@Composable
private fun LogbookTab(label: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.heightIn(min = 32.dp).clip(CircleShape)
            .background(if (selected) colors.primary else Color.Transparent)
            .selectable(selected, enabled, Role.Tab, onClick = onSelect).padding(horizontal = 5.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (selected) colors.onPrimary else colors.primary.copy(alpha = 0.7f), fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun LogbookRoomLink(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        label, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 6.dp, horizontal = 20.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), fontWeight = FontWeight.Bold,
        textDecoration = TextDecoration.Underline, textAlign = TextAlign.Center, maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun LogbookStar(filled: Boolean, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val path = Path()
        for (i in 0 until 10) {
            val angle = (-90 + i * 36) * PI / 180
            val radius = size.minDimension * if (i % 2 == 0) 0.46f else 0.23f
            val x = size.width / 2 + cos(angle).toFloat() * radius
            val y = size.height / 2 + sin(angle).toFloat() * radius
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        if (filled) drawPath(path, color) else drawPath(path, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
    }
}
