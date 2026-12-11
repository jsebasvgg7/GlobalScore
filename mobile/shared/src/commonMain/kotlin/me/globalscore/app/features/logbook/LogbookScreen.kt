package me.globalscore.app.features.logbook

import me.globalscore.app.ui.RefreshNoticeHost

import me.globalscore.app.ui.EmptyContent

import me.globalscore.app.ui.RefreshNotice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import globalscore.shared.generated.resources.Res
import globalscore.shared.generated.resources.huge_arrow_big_down_dash
import globalscore.shared.generated.resources.huge_user_warning_02
import globalscore.shared.generated.resources.logbook_sort
import globalscore.shared.generated.resources.logbook_disclosure
import globalscore.shared.generated.resources.logbook_trash
import io.github.jan.supabase.SupabaseClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.globalscore.app.ui.SkeletonBlock
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.painterResource

private val logbookShape = RoundedCornerShape(16.dp)
private val positions = listOf("Portero", "Defensa", "Mediocampista", "Delantero")

@Composable
internal fun LogbookScreen(
    database: SupabaseClient,
    userId: String,
    avatar: String?,
    banner: String?,
    bottomPadding: Dp,
    saveScope: CoroutineScope,
    writeLock: Mutex,
    dark: Boolean,
    onBack: () -> Unit,
) {
    val repository = remember(database, userId) { LogbookRepository(database, userId) }
    val roomRepository = remember(database, userId) { LogbookRoomRepository(database) }
    val scope = rememberCoroutineScope()
    var selectedId by rememberSaveable(userId) { mutableStateOf<String?>(null) }
    var teams by remember(repository) { mutableStateOf<List<LogbookTeam>?>(null) }
    var busy by remember(repository) { mutableStateOf(false) }
    var refreshRequired by remember(repository) { mutableStateOf(false) }
    var error by remember(repository) { mutableStateOf<String?>(null) }
    var pinnedRoom by remember(roomRepository) { mutableStateOf<LogbookPinnedRoom?>(null) }
    var pinnedError by remember(roomRepository) { mutableStateOf(false) }
    var pinnedRevision by remember(roomRepository) { mutableIntStateOf(0) }
    var showNewTeam by remember(repository) { mutableStateOf(false) }
    var editingTeam by remember(repository) { mutableStateOf<LogbookTeam?>(null) }
    var showTeamSelector by remember(repository) { mutableStateOf(false) }
    var removal by remember(repository) { mutableStateOf<LogbookRemoval?>(null) }

    var saveJob by remember(repository) { mutableStateOf<Job?>(null) }
    val pending = remember(repository) { mutableStateListOf<LogbookChange>() }

    suspend fun reload() {
        val fresh = repository.teams()
        teams = fresh
        if (fresh.none { it.id == selectedId }) selectedId = fresh.firstOrNull()?.id
        refreshRequired = false
        pinnedRevision++
    }

    fun runRequest(change: (suspend () -> Unit)? = null) {
        if (busy || pending.isNotEmpty()) return
        busy = true
        error = null
        scope.launch {
            try {
                writeLock.withLock {
                    change?.invoke()
                    refreshRequired = change != null
                    reload()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = when {
                    teams == null -> "No se pudo cargar la libreta."
                    refreshRequired -> "Se guardó el cambio, pero falta actualizar la libreta."
                    change != null -> "No se pudo completar el cambio. Actualiza e inténtalo de nuevo."
                    else -> "No se pudo actualizar la libreta."
                }
            } finally {
                busy = false
            }
        }
    }

    fun changeCounter(teamId: String, playerId: String?, counter: LogbookCounter, delta: Int) {
        if (busy || refreshRequired) return
        pending += LogbookChange(teamId, playerId, counter, delta)
        if (saveJob?.isActive == true) return
        error = null
        saveJob = saveScope.launch {
            writeLock.withLock {
                while (pending.isNotEmpty()) {
                    val change = pending.first()
                    val team = teams?.firstOrNull { it.id == change.teamId }
                    val old = team?.let(change::count)
                    try {
                        if (old != null && change.adjust(old) != old) {
                            val value = change.adjust(old)
                            repository.changeCounter(change.teamId, change.playerId, change.counter, old, value - old)
                            teams = teams?.map { if (it.id == change.teamId) it.withCounter(change.playerId, change.counter, value) else it }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        error = "No se pudo guardar un cambio en el marcador."
                        try {
                            reload()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            refreshRequired = true
                            pending.clear()
                            break
                        }
                    }
                    pending.removeAt(0)
                }
            }
        }
    }

    LaunchedEffect(repository) { runRequest() }

    var roomsDestination by rememberSaveable(userId) { mutableStateOf<LogbookRoomDestination?>(null) }
    var requestedRoomId by rememberSaveable(userId) { mutableStateOf<String?>(null) }
    var teamSection by rememberSaveable(userId) { mutableStateOf(LogbookSection.Record) }
    var focusedPlayerId by rememberSaveable(userId, selectedId) { mutableStateOf<String?>(null) }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    LaunchedEffect(roomRepository, lifecycleState, roomsDestination, pinnedRevision, busy) {
        if (lifecycleState.isAtLeast(Lifecycle.State.RESUMED) && teams != null && roomsDestination == null && !busy) {
            try {
                pinnedRoom = roomRepository.pinned()
                pinnedError = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                pinnedRoom = null
                pinnedError = true
            }
        }
    }
    val section = if (roomsDestination != null) LogbookSection.Rooms else teamSection
    val showPlayers = section == LogbookSection.Players
    val panelState = rememberSaveableStateHolder()
    val loaded = teams
    val active = loaded?.firstOrNull { it.id == selectedId }?.let { base ->
        pending.filter { it.teamId == base.id }.fold(base) { team, change ->
            val old = change.count(team)
            if (old == null) team else team.withCounter(change.playerId, change.counter, change.adjust(old))
        }
    }
    val countersEnabled = !busy && !refreshRequired
    val editable = countersEnabled && pending.isEmpty()
    val colors = MaterialTheme.colorScheme
    fun selectSection(destination: LogbookSection) {
        if (!editable) return
        requestedRoomId = null
        if (destination == LogbookSection.Rooms) roomsDestination = LogbookRoomDestination.List
        else {
            val leavingRoom = roomsDestination != null
            roomsDestination = null
            teamSection = destination
            if (leavingRoom) runRequest()
        }
    }
    fun deleteTeam() {
        active?.let { team -> removal = LogbookRemoval(team.name) { repository.deleteTeam(team.id) } }
    }
    me.globalscore.app.NativeBackHandler(enabled = roomsDestination == null) {
        if (!busy) {
            if (teamSection != LogbookSection.Record) teamSection = LogbookSection.Record
            else onBack()
        }
    }
    if (error != null) RefreshNotice(error.orEmpty(), busy) { runRequest() }
    if (pinnedError && error == null) RefreshNotice("No se pudo actualizar la sala fijada.", false) { pinnedRevision++ }
    if (roomsDestination != null && loaded != null) {
        LogbookRoomsScreen(
            database, userId, loaded, bottomPadding,
            openFavorite = roomsDestination == LogbookRoomDestination.Favorite,
            initialRoomId = requestedRoomId,
            selectedTeam = active, avatar = avatar, banner = banner,
            teamActionsEnabled = editable,
            onAddTeam = { showNewTeam = true }, onSwitchTeam = { showTeamSelector = true },
            onEditTeam = { editingTeam = active }, onDeleteTeam = ::deleteTeam,
            onSection = ::selectSection,
            onRoomsChanged = { pinnedRoom = null; pinnedRevision++ },
        ) {
            roomsDestination = null
            requestedRoomId = null
            runRequest()
        }
    } else {
        Column(Modifier.fillMaxSize().background(colors.background)) {
            RefreshNoticeHost()
            LazyColumn(
                Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                item(key = "team-header") {
                    LogbookHeader(active, avatar, banner, enabled = loaded != null && editable, onBack = onBack, onAdd = { showNewTeam = true }, backEnabled = !busy) {
                        LogbookAction(LogbookSymbol.Delete, "Eliminar equipo", editable && active != null, onClick = ::deleteTeam)
                        LogbookAction(LogbookSymbol.Switch, "Cambiar equipo", editable && !loaded.isNullOrEmpty()) { showTeamSelector = true }
                        LogbookAction(LogbookSymbol.Edit, "Editar equipo", editable && active != null) { editingTeam = active }
                    }
                }
                item(key = "team-tabs") {
                    Column(Modifier.padding(top = 4.dp, start = 20.dp, end = 20.dp)) {
                        pinnedRoom?.let { pinned ->
                            LogbookRoomLink("${pinned.teamName} vs ${pinned.rivalName ?: "Esperando rival"}", editable) {
                                requestedRoomId = pinned.id
                                roomsDestination = LogbookRoomDestination.List
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        LogbookTabs(
                            listOf(LogbookSection.Record to "Récord", LogbookSection.Players to "Plantilla", LogbookSection.Rooms to "Salas"),
                            section, editable, onSelect = ::selectSection,
                        )
                    }
                }
                if (loaded == null && error == null) {
                    items(3) { SkeletonBlock(Modifier.fillMaxWidth().padding(20.dp).height(82.dp), logbookShape) }
                }
                if (!busy && loaded.isNullOrEmpty()) {
                    item { EmptyContent("Crea tu primer equipo con el + de tu foto", Modifier.fillParentMaxHeight(0.45f)) }
                }
                if (active != null) {
                    item(key = "team-content") {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                            if (showPlayers) {
                                panelState.SaveableStateProvider("players:${active.id}") {
                                    LogbookPlayers(
                                        active, editable, countersEnabled,
                                        focusedPlayerId = focusedPlayerId,
                                        onFocusHandled = { handledId -> if (focusedPlayerId == handledId) focusedPlayerId = null },
                                        onFocusPlayer = { focusedPlayerId = it },
                                        onDelete = { player -> removal = LogbookRemoval(player.name, player = true) { repository.deletePlayer(player.id) } },
                                        onAdd = { name, position, clear -> runRequest { repository.savePlayer(active.id, null, name, position); clear() } },
                                        onReorder = { ids -> runRequest { repository.reorderPlayers(active.id, ids) } },
                                        onChange = { playerId, counter, delta -> changeCounter(active.id, playerId, counter, delta) },
                                    )
                                }
                            } else {
                                panelState.SaveableStateProvider("summary:${active.id}") {
                                    LogbookRecord(
                                        active, countersEnabled,
                                        onTopScorer = { playerId -> focusedPlayerId = playerId; teamSection = LogbookSection.Players },
                                        onChange = { counter, delta -> changeCounter(active.id, null, counter, delta) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTeamSelector) {
        LogbookTeamPicker(loaded.orEmpty(), selectedId, onDismiss = { showTeamSelector = false }, onSelect = {
            selectedId = it.id
            showTeamSelector = false
        }, onAdd = { showTeamSelector = false; showNewTeam = true })
    }
    if (showNewTeam || editingTeam != null) {
        val editing = editingTeam
        LogbookTeamDialog(editing, avatar, busy, error, onDismiss = {
            if (!busy) { showNewTeam = false; editingTeam = null; error = null }
        }) { name, game, formation ->
            runRequest {
                val id = repository.saveTeam(editing?.id, name, game, formation)
                if (editing == null) selectedId = id
                showNewTeam = false
                editingTeam = null
            }
        }
    }
    removal?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!busy) { removal = null; error = null } },
            title = { Text(if (target.player) "Borrar jugador" else "Borrar equipo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (target.player) "Se eliminará ${target.name}. Sus goles seguirán en el total del equipo."
                        else "Se eliminará ${target.name} y su plantilla.")
                    error?.let { Text(it, color = colors.error) }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { runRequest { target.delete(); removal = null } },
                    enabled = !busy, colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                ) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { removal = null; error = null }, enabled = !busy) { Text("Cancelar") } },
        )
    }
}

private data class LogbookChange(val teamId: String, val playerId: String?, val counter: LogbookCounter, val delta: Int) {
    fun count(team: LogbookTeam): Int? =
        if (playerId == null) team.count(counter) else team.players.firstOrNull { it.id == playerId }?.count(counter)

    fun adjust(value: Int): Int = logbookCounterValue(value, delta)
}

private class LogbookRemoval(val name: String, val player: Boolean = false, val delete: suspend () -> Unit)

@Composable
private fun LogbookStat(
    label: String, value: String, modifier: Modifier = Modifier, active: Boolean = false,
    filled: Boolean = false, tall: Boolean = false, compact: Boolean = false, onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val action = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
        .semantics { selected = active }
    Surface(
        modifier.then(action), shape = RoundedCornerShape(if (tall) 18.dp else if (compact) 9.dp else 12.dp),
        color = colors.primary.copy(alpha = if (filled) 0.10f else 0.04f),
        contentColor = colors.primary,
        border = BorderStroke(1.dp, if (active) colors.primary else colors.onSurface.copy(alpha = 0.18f)),
    ) {
        Column(
            Modifier.heightIn(min = if (tall) 70.dp else if (compact) 40.dp else 54.dp).padding(horizontal = 2.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun LogbookPlayers(
    team: LogbookTeam, editable: Boolean, countersEnabled: Boolean,
    focusedPlayerId: String?, onFocusHandled: (String) -> Unit, onFocusPlayer: (String) -> Unit,
    onDelete: (LogbookPlayer) -> Unit,
    onAdd: (String, String, () -> Unit) -> Unit, onReorder: (List<String>) -> Unit,
    onChange: (String?, LogbookCounter, Int) -> Unit,
) {
    var draftOrder by remember(team.players.map { it.id }) { mutableStateOf<List<String>?>(null) }
    val playersById = team.players.associateBy { it.id }
    val focusedPlayer = logbookPlayerToFocus(team, focusedPlayerId)
    val top = logbookTopScorer(team)
    Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            top?.let { "Máximo goleador: ${it.name} (${it.count(LogbookCounter.Goals)})." } ?: "Los goles de la plantilla suman a GA.",
            modifier = Modifier.fillMaxWidth().clickable(enabled = top != null, role = Role.Button) { top?.let { onFocusPlayer(it.id) } }.padding(bottom = 6.dp),
            textAlign = TextAlign.Center, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), style = MaterialTheme.typography.bodyMedium,
        )

        val order = draftOrder
        if (order != null) {
            Text("Arrastra desde los puntos para mover un jugador.", style = MaterialTheme.typography.bodySmall)
            order.forEachIndexed { index, id ->
                val player = playersById.getValue(id)
                key(id) {
                    LogbookSortRow(player, index, order.size) { destination ->
                        val current = draftOrder ?: return@LogbookSortRow
                        val from = current.indexOf(id)
                        if (from >= 0 && from != destination && destination in current.indices) {
                            draftOrder = current.toMutableList().apply { add(destination, removeAt(from)) }
                        }
                    }
                }
            }
            Row(Modifier.align(Alignment.End)) {
                TextButton(onClick = { draftOrder = null }) { Text("Cancelar") }
                TextButton(onClick = {
                    onReorder(order)
                    draftOrder = null
                }, enabled = editable && (order != team.players.map { it.id } || team.playerOrder == LogbookPlayerOrder.Goals)) { Text("Guardar orden") }
            }
        } else {
            LogbookNewPlayer(
                team.id, editable, canSort = editable && team.players.size > 1,
                onSort = { draftOrder = team.players.map { it.id } }, onAdd = onAdd,
            )
            if (team.players.isEmpty()) EmptyContent("No hay jugadores disponibles")
            team.players.forEach { player ->
                key(player.id) {
                    LogbookPlayerRow(
                        player, editable, countersEnabled, { onDelete(player) },
                        focusRequested = focusedPlayer?.id == player.id,
                        onFocusHandled = onFocusHandled,
                    ) { counter, delta ->
                        onChange(player.id, counter, delta)
                    }
                }
            }
            LogbookRival(team.count(LogbookCounter.OwnGoals), countersEnabled) { delta ->
                onChange(null, LogbookCounter.OwnGoals, delta)
            }
        }
    }
}

@Composable
private fun LogbookSortRow(player: LogbookPlayer, index: Int, count: Int, move: (Int) -> Unit) {
    var origin by remember { mutableStateOf<Int?>(null) }
    var distance by remember { mutableStateOf(0f) }
    val currentIndex by rememberUpdatedState(index)
    val currentMove by rememberUpdatedState(move)
    val rowHeight = 52.dp
    val rowStep = with(LocalDensity.current) { (rowHeight + 6.dp).toPx() }
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth().zIndex(if (origin == null) 0f else 1f).offset {
            val offset = origin?.let { distance - (index - it) * rowStep } ?: 0f
            IntOffset(0, offset.roundToInt())
        },
        shape = logbookShape, color = colors.surface, contentColor = colors.primary,
        border = BorderStroke(1.dp, if (origin == null) colors.outline else colors.primary),
        shadowElevation = if (origin == null) 0.dp else 3.dp,
    ) {
        Row(Modifier.height(rowHeight), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.width(48.dp).fillMaxHeight()
                    .semantics {
                        contentDescription = "Mover a ${player.name}"
                        customActions = buildList {
                            if (index > 0) add(CustomAccessibilityAction("Subir") { move(index - 1); true })
                            if (index < count - 1) add(CustomAccessibilityAction("Bajar") { move(index + 1); true })
                        }
                    }
                    .pointerInput(player.id, count, rowStep) {
                        detectVerticalDragGestures(
                            onDragStart = { origin = currentIndex; distance = 0f },
                            onDragEnd = { origin = null },
                            onDragCancel = { origin?.let(currentMove); origin = null },
                        ) { _, amount ->
                            val start = origin ?: return@detectVerticalDragGestures
                            distance = (distance + amount).coerceIn(-start * rowStep, (count - 1 - start) * rowStep)
                            currentMove(start + (distance / rowStep).roundToInt())
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(18.dp)) {
                    for (column in 1..2) {
                        for (row in 1..3) {
                            drawCircle(colors.primary, radius = 1.5.dp.toPx(), center = Offset(size.width * column / 3, size.height * row / 4))
                        }
                    }
                }
            }
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Text(player.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(player.position, style = MaterialTheme.typography.bodySmall, color = colors.primary.copy(alpha = 0.65f))
            }
        }
    }
}

@Composable
private fun LogbookPlayerRow(
    player: LogbookPlayer,
    enabled: Boolean,
    countersEnabled: Boolean,
    onDelete: () -> Unit,
    focusRequested: Boolean = false,
    onFocusHandled: (String) -> Unit = {},
    onChange: (LogbookCounter, Int) -> Unit,
) {
    var expanded by rememberSaveable(player.id) { mutableStateOf(false) }
    val focusRequester = remember(player.id) { BringIntoViewRequester() }
    LaunchedEffect(player.id, focusRequested) {
        if (focusRequested) {
            expanded = true
            try {
                withFrameNanos { }
                focusRequester.bringIntoView()
            } finally {
                onFocusHandled(player.id)
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    val large = LocalDensity.current.fontScale > 1.5f
    Surface(
        Modifier.fillMaxWidth().bringIntoViewRequester(focusRequester), shape = logbookShape, color = colors.surface, contentColor = colors.primary,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .padding(start = 8.dp, end = 12.dp, top = 2.dp, bottom = if (expanded) 6.dp else 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            painterResource(Res.drawable.logbook_disclosure),
                            if (expanded) "Contraer ${player.name}" else "Desplegar ${player.name}",
                            Modifier.size(18.dp).graphicsLayer { rotationZ = if (expanded) 180f else 0f },
                            tint = colors.primary,
                        )
                    }
                    if (expanded) {
                        IconButton(onClick = onDelete, enabled = enabled, modifier = Modifier.size(34.dp)) {
                            Icon(painterResource(Res.drawable.logbook_trash), "Borrar ${player.name}", Modifier.size(16.dp), tint = colors.primary)
                        }
                    }
                }
                Column(Modifier.weight(1f).clickable { expanded = !expanded }.padding(vertical = 6.dp)) {
                    Text(
                        player.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(player.position, style = MaterialTheme.typography.bodySmall, color = colors.primary.copy(alpha = 0.65f))
                }
                if (!large) LogbookPlayerMetrics(player, expanded, countersEnabled, false, onChange)
            }
            if (large) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    LogbookPlayerMetrics(player, expanded, countersEnabled, true, onChange)
                }
            }
        }
    }
}

@Composable
private fun RowScope.LogbookPlayerMetrics(
    player: LogbookPlayer, expanded: Boolean, enabled: Boolean, stretch: Boolean,
    onChange: (LogbookCounter, Int) -> Unit,
) {
    val metrics = listOf(Triple("GOL", "Goles", LogbookCounter.Goals), Triple("ASI", "Asistencias", LogbookCounter.Assists), Triple("MVP", "MVP", LogbookCounter.Mvp))
    metrics.forEach { (label, description, counter) ->
        val modifier = if (stretch) Modifier.weight(1f) else if (expanded) Modifier.width(40.dp) else Modifier.widthIn(min = 32.dp)
        if (expanded) {
            VerticalCounter(label, description, player.count(counter).toLong(), modifier, enabled, compact = true) { onChange(counter, it) }
        } else {
            Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = MaterialTheme.typography.labelSmall)
                Text(player.count(counter).toString(), fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun VerticalCounter(
    label: String,
    description: String,
    value: Long,
    modifier: Modifier = Modifier,
    enabled: Boolean = false,
    tall: Boolean = false,
    compact: Boolean = false,
    onChange: (Int) -> Unit,
) {
    val buttonSize = if (compact) 30.dp else 40.dp
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        LogbookCounterButton("+", "Sumar: $description", enabled && value < Int.MAX_VALUE, buttonSize) { onChange(1) }
        LogbookStat(label, value.toString(), Modifier.fillMaxWidth(), tall = tall, compact = compact)
        LogbookCounterButton("−", "Restar: $description", enabled && value > 0, buttonSize) { onChange(-1) }
    }
}

@Composable
private fun LogbookCounterButton(symbol: String, label: String, enabled: Boolean, size: Dp = 40.dp, onClick: () -> Unit) {
    IconButton(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.size(size).semantics { contentDescription = label },
        colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary),
    ) {
        Text(symbol, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LogbookRival(value: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = logbookShape, color = colors.surfaceVariant, contentColor = colors.primary, border = BorderStroke(1.dp, colors.outline)) {
        Row(
            Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(painterResource(Res.drawable.huge_user_warning_02), null, Modifier.size(18.dp), tint = colors.primary)
            Column(Modifier.weight(1f)) {
                Text("rival (autogol)", style = MaterialTheme.typography.titleMedium)
                Text("Suma a GA", style = MaterialTheme.typography.bodySmall)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("GOL", style = MaterialTheme.typography.labelSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RivalCounterButton("−", "Restar autogol del rival", enabled && value > 0) { onChange(-1) }
                    Text(value.toString(), fontWeight = FontWeight.Bold)
                    RivalCounterButton("+", "Sumar autogol del rival", enabled && value < Int.MAX_VALUE) { onChange(1) }
                }
            }
        }
    }
}

@Composable
private fun RivalCounterButton(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(28.dp).semantics { contentDescription = label }.clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(symbol, color = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.3f), fontSize = 20.sp) }
}

@Composable
private fun LogbookNewPlayer(
    teamId: String, enabled: Boolean, canSort: Boolean, onSort: () -> Unit,
    onAdd: (String, String, () -> Unit) -> Unit,
) {
    var name by rememberSaveable(teamId) { mutableStateOf("") }
    var position by rememberSaveable(teamId) { mutableStateOf(positions.last()) }
    fun abbreviation(value: String) = when (value) {
        "Portero" -> "POR"
        "Defensa" -> "DEF"
        "Mediocampista" -> "MED"
        else -> "DEL"
    }
    val colors = MaterialTheme.colorScheme
    val border = BorderStroke(1.dp, colors.outline)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedIconButton(onClick = onSort, enabled = canSort, modifier = Modifier.size(38.dp), border = border) {
            Icon(painterResource(Res.drawable.logbook_sort), "Ordenar jugadores", Modifier.size(20.dp), tint = colors.primary.copy(alpha = if (canSort) 1f else 0.35f))
        }
        Surface(
            Modifier.weight(1f), shape = CircleShape,
            color = colors.surface, contentColor = colors.primary, border = border,
        ) {
            Row(
                Modifier.heightIn(min = 40.dp).padding(start = 12.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val label = "Nombre del jugador"
                val style = MaterialTheme.typography.bodyMedium
                BasicTextField(
                    value = name, onValueChange = { if (it.length <= 24) name = it },
                    modifier = Modifier.weight(1f).semantics { contentDescription = label },
                    enabled = enabled, singleLine = true, textStyle = style.copy(color = colors.primary),
                    cursorBrush = SolidColor(colors.primary),
                    decorationBox = { field ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (name.isEmpty()) Text(label, style = style, color = colors.primary.copy(alpha = 0.75f), maxLines = 1)
                            field()
                        }
                    },
                )
                Box(Modifier.height(19.dp).width(1.dp).background(colors.primary.copy(alpha = 0.17f)))
                LogbookSelect(abbreviation(position), positions, ::abbreviation, enabled, flat = true) { position = it }
            }
        }
        OutlinedIconButton(
            onClick = { onAdd(name.trim(), position) { name = "" } },
            enabled = enabled && name.isNotBlank(), modifier = Modifier.size(38.dp),
            border = border,
            colors = IconButtonDefaults.outlinedIconButtonColors(
                containerColor = colors.surface,
                disabledContainerColor = colors.surface,
            ),
        ) {
            Canvas(Modifier.size(20.dp).semantics { contentDescription = "Añadir jugador" }) {
                drawLine(colors.primary.copy(alpha = if (enabled && name.isNotBlank()) 1f else 0.35f), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 2.dp.toPx(), StrokeCap.Round)
                drawLine(colors.primary.copy(alpha = if (enabled && name.isNotBlank()) 1f else 0.35f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

@Composable
internal fun <T> LogbookSelect(
    selected: String,
    options: List<T>,
    label: (T) -> String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    flat: Boolean = false,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box(modifier) {
        if (flat) {
            val tint = colors.primary.copy(alpha = if (enabled) 1f else 0.55f)
            Row(
                Modifier.clickable(enabled = enabled, role = Role.Button, onClick = { open = true })
                    .heightIn(min = 36.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(selected, color = tint, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                Canvas(Modifier.size(10.dp)) {
                    val tip = Offset(size.width / 2, size.height * 0.65f)
                    drawLine(tint, Offset(size.width * 0.18f, size.height * 0.35f), tip, 1.25.dp.toPx(), StrokeCap.Round)
                    drawLine(tint, tip, Offset(size.width * 0.82f, size.height * 0.35f), 1.25.dp.toPx(), StrokeCap.Round)
                }
            }
        } else {
            OutlinedButton(
                onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = if (compact) 40.dp else 56.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                border = BorderStroke(1.dp, colors.outline),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = colors.surfaceVariant, contentColor = colors.primary,
                ),
            ) {
                Text(selected, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(painterResource(Res.drawable.huge_arrow_big_down_dash), null, Modifier.size(16.dp))
            }
        }
        DropdownMenu(
            expanded = open, onDismissRequest = { open = false }, shape = logbookShape,
            containerColor = colors.surface, border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.16f)),
        ) {
            options.forEach { option ->
                val name = label(option)
                DropdownMenuItem(
                    text = { Text(name, color = colors.primary, fontWeight = if (name == selected) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; onSelect(option) },
                )
            }
        }
    }
}

@Composable
internal fun LogbookCard(
    highlight: Boolean = false,
    tinted: Boolean = false,
    shape: RoundedCornerShape = logbookShape,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val background = when {
        highlight -> colors.tertiary
        tinted -> colors.primary.copy(alpha = 0.07f).compositeOver(colors.background)
        else -> colors.surface
    }
    Surface(
        Modifier.fillMaxWidth(), shape = shape,
        color = background,
        contentColor = if (highlight) colors.onTertiary else colors.primary,
        border = BorderStroke(1.dp, colors.outline),
        shadowElevation = 0.dp,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}
