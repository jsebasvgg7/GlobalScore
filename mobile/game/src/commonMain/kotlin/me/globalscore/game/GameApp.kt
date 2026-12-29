package me.globalscore.game

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import me.globalscore.game.domain.*
import me.globalscore.game.data.PrototypeTeams
import me.globalscore.game.presentation.MatchController
import me.globalscore.game.presentation.GamePage
import me.globalscore.game.ui.CareerScreen
import me.globalscore.game.ui.SaveStatus
import me.globalscore.game.presentation.CareerCloudController
import me.globalscore.game.ui.CloudPanel

private val Violet = Color(0xFFBEA0FF)
private val Coral = Color(0xFFFFA59D)

@Composable
fun GameApp(environment: GameEnvironment, controller: MatchController, cloud: CareerCloudController) {
    me.globalscore.game.ui.KopaApp(environment, controller, cloud)
}

@Composable
fun MatchPrototype(environment: GameEnvironment, controller: MatchController, cloud: CareerCloudController) {
    val state = controller.match
    val squad = state?.home ?: controller.preparation
    val rival = state?.away ?: controller.opponent
    var connection by remember { mutableStateOf("Comprobar conexión de test") }
    var checking by remember { mutableStateOf(false) }
    var confirmQuick by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    MaterialTheme(colorScheme = darkColorScheme(primary = Violet, background = Color(0xFF10121C), surface = Color(0xFF1C1F2D))) {
        Surface(Modifier.fillMaxSize()) {
            if (!controller.ready) {
                Column(Modifier.padding(32.dp).windowInsetsPadding(WindowInsets.safeDrawing)) {
                    Text("Abriendo carreras…")
                    SaveStatus(controller)
                    CloudPanel(cloud, controller)
                }
                return@Surface
            }
            if (controller.page != GamePage.MATCH) {
                CareerScreen(controller, cloud)
                return@Surface
            }
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("GLOBAL SCORE  /  CARRERA", color = Violet, style = MaterialTheme.typography.labelLarge)
                SaveStatus(controller)
                if (state == null || state.finished) TextButton(onClick = controller::home, enabled = !controller.busy) { Text("Mis carreras") }
                Text(if (state == null) { if (controller.isCareerMatch) "Prepara la jornada" else "Prepara tu amistoso" } else if (state.finished) "Final del partido" else "Desde el banquillo",
                    style = MaterialTheme.typography.headlineSmall)
                Text("${squad.team.name} · ${squad.rating} MED  vs  ${rival.team.name} · ${rival.rating} MED", style = MaterialTheme.typography.bodyMedium)
                if (state != null) {
                    Text("${state.homeStats.goals}  —  ${state.awayStats.goals}", style = MaterialTheme.typography.displayMedium)
                    Text("${state.elapsedMinute}′ / 90′ virtuales  ·  ${if (state.finished) "FINAL" else if (controller.paused || controller.panelSlot != null) "PAUSA" else "EN JUEGO"}")
                    LinearProgressIndicator(progress = { state.tick / 12f }, modifier = Modifier.fillMaxWidth())
                }
                Text("${squad.formation.label}  ·  ${squad.tactic.label}  ·  ${if (state == null) "Elige una ficha" else "Cambios ${squad.changes}/3"}", color = Violet)
                TacticsBoard(squad, enabled = state?.finished != true,
                    tint = if (controller.isCareerMatch) Color(requireNotNull(controller.season).userClub.color) else Violet,
                    onSlot = controller::openSlot)
                Text("Pizarra de instrucciones · Las flechas no representan jugadas reales.", style = MaterialTheme.typography.labelSmall)
                if (state == null) {
                    FormationControls(squad, controller)
                    Text("6 titulares · 9 suplentes. Toca una ficha para elegir jugador.")
                    Button(onClick = { controller.start(false) }, modifier = Modifier.fillMaxWidth()) { Text("Dirigir · 60 s / 30 s a ×2") }
                    OutlinedButton(onClick = { confirmQuick = true }, modifier = Modifier.fillMaxWidth()) { Text("Resultado rápido") }
                    TextButton(enabled = !checking, onClick = {
                        scope.launch {
                            checking = true
                            connection = "Comprobando…"
                            try {
                                environment.checkConnection()
                                connection = "Conexión de test verificada"
                            } catch (_: TimeoutCancellationException) {
                                connection = "Tiempo agotado · Reintentar"
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                connection = "Sin conexión · Reintentar"
                            } finally { checking = false }
                        }
                    }) { Text(connection) }
                    Text(if (controller.isCareerMatch) "La carrera se guarda en este teléfono, también durante el partido." else "Amistoso local sin guardado. Puedes jugar sin conexión.", style = MaterialTheme.typography.labelSmall)
                } else {
                    if (!state.finished) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = controller::togglePause) { Text(if (controller.paused) "Continuar" else "Pausar") }
                            OutlinedButton(onClick = controller::changeSpeed) { Text("×${controller.speed}") }
                            OutlinedButton(onClick = { controller.openSlot(-1) }) { Text("Táctica") }
                        }
                        Text("Toca una ficha para sustituir. Los paneles pausan el partido.", style = MaterialTheme.typography.bodySmall)
                    }
                    StatsCard(state)
                    val tired = squad.lineup.drop(1).minBy { squad.energy.getValue(it) }
                    Text("KIRYX · ${if (state.finished) "Revisemos el resultado antes del próximo encuentro." else if (squad.energy.getValue(tired) <= 70) "${squad.team.player(tired).name} tiene ${squad.energy.getValue(tired)} de energía. Revisa el banquillo." else "${state.homeStats.shots} ocasiones propias y ${state.awayStats.shots} del rival. Lee el partido antes de cambiar."}", color = Violet)
                    state.events.takeLast(8).reversed().forEach { event -> Text(eventText(event, state), style = MaterialTheme.typography.bodyMedium) }
                    if (state.finished) Button(onClick = { if (controller.isCareerMatch) controller.confirmRound() else controller.reset() }, enabled = !controller.busy, modifier = Modifier.fillMaxWidth()) {
                        Text(if (controller.isCareerMatch) "Confirmar jornada y guardar" else "Preparar otro amistoso")
                    }
                }
            }
            if (confirmQuick) AlertDialog(onDismissRequest = { confirmQuick = false },
                title = { Text("¿Resolver al instante?") },
                text = { Text("Tu equipo conservará la formación y táctica iniciales, sin sustituciones automáticas. El rival sí podrá reaccionar. Se usan las mismas reglas que al dirigir.") },
                confirmButton = { TextButton(onClick = { confirmQuick = false; controller.start(true) }) { Text("Resolver") } },
                dismissButton = { TextButton(onClick = { confirmQuick = false }) { Text("Volver") } })
            controller.panelSlot?.let { slot ->
                if (slot == -1) AlertDialog(onDismissRequest = controller::closePanel,
                    title = { Text("Instrucciones · En pausa") },
                    text = { Column { FormationControls(squad, controller) } },
                    confirmButton = { TextButton(onClick = controller::closePanel) { Text("Listo") } })
                else PlayerPanel(squad, slot, state != null, controller)
            }
        }
    }
}

