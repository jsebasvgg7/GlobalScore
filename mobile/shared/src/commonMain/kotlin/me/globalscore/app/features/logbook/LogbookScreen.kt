package me.globalscore.app.features.logbook

import me.globalscore.app.ui.RefreshNoticeHost

import me.globalscore.app.ui.EmptyContent

import me.globalscore.app.ui.RefreshNotice

import androidx.compose.foundation.border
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
import globalscore.shared.generated.resources.profile_save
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
internal val positions = listOf("Portero", "Defensa", "Mediocampista", "Delantero")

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
            } catch (failure: Exception) {
                val detail = listOf("La plantilla cambió", "Dorsal en uso", "No quedan dorsales disponibles")
                    .firstOrNull { failure.message.orEmpty().contains(it) }
                error = when {
                    teams == null -> "No se pudo cargar la libreta."
                    refreshRequired -> "Se guardó el cambio, pero falta actualizar la libreta."
                    detail != null -> "$detail. Recarga e inténtalo de nuevo."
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
    Box(Modifier.fillMaxSize()) {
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
            LazyColumn(
                Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                item(key = "team-header") {
                    LogbookHeader(active, avatar, banner, enabled = loaded != null && editable, onBack = onBack, onAdd = { showNewTeam = true }, backEnabled = !busy,
                        pinnedCode = pinnedRoom?.code,
                        onPinned = pinnedRoom?.takeIf { editable }?.let { pinned ->
                            { requestedRoomId = pinned.id; roomsDestination = LogbookRoomDestination.List }
                        },
                    ) {
                        LogbookAction(LogbookSymbol.Delete, "Eliminar equipo", editable && active != null, onClick = ::deleteTeam)
                        LogbookAction(LogbookSymbol.Switch, "Cambiar equipo", editable && !loaded.isNullOrEmpty()) { showTeamSelector = true }
                        LogbookAction(LogbookSymbol.Edit, "Editar equipo", editable && active != null) { editingTeam = active }
                    }
                }
                item(key = "team-tabs") {
                    Column(Modifier.padding(top = 6.dp, start = 20.dp, end = 20.dp)) {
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
                                        onSave = { draft, saved -> runRequest { repository.savePlayer(active.id, draft); saved() } },
                                        onReorder = { ids, saved -> runRequest { repository.reorderPlayers(active.id, ids); saved() } },
                                        nomination = { player -> LogbookNomination(database, userId, active, player, editable) },
                                        busy = busy, error = error,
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

        RefreshNoticeHost(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 12.dp),
            floating = true,
        )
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
private fun LogbookPlayers(
    team: LogbookTeam, editable: Boolean, countersEnabled: Boolean,
    focusedPlayerId: String?, onFocusHandled: (String) -> Unit, onFocusPlayer: (String) -> Unit,
    onDelete: (LogbookPlayer) -> Unit,
    onSave: (LogbookPlayerDraft, () -> Unit) -> Unit,
    onReorder: (List<String>, () -> Unit) -> Unit,
    onChange: (String?, LogbookCounter, Int) -> Unit,
    busy: Boolean, error: String?,
    nomination: @Composable (LogbookPlayer) -> Unit,
) {
    val playersById = team.players.associateBy { it.id }
    val savedOrder = team.players.map { it.id }
    var draftOrder by rememberSaveable(team.id) { mutableStateOf<ArrayList<String>?>(null) }
    val order = draftOrder?.takeIf { it.toSet() == playersById.keys }
    val dirty = order != null && order != savedOrder
    val top = logbookTopScorer(team)
    var editor by remember(team.id) { mutableStateOf<LogbookPlayerDraft?>(null) }
    var clearName by remember(team.id) { mutableStateOf<(() -> Unit)?>(null) }
    val freeShirt = (1..99).firstOrNull { number -> team.players.none { it.shirt == number } }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(17.dp)) {
            val dividerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            HorizontalDivider(Modifier.weight(1f), thickness = 1.dp, color = dividerColor)
            Box(Modifier.size(8.dp).border(1.dp, dividerColor).padding(2.dp).background(dividerColor))
            HorizontalDivider(Modifier.weight(1f), thickness = 1.dp, color = dividerColor)
        }
        LogbookNewPlayer(
            team.id, enabled = editable && order == null && freeShirt != null,
            canSort = editable && team.players.size > 1, savingOrder = dirty,
            onSort = {
                when {
                    dirty && order != null -> onReorder(order) { draftOrder = null }
                    order != null -> draftOrder = null
                    else -> draftOrder = ArrayList(savedOrder)
                }
            },
            onAdd = { name, position, clear ->
                if (freeShirt != null) {
                    clearName = clear
                    editor = LogbookPlayerDraft(name = name, position = position, shirt = freeShirt.toString())
                }
            },
        )
        if (freeShirt == null && order == null) {
            Text("No quedan dorsales disponibles.", style = MaterialTheme.typography.bodySmall)
        }
        if (order != null) {
            order.forEachIndexed { index, id ->
                key(id) {
                    LogbookSortRow(playersById.getValue(id), index, order.size, editable) { destination ->
                        val current = draftOrder ?: return@LogbookSortRow
                        val from = current.indexOf(id)
                        if (editable && from >= 0 && from != destination && destination in current.indices) {
                            draftOrder = ArrayList(current).apply { add(destination, removeAt(from)) }
                        }
                    }
                }
            }
            OutlinedIconButton(
                onClick = { draftOrder = null }, enabled = !busy, modifier = Modifier.align(Alignment.End).size(40.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
            ) { Text("×", Modifier.semantics { contentDescription = "Cancelar orden" }, color = MaterialTheme.colorScheme.error, fontSize = 24.sp) }
        } else {
            Box(Modifier.padding(top = 4.dp)) {
            LogbookRoster(team, focusedPlayerId, onFocusHandled, editable, countersEnabled, onChange, nomination) { player ->
                clearName = null
                editor = LogbookPlayerDraft(
                    player.id, player.name, player.position, (player.shirt ?: freeShirt)?.toString().orEmpty(),
                    player.avatarStyle, player.maradona, player.captain, player.favorite,
                )
            }
        }
        }
        if (order == null) Text(
            top?.let { "Máximo goleador: ${it.name} (${it.count(LogbookCounter.Goals)})." } ?: "Los goles de la plantilla suman a GA.",
            modifier = Modifier.fillMaxWidth().clickable(enabled = top != null && order == null, role = Role.Button) { top?.let { onFocusPlayer(it.id) } }.padding(top = 6.dp, bottom = 4.dp),
            textAlign = TextAlign.Center, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), style = MaterialTheme.typography.bodyMedium,
        )
    }
    editor?.let { initial ->
        LogbookPlayerEditor(
            initial, team.players, busy, error,
            onDismiss = { editor = null; clearName = null },
            onDelete = playersById[initial.id]?.let { player -> { editor = null; onDelete(player) } },
            onSave = { draft ->
                onSave(draft) {
                    clearName?.invoke()
                    clearName = null
                    editor = null
                }
            },
        )
    }
}

@Composable
private fun LogbookSortRow(player: LogbookPlayer, index: Int, count: Int, enabled: Boolean, move: (Int) -> Unit) {
    var origin by remember { mutableStateOf<Int?>(null) }
    var distance by remember { mutableStateOf(0f) }
    val currentIndex by rememberUpdatedState(index)
    val currentMove by rememberUpdatedState(move)
    val rowHeight = 52.dp
    val rowStep = with(LocalDensity.current) { (rowHeight + 12.dp).toPx() }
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
                            onDragEnd = {
                                origin?.let { currentMove(it + (distance / rowStep).roundToInt()) }
                                origin = null
                            },
                            onDragCancel = { origin = null },
                        ) { _, amount ->
                            val start = origin ?: return@detectVerticalDragGestures
                            distance = (distance + amount).coerceIn(-start * rowStep, (count - 1 - start) * rowStep)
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
            IconButton(onClick = { move(index - 1) }, enabled = enabled && index > 0, modifier = Modifier.size(42.dp).semantics { contentDescription = "Subir a ${player.name}" }) {
                Text("↑", fontSize = 18.sp)
            }
            IconButton(onClick = { move(index + 1) }, enabled = enabled && index < count - 1, modifier = Modifier.size(42.dp).semantics { contentDescription = "Bajar a ${player.name}" }) {
                Text("↓", fontSize = 18.sp)
            }
        }
    }
}

@Composable
private fun LogbookNewPlayer(
    teamId: String, enabled: Boolean, canSort: Boolean, savingOrder: Boolean, onSort: () -> Unit,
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
            Canvas(Modifier.size(14.dp).semantics { contentDescription = "Añadir jugador" }) {
                drawLine(colors.primary.copy(alpha = if (enabled && name.isNotBlank()) 1f else 0.35f), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 2.dp.toPx(), StrokeCap.Round)
                drawLine(colors.primary.copy(alpha = if (enabled && name.isNotBlank()) 1f else 0.35f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        OutlinedIconButton(onClick = onSort, enabled = canSort, modifier = Modifier.size(38.dp), border = border) {
            val icon = if (savingOrder) Res.drawable.profile_save else Res.drawable.logbook_sort
            Icon(painterResource(icon), if (savingOrder) "Guardar orden" else "Ordenar jugadores", Modifier.size(20.dp), tint = colors.primary.copy(alpha = if (canSort) 1f else 0.35f))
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
