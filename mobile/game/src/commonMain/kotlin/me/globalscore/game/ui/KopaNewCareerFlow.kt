package me.globalscore.game.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.presentation.*

@Composable
fun KopaNewCareerFlow(titleFont: FontFamily, controller: MatchController, onCreated: () -> Unit, onExit: () -> Unit) {
    var catalog by remember { mutableStateOf<KopaCatalog?>(null) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var region by rememberSaveable { mutableStateOf<String?>(null) }
    var team by rememberSaveable { mutableStateOf<String?>(null) }
    var page by rememberSaveable { mutableStateOf("region") }
    var previousIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var minimumLoad by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        catalogError = null
        try { catalog = KopaCatalog.load() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { catalogError = "No se pudo abrir el catálogo local. Reintenta." }
    }
    LaunchedEffect(page) {
        minimumLoad = false
        if (page == "loading") { delay(950); minimumLoad = true }
    }
    val created = controller.book.seasons.firstOrNull { it.id !in previousIds && it.userClub.teamId == team }
    LaunchedEffect(page, minimumLoad, controller.busy, controller.error, created?.id, controller.page) {
        if (page == "loading" && minimumLoad && !controller.busy && controller.error == null && created != null) {
            if (controller.page == GamePage.HOME || controller.book.selectedId != created.id) controller.selectSeason(created.id)
            else onCreated()
        }
    }
    val enabled = !controller.busy && !controller.externalBusy && controller.error == null
    Box(Modifier.fillMaxSize()) {
        val local = catalog
        when {
            page == "loading" -> KopaLoadingScreen(
                (if (controller.busy) null else controller.error) ?: if (minimumLoad && !controller.busy && created == null) "La preparación no terminó. Puedes reintentar sin perder tus carreras." else null,
                controller.busy) {
                if (controller.error != null) controller.retry()
                else if (catalog == null) attempt++
                else if (created == null && catalog != null && team != null) controller.createCareer(requireNotNull(catalog), requireNotNull(team))
            }
            local == null || page == "region" -> KopaRegionScreen(
                local?.leagues, region, titleFont,
                { if (region != it) { region = it; team = null } },
                { if (region != null) page = "team" }, onExit, onExit, catalogError, { attempt++ },
            )
            else -> {
                val league = local.leagues.firstOrNull { it.id == region }
                if (league != null) KopaTeamScreen(league, local, team, titleFont, enabled,
                    { team = it }, { team = null }, {
                        val chosen = team
                        if (chosen != null && enabled) {
                            previousIds = controller.book.seasons.map { it.id }
                            if (controller.createCareer(local, chosen)) page = "loading"
                        }
                    }, { page = "region" }, onExit)
            }
        }
        if (page != "loading" && controller.error != null) Column(Modifier.align(Alignment.BottomCenter).safeContentPadding().padding(24.dp)) { SaveStatus(controller) }
    }
}
