package me.globalscore.app.features.logbook

import me.globalscore.app.ui.EmptyContent

import me.globalscore.app.ui.RefreshNotice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import globalscore.shared.generated.resources.Res
import globalscore.shared.generated.resources.logbook_roster_football
import org.jetbrains.compose.resources.painterResource
import io.github.jan.supabase.SupabaseClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import me.globalscore.app.features.profile.text
import me.globalscore.app.ui.SkeletonBlock

@Composable
internal fun LogbookRoomsScreen(
    database: SupabaseClient,
    userId: String,
    teams: List<LogbookTeam>,
    bottomPadding: Dp,
    openFavorite: Boolean = false,
    initialRoomId: String? = null,
    selectedTeam: LogbookTeam?, avatar: String?, banner: String?, teamActionsEnabled: Boolean,
    onAddTeam: () -> Unit, onSwitchTeam: () -> Unit, onEditTeam: () -> Unit, onDeleteTeam: () -> Unit,
    onSection: (LogbookSection) -> Unit,
    onRoomsChanged: () -> Unit = {},
    onBack: () -> Unit,
) {
    val repository = remember(database, userId) { LogbookRoomRepository(database) }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    var roomId by rememberSaveable(userId, initialRoomId) { mutableStateOf(initialRoomId) }
    var rooms by remember(repository) { mutableStateOf<List<JsonObject>?>(null) }
    var room by remember(repository) { mutableStateOf<LogbookRoom?>(null) }
    var busy by remember(repository) { mutableStateOf(false) }
    var error by remember(repository) { mutableStateOf<String?>(null) }
    var confirmation by remember(userId, roomId) { mutableStateOf<LogbookRoomAction?>(null) }
    var fromZero by rememberSaveable(userId) { mutableStateOf(false) }
    var createTeamId by rememberSaveable(userId) { mutableStateOf<String?>(null) }
    var joinTeamId by rememberSaveable(userId) { mutableStateOf<String?>(null) }
    var code by rememberSaveable(userId) { mutableStateOf("") }

    fun request(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = roomError(failure)
                onRoomsChanged()
            } finally {
                busy = false
            }
        }
    }

    var favoritePending by rememberSaveable(userId, initialRoomId, openFavorite) {
        mutableStateOf(openFavorite && initialRoomId == null)
    }

    fun refresh() = request {
        val id = roomId
        if (id != null) {
            room = repository.get(id)
        } else {
            val list = repository.list()
            rooms = list
            if (favoritePending) {
                val favorite = logbookPinnedRoom(list)?.id
                if (favorite != null) {
                    room = repository.get(favorite)
                    roomId = favorite
                } else {
                    error = "Todavía no tienes una sala favorita."
                }
                favoritePending = false
            }
        }
        onRoomsChanged()
    }

    fun openRoom(id: String) {
        room = null
        roomId = id
        favoritePending = false
    }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    LaunchedEffect(repository, roomId, lifecycleState) {
        if (lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) {
            snapshotFlow { busy }.first { !it }
            refresh()
        }
    }

    LaunchedEffect(repository, roomId, lifecycleState) {
        val id = roomId ?: return@LaunchedEffect
        if (!lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        while (true) {
            delay(2500)
            val previous = room
            if (previous?.id != id || busy) continue
            if (!logbookRoomIsOngoing(previous.status)) break
            try {
                val fresh = repository.get(id)
                if (!busy && roomId == id && room === previous) {
                    room = fresh
                    if (error == "No se pudo sincronizar la sala.") error = null
                    if (fresh.status != previous.status || fresh.ballot.winnerUserId != previous.ballot.winnerUserId) onRoomsChanged()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (!busy && roomId == id && error == null) error = "No se pudo sincronizar la sala."
            }
        }
    }

    if (error != null) RefreshNotice(error.orEmpty(), busy, ::refresh)
    var roomSection by rememberSaveable(userId, roomId) { mutableStateOf(LogbookRoomSection.Data) }
    var showBallot by rememberSaveable(userId, roomId) { mutableStateOf(false) }
    val current = room
    val own = current?.let { logbookRoomMember(it, userId, LogbookRoomSide.Mine) }
    val rival = current?.let { logbookRoomMember(it, userId, LogbookRoomSide.Rival) }
    val headerTeam = if (roomId != null) own?.team ?: selectedTeam else selectedTeam
    val comparison = current?.status in listOf("active", "finished") && current?.members?.size == 2
    val favorite = rooms?.let(::logbookPinnedRoom)
    val currentPinned = current?.pinned == true && logbookRoomIsOngoing(current.status)
    val favoriteId = if (currentPinned) roomId else favorite?.id
    val clipboard = LocalClipboardManager.current
    var copied by remember(current?.code) { mutableStateOf(false) }
    LaunchedEffect(copied, current?.code) { if (copied) { delay(1800); copied = false } }
    fun goBack() {
        if (!busy) {
            if (roomId == null) onBack()
            else { room = null; roomId = null; favoritePending = false }
        }
    }
    me.globalscore.app.NativeBackHandler(onBack = ::goBack)
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background)) {
        val waitingHeight = (maxHeight - bottomPadding - 480.dp).coerceAtLeast(240.dp)
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                item(key = "room-header") {
                    val pinnedCode = if (roomId != null) current?.code else favorite?.code
                    LogbookHeader(headerTeam, avatar, banner, room = comparison, enabled = !busy && teamActionsEnabled, onBack = ::goBack, onAdd = onAddTeam, backEnabled = !busy,
                        pinnedCode = pinnedCode,
                        onPinned = if (comparison && !busy) {
                            { room = null; roomId = null }
                        } else favoriteId?.takeIf { !busy && it != roomId }?.let { id -> { openRoom(id) } },
                    ) {
                        if (roomId == null) {
                            LogbookAction(LogbookSymbol.Delete, "Eliminar equipo", !busy && teamActionsEnabled && selectedTeam != null, onClick = onDeleteTeam)
                            LogbookAction(LogbookSymbol.Switch, "Cambiar equipo", !busy && teamActionsEnabled && teams.isNotEmpty(), onClick = onSwitchTeam)
                            LogbookAction(LogbookSymbol.Edit, "Editar equipo", !busy && teamActionsEnabled && selectedTeam != null, onClick = onEditTeam)
                        } else {
                            LogbookAction(LogbookSymbol.Delete, "Cancelar sala", !busy && current?.let { logbookRoomAllows(it.status, LogbookRoomAction.Cancel) } == true) { confirmation = LogbookRoomAction.Cancel }
                            LogbookAction(LogbookSymbol.Finish, "Finalizar sala", !busy && current?.let { logbookRoomAllows(it.status, LogbookRoomAction.Finish) } == true) { confirmation = LogbookRoomAction.Finish }
                        }
                    }
                }
                item(key = "room-tabs") {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        if (comparison) {
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                LogbookTabs(
                                    listOf(LogbookRoomSection.Data to "Datos", LogbookRoomSection.Goals to "Goles", LogbookRoomSection.Stats to "Stats"),
                                    roomSection, !busy, Modifier.weight(1f),
                                ) { roomSection = it; showBallot = false }
                                FilledTonalIconToggleButton(
                                    checked = showBallot, onCheckedChange = { showBallot = it }, enabled = !busy,
                                    colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                                        containerColor = colors.surfaceVariant, contentColor = colors.primary,
                                        checkedContainerColor = colors.primary, checkedContentColor = colors.onPrimary,
                                        disabledContainerColor = colors.surfaceVariant, disabledContentColor = colors.primary,
                                    ),
                                ) {
                                    Icon(painterResource(Res.drawable.logbook_roster_football), "Balón de Oro", Modifier.size(22.dp))
                                }
                            }
                        } else {
                            Spacer(Modifier.height(4.dp))
                            Spacer(Modifier.height(12.dp))
                            LogbookTabs(
                                listOf(LogbookSection.Record to "Récord", LogbookSection.Players to "Plantilla", LogbookSection.Rooms to "Salas"),
                                LogbookSection.Rooms, !busy && teamActionsEnabled,
                            ) { if (it != LogbookSection.Rooms) onSection(it) }
                        }
                    }
                }
                if (roomId == null) {
                    item {
                        Text("Salas 1 vs 1", Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 16.dp), textAlign = TextAlign.Center, color = colors.primary.copy(alpha = 0.65f), fontWeight = FontWeight.Bold)
                    }
                    val createOptions = teams.filter { !fromZero || it.empty }
                    val createTeam = createOptions.firstOrNull { it.id == createTeamId }
                    val joinTeam = teams.firstOrNull { it.id == joinTeamId }
                    item {
                        Box(Modifier.padding(horizontal = 24.dp)) {
                            LogbookCard {
                                RoomHeading("Crear sala")
                                LogbookTabs(listOf(false to "Historial", true to "Desde 0"), fromZero, !busy) { fromZero = it }
                                Text("Tu equipo", color = colors.primary.copy(alpha = 0.65f), fontWeight = FontWeight.Bold)
                                LogbookSelect(createTeam?.name ?: "Elige un equipo", createOptions, { it.name }, !busy && createOptions.isNotEmpty(), compact = true) { createTeamId = it.id }
                                if (createOptions.isEmpty()) Text(if (fromZero) "Necesitas un equipo sin estadísticas" else "Crea un equipo con el + de tu foto", color = colors.primary.copy(alpha = 0.65f), style = MaterialTheme.typography.bodySmall)
                                Button(
                                    onClick = { if (createTeam != null) request { openRoom(repository.create(createTeam.id, fromZero)); onRoomsChanged() } },
                                    enabled = !busy && createTeam != null, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp),
                                ) { Text("Crear sala") }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    item {
                        Box(Modifier.padding(horizontal = 24.dp)) {
                            LogbookCard {
                                RoomHeading("Unirme con código")
                                Text("Código", color = colors.primary.copy(alpha = 0.65f), fontWeight = FontWeight.Bold)
                                OutlinedTextField(
                                    code, { code = it.uppercase().filter { char -> char in 'A'..'Z' || char in '0'..'9' }.take(6) },
                                    modifier = Modifier.fillMaxWidth(), placeholder = { Text("X X X X X X", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                                    singleLine = true, enabled = !busy, shape = RoundedCornerShape(14.dp),
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.primary, textAlign = TextAlign.Center, letterSpacing = 5.sp),
                                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = colors.surfaceVariant, focusedContainerColor = colors.surfaceVariant, unfocusedBorderColor = colors.outline),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { if (joinTeam != null && code.length == 6 && !busy) request { openRoom(repository.join(code, joinTeam.id)); onRoomsChanged() } }),
                                )
                                Text("Tu equipo", color = colors.primary.copy(alpha = 0.65f), fontWeight = FontWeight.Bold)
                                LogbookSelect(joinTeam?.name ?: "Elige un equipo", teams, { it.name }, !busy && teams.isNotEmpty(), compact = true) { joinTeamId = it.id }
                                Button(
                                    onClick = { if (joinTeam != null) request { openRoom(repository.join(code, joinTeam.id)); onRoomsChanged() } },
                                    enabled = !busy && code.length == 6 && joinTeam != null, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp),
                                ) { Text("Unirme") }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    val listed = rooms
                    if (listed == null && error == null) {
                        items(2) { SkeletonBlock(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).height(80.dp)) }
                    } else if (listed != null) {
                        val (ongoing, ended) = listed.partition { logbookRoomIsOngoing(it.text("status").orEmpty()) }
                        listOf("En curso" to ongoing, "Historial" to ended).forEach { (title, entries) ->
                            item {
                                Box(Modifier.padding(horizontal = 24.dp)) {
                                    LogbookCard {
                                        RoomHeading(title)
                                        if (entries.isEmpty()) Text(if (title == "En curso") "No hay salas en curso" else "Todavía no hay salas terminadas", color = colors.primary.copy(alpha = 0.65f), style = MaterialTheme.typography.bodySmall)
                                        entries.forEach { entry ->
                                            entry.text("id")?.let { id ->
                                                RoomListEntry(entry, userId, !busy, onOpen = { openRoom(id) }, onPin = {
                                                    request { repository.pin(id, entry.text("pinned") != "true"); onRoomsChanged(); rooms = repository.list() }
                                                })
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                    }
                } else {
                    if (current == null && error == null) items(3) { SkeletonBlock(Modifier.fillMaxWidth().padding(20.dp).height(80.dp)) }
                    if (current == null && error != null) item { EmptyContent("No se pudo cargar la sala") }
                    if (current != null) {
                        when (current.status) {
                            "waiting" -> {
                                item {
                                    Box(Modifier.fillMaxWidth().heightIn(min = waitingHeight), contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Text("Código de la sala", color = colors.primary.copy(alpha = 0.65f), fontWeight = FontWeight.Bold)
                                            Surface(Modifier.width(210.dp), shape = RoundedCornerShape(16.dp), color = colors.surfaceVariant, border = BorderStroke(1.dp, colors.outline)) {
                                                SelectionContainer { Text(current.code, Modifier.padding(vertical = 16.dp), textAlign = TextAlign.Center, color = colors.primary, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 5.sp) }
                                            }
                                            Button(onClick = {
                                                try { clipboard.setText(AnnotatedString(current.code)); copied = true } catch (_: Exception) { error = "No se pudo copiar el código." }
                                            }, shape = RoundedCornerShape(12.dp)) {
                                                LogbookGlyph(LogbookSymbol.Copy, Modifier.size(16.dp), colors.onPrimary)
                                                Spacer(Modifier.width(8.dp))
                                                Text(if (copied) "Copiado" else "Copiar código")
                                            }
                                            Text(if (current.fromZero) "Modo Desde 0" else "Modo Historial", color = colors.primary.copy(alpha = 0.65f), style = MaterialTheme.typography.bodySmall)
                                            Text("Esperando rival…", color = colors.primary.copy(alpha = 0.65f), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { confirmation = LogbookRoomAction.Cancel }, enabled = !busy,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp).heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, colors.error), colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                                    ) { Text("Cancelar sala") }
                                    Spacer(Modifier.height(20.dp))
                                }
                            }
                            "active", "finished" -> {
                                item {
                                    if (showBallot) {
                                        LogbookBallonDor(current, userId, busy, onVote = { playerId, revision ->
                                            request {
                                                repository.vote(current.id, playerId, revision)
                                                room = repository.get(current.id)
                                                onRoomsChanged()
                                            }
                                        })
                                    } else {
                                        Box(Modifier.padding(horizontal = 20.dp)) { LogbookRoomCard(current, userId, roomSection) }
                                    }
                                    if (current.status == "finished") {
                                        val complete = current.members.size == 2 && current.members.all { current.finalPoints(it.id) != null }
                                        Text(
                                            if (!complete) "Resultado pendiente de actualizar" else when (current.winner) { null -> "Empate"; userId -> "Ganaste la sala"; else -> "Ganó tu rival" },
                                            Modifier.fillMaxWidth().padding(bottom = 20.dp), color = colors.primary, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                            else -> item { Text("La sala fue cancelada.", Modifier.fillMaxWidth().padding(24.dp), color = colors.primary, textAlign = TextAlign.Center) }
                        }
                    }
                }
            }
        }
    }
    confirmation?.let { action ->
        val id = roomId
        val finish = action == LogbookRoomAction.Finish
        val title = if (finish) "Finalizar" else "Cancelar"
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text("$title sala") },
            text = { Text(if (finish) "Se guardará la tabla actual como resultado final." else "La sala dejará de estar disponible.") },
            confirmButton = {
                TextButton(
                    enabled = id != null && !busy && room?.let { logbookRoomAllows(it.status, action) } == true,
                    onClick = {
                        confirmation = null
                        if (id != null && room?.let { logbookRoomAllows(it.status, action) } == true) request {
                            if (finish) repository.finish(id) else repository.cancel(id)
                            onRoomsChanged()
                            room = repository.get(id)
                        }
                    },
                ) { Text(title) }
            },
            dismissButton = { TextButton(onClick = { confirmation = null }) { Text("Volver") } },
        )
    }
}

@Composable
private fun RoomListEntry(row: JsonObject, userId: String, enabled: Boolean, onOpen: () -> Unit, onPin: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ongoing = logbookRoomIsOngoing(row.text("status").orEmpty())
    val mode = if (row.text("from_zero") == "true") "Desde 0" else "Historial"
    val mine = row.text("my_points")
    val theirs = row.text("rival_points")
    val status = when (row.text("status")) {
        "waiting" -> "Esperando"
        "active" -> "En juego"
        "cancelled" -> "Cancelada"
        else -> if (mine == null || theirs == null) "Finalizada" else when (row.text("winner_user_id")) {
            userId -> "Ganaste $mine - $theirs"
            null -> "Empate $mine - $theirs"
            else -> "Perdiste $mine - $theirs"
        }
    }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = colors.surfaceVariant, border = BorderStroke(1.dp, colors.outline)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable(enabled = enabled, role = Role.Button, onClick = onOpen).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(row.text("my_team_name") ?: "Mi equipo", color = colors.primary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("vs ${row.text("rival_name") ?: "Esperando rival"}", color = colors.primary.copy(alpha = 0.65f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(status, color = colors.primary, style = MaterialTheme.typography.bodySmall)
                    Text(mode, color = colors.primary.copy(alpha = 0.65f), style = MaterialTheme.typography.bodySmall)
                    Text(row.text("code").orEmpty(), color = colors.primary.copy(alpha = 0.65f), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (ongoing) {
                Box(Modifier.width(1.dp).height(48.dp).background(colors.outline))
                IconButton(onClick = onPin, enabled = enabled, modifier = Modifier.size(44.dp).semantics { contentDescription = if (row.text("pinned") == "true") "Desfijar sala" else "Fijar sala" }) {
                    LogbookStar(row.text("pinned") == "true", Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun RoomHeading(text: String) {
    Text(text, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
}

private fun roomError(failure: Exception): String {
    val detail = failure.message.orEmpty()
    return listOf(
        "Equipo no válido", "El equipo ya está en una sala activa",
        "La sala es desde 0 y el equipo ya tiene stats", "Sala no encontrada",
        "La sala no está disponible", "Ya estás en esta sala", "La sala está llena",
        "Sin acceso a la sala", "La sala ya terminó", "La sala no está en juego",
        "Faltan equipos en la sala", "Solo puedes marcar salas en curso",
        "Ya tienes otra sala marcada. Quita su estrella primero",
    ).firstOrNull { it in detail } ?: logbookBallotError(failure)
}
