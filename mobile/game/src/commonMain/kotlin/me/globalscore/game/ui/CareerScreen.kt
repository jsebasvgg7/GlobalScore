package me.globalscore.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import me.globalscore.game.career.*
import me.globalscore.game.presentation.*

@Composable
fun SaveStatus(controller: MatchController) {
    if (controller.busy) KopaLoadingStatus("Guardando cambios…")
    if (controller.ready && !controller.busy && controller.error == null &&
        (controller.page != GamePage.MATCH || controller.isCareerMatch)) Text("Guardado local al día", style = MaterialTheme.typography.labelSmall)
    controller.error?.let { Text(it, color = MaterialTheme.colorScheme.error); Button(onClick = controller::retry, enabled = !controller.busy && !controller.externalBusy) { Text("Reintentar") } }
    controller.notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
}

@Composable
fun CareerScreen(controller: MatchController, cloud: CareerCloudController) {
    var clubName by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(CareerRules.colors.first()) }
    var creating by remember { mutableStateOf(false) }
    var selectedRound by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("GLOBALSCORE · CARRERA", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        SaveStatus(controller)
        if (controller.page == GamePage.HOME) {
            CloudPanel(cloud, controller)
            Text("Tu historia empieza aquí", style = MaterialTheme.typography.headlineMedium)
            Text("Liga de 14 clubes · 13 jornadas · Una vuelta")
            controller.book.seasons.reversed().forEachIndexed { index, season ->
                OutlinedButton(onClick = { selectedRound = null; controller.selectSeason(season.id) }, enabled = !controller.busy && !controller.externalBusy, modifier = Modifier.fillMaxWidth()) {
                    Text("${season.userClub.squad.team.name} · ${if (season.finished) "Finalizada" else "Jornada ${season.round + 1}/${season.totalRounds}"} · Carrera ${controller.book.seasons.size - index}")
                }
            }
            Button(onClick = { creating = !creating }, enabled = !controller.busy && !controller.externalBusy) { Text("Crear club y temporada") }
            if (creating) {
                OutlinedTextField(value = clubName, onValueChange = { clubName = it.take(24) }, singleLine = true, label = { Text("Nombre del club · 2–24 caracteres") })
                Text("Color del club")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CareerRules.colors.forEachIndexed { index, value -> FilterChip(selected = color == value, onClick = { color = value }, label = { Text("${index + 1}", color = Color(value)) }) }
                }
                Button(onClick = { controller.createCareer(clubName, color) }, enabled = !controller.busy && !controller.externalBusy && clubName.trim().length in 2..24) { Text("Comenzar carrera") }
            }
            OutlinedButton(onClick = controller::friendly, enabled = !controller.busy && !controller.externalBusy) { Text("Jugar amistoso separado") }
            Text(if (cloud.identity == null) "El invitado se guarda solo en este teléfono." else "Guardado local por cuenta. La sincronización pendiente se reintenta desde esta pantalla.", style = MaterialTheme.typography.bodySmall)
        } else {
            val season = controller.season ?: return@Column
            Text(season.userClub.squad.team.name, style = MaterialTheme.typography.headlineMedium, color = Color(season.userClub.color))
            Text(if (season.finished) "Temporada finalizada · ${season.totalRounds}/${season.totalRounds} jornadas" else "Jornada ${season.round + 1} de ${season.totalRounds}")
            if (!season.finished) {
                val fixture = requireNotNull(season.next)
                Text("${season.rival.team.name} · MED ${season.rival.rating} · ${if (fixture.home == 0) "En casa" else "Visitante"}")
                Button(onClick = controller::prepareCareer, enabled = !controller.busy && !controller.externalBusy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (season.active != null) "Recuperar partido" else "Preparar partido")
                }
            }
            OutlinedButton(onClick = controller::home, enabled = !controller.busy && !controller.externalBusy) { Text("Mis carreras y amistosos") }
            Text("Clasificación", style = MaterialTheme.typography.titleLarge)
            Text("Pos. / Club     PJ     Pts     DG", style = MaterialTheme.typography.labelLarge)
            CareerRules.standings(season).forEach { row ->
                Row(Modifier.fillMaxWidth().background(if (row.club.id == 0) MaterialTheme.colorScheme.primary.copy(alpha = .12f) else Color.Transparent).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${row.rank}", Modifier.width(24.dp))
                    Text(row.club.squad.team.name, Modifier.weight(1f))
                    Text("${row.played}", Modifier.width(24.dp))
                    Text("${row.points}", Modifier.width(24.dp))
                    Text("${row.difference}", Modifier.width(30.dp))
                }
            }
            Text("Calendario y resultados", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val round = selectedRound ?: season.round.coerceAtMost(12)
                OutlinedButton(enabled = round > 0, onClick = { selectedRound = round - 1 }) { Text("Anterior") }
                Text("J${round + 1}", Modifier.padding(top = 16.dp))
                OutlinedButton(enabled = round < 12, onClick = { selectedRound = round + 1 }) { Text("Siguiente") }
            }
            val round = selectedRound ?: season.round.coerceAtMost(12)
            season.fixtures.filter { it.round == round }.forEach { fixture ->
                val result = season.results.firstOrNull { it.fixtureId == fixture.id }
                Text("${season.clubs.first { it.id == fixture.home }.squad.team.name}  ${result?.let { "${it.homeGoals}–${it.awayGoals}" } ?: "vs"}  ${season.clubs.first { it.id == fixture.away }.squad.team.name}")
            }
            Text("Victoria 3 pts · Empate 1 pt. Desempate: diferencia y goles a favor; se comparte puesto si persiste la igualdad.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
