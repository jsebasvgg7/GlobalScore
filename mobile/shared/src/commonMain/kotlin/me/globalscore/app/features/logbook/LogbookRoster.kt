package me.globalscore.app.features.logbook

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import globalscore.shared.generated.resources.*
import org.jetbrains.compose.resources.painterResource

internal data class LogbookPlayerDraft(
    val id: String? = null,
    val name: String,
    val position: String,
    val shirt: String,
    val avatar: String = "light",
    val maradona: Boolean = false,
    val captain: Boolean = false,
    val favorite: Boolean = false,
)

private val rosterMetrics = listOf(
    LogbookCounter.Goals to "Goles", LogbookCounter.Assists to "Asistencias", LogbookCounter.Mvp to "MVP",
)
private const val pageSize = 11

@Composable
internal fun LogbookRoster(
    team: LogbookTeam, focusedId: String?, onFocusHandled: (String) -> Unit,
    editable: Boolean, countersEnabled: Boolean, onChange: (String?, LogbookCounter, Int) -> Unit,
    nomination: @Composable (LogbookPlayer) -> Unit = {},
    onEdit: (LogbookPlayer) -> Unit,
) {
    val players = team.players
    val lastPage = (players.lastIndex / pageSize).coerceAtLeast(0)
    var page by rememberSaveable(team.id) { mutableIntStateOf(0) }
    var selectedId by rememberSaveable(team.id) { mutableStateOf<String?>(null) }
    var rival by rememberSaveable(team.id) { mutableStateOf(false) }
    var metric by rememberSaveable(team.id) { mutableStateOf(LogbookCounter.Goals) }
    val selectedIndex = players.indexOfFirst { it.id == selectedId }
    val activePage = if (!rival && selectedIndex >= 0) selectedIndex / pageSize else page.coerceIn(0, lastPage)
    val pagePlayers = players.drop(activePage * pageSize).take(pageSize)
    val player = if (rival) null else players.getOrNull(selectedIndex) ?: pagePlayers.firstOrNull()
    LaunchedEffect(focusedId, players) {
        val index = players.indexOfFirst { it.id == focusedId }
        if (focusedId != null && index >= 0) {
            selectedId = focusedId
            rival = false
            page = index / pageSize
            metric = LogbookCounter.Goals
            onFocusHandled(focusedId)
        }
    }
    fun changePage(target: Int) {
        page = target
        if (!rival) selectedId = players.getOrNull(target * pageSize)?.id
    }
    val counter = if (player == null) LogbookCounter.OwnGoals else metric
    val value = player?.count(counter) ?: team.count(counter)
    val change: (Int) -> Unit = { onChange(player?.id, counter, it) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                Modifier.fillMaxWidth().heightIn(min = 322.dp), shape = RoundedCornerShape(20.dp),
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary), shadowElevation = 3.dp,
            ) {
                val colors = MaterialTheme.colorScheme
                Box {
                    Column(
                        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 22.dp, bottom = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(player?.name?.uppercase() ?: "RIVAL", color = colors.primary, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                            Text(player?.position?.uppercase() ?: "AUTOGOL", color = colors.primary.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        }
                        Spacer(Modifier.height(4.dp))
                        PlayerAvatar(player?.avatarStyle.orEmpty(), player?.maradona == true, player == null, Modifier.size(126.dp).then(
                            if (player != null) Modifier.semantics { contentDescription = "Editar a ${player.name}" }
                                .clickable(enabled = editable, role = Role.Button) { onEdit(player) } else Modifier,
                        ))
                        PositionIcons(player?.position)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp).selectableGroup()) {
                            if (player == null) {
                                RosterMetric("Autogoles", value, true, Modifier.weight(1f)) {}
                            } else {
                                rosterMetrics.forEach { (option, title) ->
                                    RosterMetric(title, player.count(option), metric == option, Modifier.weight(1f)) { metric = option }
                                }
                            }
                        }
                    }
                    if (player != null) {
                        Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp)) { nomination(player) }
                    }
                    Surface(
                        Modifier.padding(start = 14.dp).width(30.dp).height(57.dp),
                        shape = RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp),
                        color = colors.primary, contentColor = colors.onPrimary,
                    ) {
                        Column(Modifier.fillMaxSize().padding(top = 9.dp, bottom = 7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = if (player == null) Arrangement.Center else Arrangement.SpaceBetween) {
                            when {
                                player == null -> Icon(painterResource(Res.drawable.logbook_roster_user_warning_02), "Rival", Modifier.size(14.dp))
                                player.favorite -> Icon(painterResource(Res.drawable.hall_crown), "Favorito", Modifier.size(14.dp))
                                player.captain -> Text("C", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                else -> Icon(painterResource(positionIcon(player.position)), player.position, Modifier.size(14.dp))
                            }
                            player?.let { Text(it.shirt?.toString() ?: "–", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                LogbookStep("−", "Restar", countersEnabled && value > 0, large = true) { change(-1) }
                LogbookCounterHandle(false, countersEnabled, large = true, onChange = change)
                LogbookStep("+", "Sumar", countersEnabled && value < Int.MAX_VALUE, large = true) { change(1) }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 42.dp).selectableGroup()) {
            repeat(6) { row ->
                Row {
                    repeat(2) { col ->
                        val slot = row * 2 + col
                        val entry = pagePlayers.getOrNull(slot)
                        if (slot == pageSize) {
                            RosterSlot("Rival", "Autogoles del rival", player == null) {
                                page = activePage
                                rival = true
                            }
                        } else if (entry != null) {
                            RosterSlot(entry.shirt?.toString() ?: "–", entry.name, player?.id == entry.id) {
                                page = activePage
                                selectedId = entry.id
                                rival = false
                            }
                        } else {
                            Spacer(Modifier.size(46.dp))
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                RosterArrow(false, "Página anterior", activePage > 0) { changePage(activePage - 1) }
                Text((activePage + 1).toString().padStart(2, '0'), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                RosterArrow(true, "Página siguiente", activePage < lastPage) { changePage(activePage + 1) }
            }
        }
    }
}

@Composable
private fun RosterArrow(next: Boolean, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(32.dp)) {
        DoubleArrow(next, label, if (enabled) 0.85f else 0.35f)
    }
}

@Composable
private fun DoubleArrow(next: Boolean, label: String? = null, alpha: Float = 0.85f) {
    val icon = if (next) Res.drawable.logbook_roster_arrow_right_double else Res.drawable.logbook_roster_arrow_left_double
    Icon(painterResource(icon), label, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = alpha))
}

@Composable
private fun RosterSlot(text: String, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(46.dp).semantics { contentDescription = label }.clip(CircleShape)
        .selectable(selected, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Surface(Modifier.size(37.dp), shape = CircleShape, border = BorderStroke(1.5.dp, colors.primary),
            color = if (selected) colors.primary else colors.surface,
            contentColor = if (selected) colors.onPrimary else colors.primary,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (text == "Rival") Icon(painterResource(Res.drawable.logbook_roster_user_warning_02), null, Modifier.size(24.dp))
                else Text(text, fontSize = 15.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun RosterMetric(label: String, value: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.selectable(selected, role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value.toString(), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1,
            fontWeight = FontWeight.Black, color = colors.primary.copy(alpha = if (selected) 1f else 0.65f),
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 29.sp),
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.primary, textAlign = TextAlign.Center)
        Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) {
            if (selected) Icon(painterResource(Res.drawable.logbook_roster_circle_check), "Estadística seleccionada", Modifier.size(10.dp), tint = colors.primary)
        }
    }
}

private fun positionIcon(position: String?) = when (position) {
    "Delantero" -> Res.drawable.logbook_roster_football
    "Mediocampista" -> Res.drawable.logbook_roster_magic_wand_05
    "Defensa" -> Res.drawable.logbook_roster_shield_01
    else -> Res.drawable.logbook_roster_hands_clapping
}

@Composable
internal fun PositionIcons(selected: String?, onSelect: ((String) -> Unit)? = null, enabled: Boolean = true, large: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        DoubleArrow(false)
        positions.asReversed().forEach { position ->
            val active = position == selected
            val tile = @Composable {
                Box(
                    Modifier.size(if (large) 24.dp else 21.dp).then(if (active) Modifier.border(1.dp, colors.primary).padding(2.dp) else Modifier.padding(2.dp))
                        .background(colors.primary.copy(alpha = if (active) 1f else 0.48f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(positionIcon(position)), position, Modifier.size(if (large) 14.dp else 12.dp), tint = Color.White)
                }
            }
            if (onSelect == null) tile()
            else Box(Modifier.size(if (large) 40.dp else 32.dp).selectable(active, enabled = enabled, role = Role.Button) { onSelect(position) }, contentAlignment = Alignment.Center) { tile() }
        }
        DoubleArrow(true)
    }
}

@Composable
private fun PlayerAvatar(avatar: String, maradona: Boolean, rival: Boolean, modifier: Modifier = Modifier) {
    val image = when {
        rival -> Res.drawable.logbook_player_rival
        maradona -> Res.drawable.logbook_player_maradona
        avatar == "dark" -> Res.drawable.logbook_player_dark
        else -> Res.drawable.logbook_player_light
    }
    Image(painterResource(image), null, modifier.clip(CircleShape))
}

@Composable
internal fun LogbookPlayerEditor(
    initial: LogbookPlayerDraft, players: List<LogbookPlayer>, busy: Boolean, error: String?,
    onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (LogbookPlayerDraft) -> Unit,
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    val colors = MaterialTheme.colorScheme
    val dirty = initial.id == null || draft != initial
    val shirt = draft.shirt.toIntOrNull()
    val duplicate = shirt != null && players.any { it.id != draft.id && it.shirt == shirt }
    val availableShirts = (1..99).filter { number -> players.none { it.id != draft.id && it.shirt == number } }
    fun changeShirt(step: Int) {
        if (availableShirts.isEmpty()) return
        val current = availableShirts.indexOf(draft.shirt.toIntOrNull())
        val next = if (current < 0) 0 else (current + step + availableShirts.size) % availableShirts.size
        draft = draft.copy(shirt = availableShirts[next].toString())
    }
    val valid = draft.name.isNotBlank() && shirt != null && shirt in 1..99 && !duplicate && draft.position in positions
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().imePadding().padding(horizontal = 24.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
            Surface(
                Modifier.widthIn(max = 335.dp).fillMaxWidth().heightIn(max = maxHeight),
                shape = RoundedCornerShape(20.dp), color = colors.surface, contentColor = colors.primary,
                border = BorderStroke(1.5.dp, colors.primary),
            ) {
                Column {
                    Box(Modifier.fillMaxWidth().heightIn(min = 78.dp)) {
                        Surface(
                            Modifier.padding(start = 27.dp).width(42.dp).height(76.dp),
                            shape = RoundedCornerShape(bottomStart = 21.dp, bottomEnd = 21.dp),
                            color = colors.primary, contentColor = colors.onPrimary,
                        ) {
                            Box(Modifier.fillMaxSize().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                                Text(draft.shirt, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Column(Modifier.fillMaxWidth().padding(start = 76.dp, end = 76.dp, top = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            BasicTextField(
                                draft.name, { draft = draft.copy(name = it.take(24)) },
                                Modifier.fillMaxWidth().semantics { contentDescription = "Nombre del jugador" },
                                enabled = !busy, singleLine = true, cursorBrush = SolidColor(colors.primary),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.primary, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                                decorationBox = { field ->
                                    Column {
                                        Box(Modifier.fillMaxWidth()) {
                                            Box(Modifier.fillMaxWidth().padding(horizontal = 15.dp)) { field() }
                                            Icon(painterResource(Res.drawable.profile_pencil), null, Modifier.align(Alignment.CenterEnd).size(12.dp), tint = colors.primary.copy(alpha = 0.5f))
                                        }
                                        HorizontalDivider(Modifier.padding(top = 2.dp), color = colors.primary.copy(alpha = 0.4f))
                                    }
                                },
                            )
                            Text(draft.position.uppercase(), style = MaterialTheme.typography.labelSmall, color = colors.primary.copy(alpha = 0.65f), textAlign = TextAlign.Center)
                        }
                        IconButton(
                            onClick = { if (dirty) onSave(draft) else onDismiss() }, enabled = !busy && (!dirty || valid),
                            modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp),
                        ) {
                            if (dirty) Icon(painterResource(Res.drawable.profile_save), "Guardar jugador", Modifier.size(18.dp), tint = colors.primary)
                            else Text("×", Modifier.semantics { contentDescription = "Cerrar edición" }, fontSize = 27.sp)
                        }
                    }
                    Column(
                        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (duplicate || shirt == null || shirt !in 1..99) {
                            Text(if (duplicate) "Dorsal en uso" else "El dorsal debe estar entre 1 y 99.", color = colors.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(16.dp))
                        Box(Modifier.size(152.dp)) {
                            PlayerAvatar(draft.avatar, draft.maradona, false, Modifier.fillMaxSize())
                            if (!draft.maradona) {
                                val skinColor = if (draft.avatar == "light") Color(0xFF90543D) else Color(0xFFE7AB7D)
                                Surface(
                                    onClick = { draft = draft.copy(avatar = if (draft.avatar == "light") "dark" else "light") },
                                    enabled = !busy,
                                    modifier = Modifier.align(Alignment.BottomEnd).offset(x = (-7).dp, y = (-7).dp).size(32.dp),
                                    shape = CircleShape, color = skinColor, contentColor = Color.White,
                                    border = BorderStroke(1.dp, colors.surface),
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(painterResource(Res.drawable.logbook_roster_sticker), "Cambiar apariencia", Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        PositionIcons(draft.position, onSelect = { draft = draft.copy(position = it) }, enabled = !busy, large = true)
                        Spacer(Modifier.height(16.dp))
                        PlayerFlag("Capitán", draft.captain, !busy) { draft = draft.copy(captain = it) }
                        Spacer(Modifier.height(6.dp))
                        PlayerFlag("Favorito", draft.favorite, !busy) { draft = draft.copy(favorite = it) }
                        Spacer(Modifier.height(6.dp))
                        PlayerSettingRow(
                            "Dorsal", draft.shirt, !busy && availableShirts.size > 1,
                            onPrevious = { changeShirt(-1) }, onNext = { changeShirt(1) },
                        )
                        error?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = colors.error, style = MaterialTheme.typography.bodySmall) }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { draft = draft.copy(maradona = !draft.maradona) }, enabled = !busy) {
                            Text("10", color = colors.primary.copy(alpha = 0.03f))
                        }
                        if (onDelete != null) IconButton(onClick = onDelete, enabled = !busy) {
                            Icon(painterResource(Res.drawable.logbook_roster_trash), "Eliminar jugador", Modifier.size(22.dp), tint = colors.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerFlag(label: String, selected: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    PlayerSettingRow(label, if (selected) "SI" else "NO", enabled,
        onPrevious = { onChange(false) }, onNext = { onChange(true) })
}

@Composable
private fun PlayerSettingRow(
    label: String, value: String, enabled: Boolean,
    onPrevious: () -> Unit, onNext: () -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val textStyle = MaterialTheme.typography.bodyMedium
    val measurer = rememberTextMeasurer()
    val favoriteWidth = measurer.measure("Favorito", style = textStyle).size.width
    val labelWidth = with(density) { favoriteWidth.toDp() }
    val optionWidth = with(density) { 36.sp.toDp() }
    Row(
        Modifier.wrapContentWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.requiredWidth(labelWidth), contentAlignment = Alignment.CenterEnd) {
            Text(label, style = textStyle, textAlign = TextAlign.End, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        RosterArrow(false, "$label anterior", enabled, onPrevious)
        Text(
            value, Modifier.width(optionWidth), textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
            style = textStyle, fontWeight = FontWeight.Bold,
        )
        RosterArrow(true, "$label siguiente", enabled, onNext)
    }
}