@Composable
private fun FormationControls(squad: Squad, controller: MatchController) {
    Text("Formación", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Formation.entries.forEach { formation -> FilterChip(selected = squad.formation == formation,
            onClick = { controller.formation(formation) }, label = { Text(formation.label) }) }
    }
    Text("Mentalidad", style = MaterialTheme.typography.labelLarge)
    Column {
        Tactic.entries.forEach { tactic -> FilterChip(selected = squad.tactic == tactic,
            onClick = { controller.tactic(tactic) }, label = { Text(tactic.label) }) }
    }
    Text(when (squad.tactic) {
        Tactic.DEFENSIVE -> "Menos ocasiones propias; mayor protección. Desgaste bajo."
        Tactic.BALANCED -> "Riesgo y desgaste moderados."
        Tactic.OFFENSIVE -> "Más ocasiones y exposición al rival. Desgaste alto."
    }, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun TacticsBoard(squad: Squad, enabled: Boolean, tint: Color, onSlot: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(.92f).background(Color(0xFF17382E), RoundedCornerShape(14.dp)).padding(12.dp)) {
        val width = maxWidth
        val height = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val chalk = Color.White.copy(alpha = .45f)
            drawRect(chalk, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            drawLine(chalk, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2f)
            drawCircle(chalk, size.width * .14f, Offset(size.width / 2, size.height / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            listOf(0f, .84f).forEach { y -> drawRect(chalk, Offset(size.width * .25f, size.height * y), Size(size.width * .5f, size.height * .16f), style = androidx.compose.ui.graphics.drawscope.Stroke(2f)) }
            val length = when (squad.tactic) { Tactic.OFFENSIVE -> .18f; Tactic.BALANCED -> .11f; Tactic.DEFENSIVE -> -.08f }
            listOf(.3f, .7f).forEach { x ->
                val from = Offset(size.width * x, size.height * .62f)
                val to = Offset(from.x, from.y - size.height * length)
                drawLine(tint.copy(alpha = .65f), from, to, 3f)
                val direction = if (length > 0) 1 else -1
                drawLine(tint, to, Offset(to.x - 6, to.y + 8 * direction), 3f)
                drawLine(tint, to, Offset(to.x + 6, to.y + 8 * direction), 3f)
            }
        }
        val coordinates = mutableListOf(.5f to .91f)
        squad.formation.lines.forEachIndexed { row, count ->
            repeat(count) { column -> coordinates += ((column + 1f) / (count + 1)) to (.72f - row * .23f) }
        }
        coordinates.forEachIndexed { slot, (x, y) ->
            val px by animateFloatAsState(x)
            val py by animateFloatAsState(y)
            val p = squad.team.player(squad.lineup[slot])
            Column(Modifier.offset(width * px - 25.dp, height * py - 22.dp).width(50.dp).clickable(enabled = enabled) { onSlot(slot) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(34.dp).background(if (slot == 0) Coral else tint, CircleShape), contentAlignment = Alignment.Center) {
                    Text(p.number.toString(), color = Color(0xFF15151D), style = MaterialTheme.typography.titleSmall)
                }
                Text("${p.name} ${squad.energy.getValue(p.id)}", color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PlayerPanel(squad: Squad, slot: Int, playing: Boolean, controller: MatchController) {
    val current = squad.team.player(squad.lineup[slot])
    val candidates = squad.team.players.filter { it.id !in squad.lineup && it.id !in squad.retired && (it.position == Position.GK) == (slot == 0) }
    AlertDialog(onDismissRequest = controller::closePanel,
        title = { Text(if (playing) "Sustituir · ${squad.changes}/3" else "Elegir titular") },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${current.name} · ${current.position.label} · MED ${current.rating} · Energía ${squad.energy.getValue(current.id)}")
            Text("ATA ${current.attack} · CON ${current.control} · DEF ${current.defense} · POR ${current.keeping}", style = MaterialTheme.typography.bodySmall)
            if (playing && squad.changes >= 3) Text("Ya utilizaste las tres sustituciones.")
            candidates.forEach { p -> OutlinedButton(enabled = !playing || squad.changes < 3, onClick = { controller.replace(p.id) }, modifier = Modifier.fillMaxWidth()) {
                Column { Text("${p.number} · ${p.name} · ${p.position.label} · ${p.rating}")
                    Text("A ${p.attack} / C ${p.control} / D ${p.defense} / P ${p.keeping}", style = MaterialTheme.typography.labelSmall) }
            } }
        } }, confirmButton = { TextButton(onClick = controller::closePanel) { Text("Cerrar") } })
}

@Composable
private fun StatsCard(state: MatchState) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${state.home.team.name} / ${state.away.team.name}", style = MaterialTheme.typography.labelLarge)
            Text("${state.homeStats.shots}      Tiros      ${state.awayStats.shots}")
            Text("${state.homeStats.onTarget}      A puerta      ${state.awayStats.onTarget}")
            Text("${state.homePossession}%      Posesión      ${100 - state.homePossession}%")
        }
    }
}

private fun eventText(event: MatchEvent, state: MatchState): String {
    val team = if (event.home) state.home.team.name else state.away.team.name
    val message = when (event.kind) {
        EventKind.GOAL -> "¡Gol de ${event.player}! · $team"
        EventKind.SAVE -> "Remate de ${event.player}; el portero rival detiene · $team"
        EventKind.WIDE -> "${event.player} remata fuera · $team"
        EventKind.QUIET -> "Ambos equipos buscan espacios, sin remates."
        EventKind.SUBSTITUTION -> "Entra ${event.player} · $team"
    }
    return "${event.minute}′  $message"
}
