package me.globalscore.app.features.logbook

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.shared.generated.resources.Res
import globalscore.shared.generated.resources.logbook_ballon_dor
import globalscore.shared.generated.resources.logbook_roster_football
import globalscore.shared.generated.resources.hall_crown
import globalscore.shared.generated.resources.logbook_roster_circle_check
import io.github.jan.supabase.SupabaseClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import me.globalscore.app.features.profile.count
import me.globalscore.app.features.profile.text
import org.jetbrains.compose.resources.painterResource

internal class LogbookBallot(private val row: JsonObject?) {
    val revision = row?.count("revision") ?: 0
    val winner = row?.get("winner") as? JsonObject
    val winnerUserId = winner?.text("user_id")
    val winnerName = winner?.text("name")
    fun candidates(userId: String) = ((row?.get("candidates") as? JsonObject)?.get(userId) as? JsonArray)
        .orEmpty().filterIsInstance<JsonObject>().map(::LogbookPlayer)
    fun vote(userId: String) = (row?.get("votes") as? JsonObject)?.text(userId)
    fun ready(members: List<RoomMember>) = members.size == 2 && members.all { candidates(it.id).size == 5 }
}

internal fun logbookBallotError(failure: Exception): String = listOf(
    "El Balón de Oro ya fue coronado", "Ya tienes cinco candidatos", "Jugador no válido",
    "Los candidatos cambiaron. Actualiza la sala", "Ambos deben elegir cinco candidatos",
    "La sala ya terminó", "La sala no está en juego", "Sin acceso a la sala",
).firstOrNull { it in failure.message.orEmpty() } ?: "No se pudo guardar. Actualiza e inténtalo de nuevo."

@Composable
internal fun LogbookNomination(database: SupabaseClient, userId: String, team: LogbookTeam, player: LogbookPlayer, enabled: Boolean) {
    val teamId = team.id
    val rosterIds = team.players.map { it.id }
    val repository = remember(database, userId) { LogbookRoomRepository(database) }
    var room by remember(teamId) { mutableStateOf<LogbookRoom?>(null) }
    var busy by remember(teamId) { mutableStateOf(true) }
    var error by remember(teamId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun load() {
        busy = true
        scope.launch {
            try { room = repository.ballotForTeam(teamId); error = null }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = "No se pudo cargar el Balón de Oro" }
            finally { busy = false }
        }
    }
    LaunchedEffect(repository, teamId, rosterIds) { load() }
    val current = room
    error?.let { message ->
        AlertDialog(
            onDismissRequest = { error = null },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = ::load, enabled = !busy) { Text("Reintentar") } },
            dismissButton = { TextButton(onClick = { error = null }) { Text("Cerrar") } },
        )
    }
    if (current != null) {
        val candidates = current.ballot.candidates(userId)
        val selected = candidates.any { it.id == player.id }
        val label = if (selected) "Quitar candidato" else "Nominar a ${player.name}"
        TextButton(
            modifier = Modifier.size(44.dp).semantics { contentDescription = "$label · ${candidates.size} de 5" },
            contentPadding = PaddingValues(0.dp),
            colors = ButtonDefaults.textButtonColors(contentColor = ballonDorInk, disabledContentColor = ballonDorInk),
            onClick = {
                if (!busy) {
                    busy = true
                    scope.launch {
                        try {
                            repository.nominate(current.id, player.id, !selected)
                            room = repository.ballotForTeam(teamId)
                            error = null
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (failure: Exception) { error = logbookBallotError(failure) }
                        finally { busy = false }
                    }
                }
            },
            enabled = enabled && !busy && current.ballot.winner == null && (selected || candidates.size < 5),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Box(Modifier.size(24.dp).background(if (selected) ballonDorInk else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(Res.drawable.logbook_roster_football), null, Modifier.size(18.dp), tint = if (selected) Color.White else ballonDorInk)
                }
                Text("${candidates.size}/5", fontSize = 8.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private val ballonDorInk = Color(0xFF674FFF)

@Composable
internal fun LogbookBallonDor(room: LogbookRoom, userId: String, busy: Boolean, onVote: (String, Int) -> Unit) {
    val ballot = room.ballot
    var selected by rememberSaveable(room.id, ballot.revision) { mutableStateOf<String?>(null) }
    val canVote = ballot.ready(room.members) && room.status == "active" && ballot.winner == null && !busy
    val picked = room.members.flatMap { ballot.candidates(it.id) }.firstOrNull { it.id == selected }
    val colors = MaterialTheme.colorScheme.copy(primary = ballonDorInk)
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalContentColor provides ballonDorInk) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    Modifier.widthIn(max = 228.dp).fillMaxWidth().heightIn(min = 326.dp),
                    shape = RoundedCornerShape(20.dp), border = BorderStroke(2.dp, ballonDorInk),
                    shadowElevation = 3.dp, contentColor = ballonDorInk,
                ) {
                    Box {
                        Column(
                            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 26.dp, bottom = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("BALLON D’OR", Modifier.padding(horizontal = 25.dp), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                            Text("D’Or", fontSize = 8.sp, lineHeight = 10.sp)
                            Spacer(Modifier.height(2.dp))
                            Image(painterResource(Res.drawable.logbook_ballon_dor), "Trofeo Balón de Oro", Modifier.size(126.dp))
                            Spacer(Modifier.height(2.dp))
                            PositionIcons("Delantero")
                            Text(ballot.winnerName?.uppercase() ?: "Significado", fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Text(
                                if (ballot.winner != null) "El jugador fue galardonado por su asombrosa temporada y grandes cifras."
                                else "Premio otorgado al jugador con mejor rendimiento dentro del campo.",
                                Modifier.widthIn(max = 174.dp), fontSize = 10.sp, lineHeight = 12.sp,
                                fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                            )
                        }
                        Surface(
                            Modifier.padding(start = 18.dp).width(27.dp).height(56.dp),
                            shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
                            color = ballonDorInk, contentColor = Color.White,
                        ) {
                            Column(Modifier.fillMaxSize().padding(top = 10.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                                Icon(painterResource(Res.drawable.hall_crown), null, Modifier.size(12.dp))
                                Text("1", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(32.dp))
                room.members.sortedBy { it.id != userId }.forEachIndexed { memberIndex, member ->
                    val entries = ballot.candidates(member.id)
                    Row(Modifier.fillMaxWidth().semantics { contentDescription = if (member.id == userId) "Mis candidatos" else "Candidatos de ${member.name}" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(5) { index ->
                            val player = entries.getOrNull(index)
                            val mine = player != null && ballot.vote(userId) == player.id
                            OutlinedButton(
                                onClick = { selected = player?.id }, enabled = canVote && player != null,
                                modifier = Modifier.weight(1f).heightIn(min = 74.dp).semantics {
                                    contentDescription = player?.let { "${it.name}, dorsal ${it.shirt ?: "?"}${if (mine) ", mi voto" else ""}" } ?: "Sin candidato"
                                },
                                contentPadding = PaddingValues(3.dp), shape = RoundedCornerShape(3.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ballonDorInk, disabledContentColor = ballonDorInk),
                                border = BorderStroke(if (player != null && selected == player.id) 2.dp else 1.dp, if (member.id == userId) ballonDorInk else Color(0xFFFF3333)),
                            ) {
                                if (mine) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("MI\nVOTO", fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                        Icon(painterResource(Res.drawable.logbook_roster_circle_check), null, Modifier.size(10.dp))
                                    }
                                } else Text(player?.shirt?.toString() ?: "?", fontSize = 24.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                    if (memberIndex == 0) Spacer(Modifier.height(14.dp))
                }
                if (ballot.winner == null && room.status == "active") {
                    Spacer(Modifier.height(18.dp))
                    OutlinedButton(
                        onClick = { picked?.let { onVote(it.id, ballot.revision) } }, enabled = canVote && picked != null,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ballonDorInk, disabledContentColor = ballonDorInk),
                        border = BorderStroke(1.dp, ballonDorInk),
                    ) { Text("Confirmar voto") }
                }
                Spacer(Modifier.height(24.dp))
                Text("1 vs 1. Código: ${room.code}", fontSize = 9.sp, lineHeight = 12.sp)
            }
        }
    }
}
