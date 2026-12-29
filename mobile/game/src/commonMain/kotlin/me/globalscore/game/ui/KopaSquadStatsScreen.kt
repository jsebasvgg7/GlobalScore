package me.globalscore.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.game.generated.resources.*
import kotlinx.coroutines.launch
import me.globalscore.game.career.CareerCalendar
import me.globalscore.game.career.CareerDate
import me.globalscore.game.career.CareerIncomingOffer
import me.globalscore.game.career.CareerMarket
import me.globalscore.game.career.CareerPlayerStats
import me.globalscore.game.career.MarketRules
import me.globalscore.game.career.PlayerSeasonTotals
import me.globalscore.game.career.TradeCalendar
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.data.KopaTeam
import me.globalscore.game.domain.Player
import me.globalscore.game.presentation.MatchController

@Composable
internal fun KopaSquadStatsScreen(
    controller: MatchController, username: String, titleFont: FontFamily, catalog: KopaCatalog?,
    onProfile: () -> Unit, onSettings: () -> Unit, onExit: () -> Unit, onTab: (Int) -> Unit
) {
    val season = controller.season ?: return
    val enabled = !controller.busy && !controller.externalBusy
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var selectedId by rememberSaveable(season.id) { mutableStateOf<Int?>(null) }
    val stats = remember(season) { CareerPlayerStats.forSeason(season) }
    val players = season.prepared.team.players.sortedWith(compareByDescending<Player> { it.position.ordinal }
        .thenByDescending { it.rating })
    val date = season.next?.let { CareerCalendar.date(season, it) } ?: CareerCalendar.leagueClosing(season.startYear)
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val navigation = careerNavigationGeometry(maxWidth, maxHeight)
        val scale = navigation.scale
        Column(Modifier.fillMaxSize().padding(bottom = navigation.reservedHeight).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size((402 * scale).dp, (103 * scale).dp)) {
                FlowHeader(username, scale, true, onProfile, onSettings, onExit, enabled)
            }
            Box(Modifier.width((360 * scale).dp)) {
                Box(Modifier.align(Alignment.CenterStart).size(48.dp).clip(CircleShape)
                    .clickable(enabled, role = Role.Button) { onTab(0) }
                    .semantics { contentDescription = "Volver a Club" }, contentAlignment = Alignment.Center) {
                    FlowIcon(Res.drawable.huge_arrow_right_01, null, Modifier.size((20 * scale).dp).rotate(180f), FlowPurple)
                }
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("EQUIPO", color = FlowPurple, fontFamily = titleFont, fontSize = (30 * scale).sp,
                        lineHeight = (34 * scale).sp, fontWeight = FontWeight.ExtraBold)
                    Text("${players.size}/${MarketRules.maxRosterPlayers} jugadores · ${season.seasonLabel}", fontSize = (15 * scale).sp, color = FlowMuted)
                }
            }
            Spacer(Modifier.height((20 * scale).dp))
            Row(Modifier.width((360 * scale).dp).padding(horizontal = (12 * scale).dp, vertical = (8 * scale).dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("JUGADORES", Modifier.weight(1f), color = FlowPurple, fontSize = (14 * scale).sp,
                    fontFamily = titleFont, fontWeight = FontWeight.ExtraBold)
                SquadStatValue("Lv.", 46, scale)
                SquadStatValue("Edad", 50, scale)
                Box(Modifier.width((39 * scale).dp), contentAlignment = Alignment.Center) {
                    FlowIcon(Res.drawable.kopa_squad_goals, "Goles", Modifier.size((15 * scale).dp), FlowPurple)
                }
                Box(Modifier.width((41 * scale).dp), contentAlignment = Alignment.Center) {
                    FlowIcon(Res.drawable.kopa_squad_assists, "Asistencias", Modifier.size((15 * scale).dp), FlowPurple)
                }
            }
            players.forEach { player ->
                val totals = stats.totals.getValue(player.id)
                val age = (catalog?.birthDateFor(player) ?: player.birthDate)?.let { CareerDate.parseIso(it).ageOn(date) }
                val shape = RoundedCornerShape((10 * scale).dp)
                val surname = tradeSurname(player.name)
                Row(Modifier.width((360 * scale).dp).padding(top = (7 * scale).dp)
                    .heightIn(min = (38 * scale).dp).clip(shape).background(FlowPale.copy(alpha = .65f))
                    .clickable(enabled, role = Role.Button, onClickLabel = "Ver ficha de $surname") {
                        selectedId = player.id
                    }
                    .padding(horizontal = (12 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(positionLabel(player.position), Modifier.width((38 * scale).dp), color = FlowPurple,
                        fontSize = (14 * scale).sp, fontWeight = FontWeight.Bold)
                    Text(surname, Modifier.weight(1f), color = FlowPurple, fontSize = (15 * scale).sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.width((46 * scale).dp), contentAlignment = Alignment.Center) {
                        KopaRatingBadge(player.rating, scale = scale)
                    }
                    SquadStatValue(age?.toString() ?: "—", 50, scale)
                    SquadStatValue(totals.goals.toString(), 39, scale)
                    SquadStatValue(totals.assists.toString(), 41, scale)
                }
            }
            if (stats.matchesWithoutCredits > 0) {
                val missing = stats.matchesWithoutCredits
                Text(if (missing == 1) "Faltan estadísticas individuales de 1 partido anterior."
                    else "Faltan estadísticas individuales de $missing partidos anteriores.",
                    Modifier.width((360 * scale).dp).padding(top = (12 * scale).dp), color = FlowMuted, fontSize = (13 * scale).sp)
            }
            Spacer(Modifier.height((16 * scale).dp))
        }
        CareerNavigationDock(0, onTab, navigation, enabled)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = navigation.reservedHeight))
    }
    val player = players.firstOrNull { it.id == selectedId }
    if (player != null) key(player.id) {
        SquadPlayerSaleSheet(controller, catalog, player, stats.totals.getValue(player.id),
            enabled, onDismiss = { selectedId = null }) { offer ->
            selectedId = null
            scope.launch { snackbar.showSnackbar("Venta completada · +${offer.price} monedas") }
        }
    }
}

@Composable
private fun SquadPlayerSaleSheet(
    controller: MatchController, catalog: KopaCatalog?, player: Player, totals: PlayerSeasonTotals,
    enabled: Boolean, onDismiss: () -> Unit, onSold: (CareerIncomingOffer) -> Unit
) {
    val season = controller.season ?: return
    val book = controller.book
    val date = remember(book) { TradeCalendar.date(book, season) }
    val window = remember(book) { TradeCalendar.saleWindow(book, season) }
    val market = book.markets[season.careerId]
    val ready = window != null && market?.windowStart == window.start &&
        market.offersGenerated && market.rivalsProcessed
    val target = market?.world?.players?.get(player.id)?.takeIf { it.clubId == season.userClub.teamId }
    val birthDate = catalog?.birthDateFor(player) ?: player.birthDate
    val price = if (window == null || ready) target?.price else null
    val value = price ?: MarketRules.playerStars(player.copy(birthDate = birthDate), window?.start ?: date)
    val team = catalog?.teams?.firstOrNull { it.id == season.userClub.teamId }
    val clubs = remember(catalog) { catalog?.teams.orEmpty().associateBy { it.id } }
    val leagues = remember(catalog) { catalog?.leagues.orEmpty().associate { it.id to it.name } }
    var searched by rememberSaveable(window?.start?.shortLabel) { mutableStateOf(false) }
    var buyerId by rememberSaveable(window?.start?.shortLabel) { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val offers = remember(searched, ready, book, player.id) {
        if (searched && ready) CareerMarket.saleOffers(book, player.id) else emptyList()
    }
    val chosen = offers.firstOrNull { it.buyerId == buyerId }
    TradePlayerSheet(
        tradeSurname(player.name), team, "${positionLabel(player.position)} · ${season.userClub.squad.team.name}", player.rating,
        birthDate?.let { CareerDate.parseIso(it).ageOn(date) }, value, season.seasonLabel, totals.goals,
        totals.assists, onDismiss = { if (enabled) onDismiss() }, showTradeMetrics = false
    ) {
        val error = controller.error
        when {
            window == null -> Text("Mercado cerrado", Modifier.align(Alignment.CenterHorizontally).padding(8.dp),
                color = FlowPurple, fontWeight = FontWeight.SemiBold)
            error != null -> {
                Text(error, color = FlowPurple, fontSize = 13.sp)
                SaleButton("Reintentar", enabled, controller::retryMarketOpening)
            }
            !searched || (!ready && enabled) -> SaleButton("Buscar ofertas", enabled) {
                searched = true
                if (!ready) controller.searchSaleOffers()
            }
            !ready -> KopaLoadingStatus("Buscando ofertas…")
            offers.isEmpty() -> {
                val coverage = target?.let(market.world::hasCoverageAfterSale) != false
                Text(if (coverage) "Ningún club puede ficharlo en esta ventana."
                    else "Necesitas mantener la cobertura en esta posición para venderlo.",
                    Modifier.fillMaxWidth().padding(vertical = 8.dp), color = FlowPurple, fontSize = 13.sp)
            }
            else -> {
                KopaReveal(rise = 8.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Clubes interesados", color = FlowPurple, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            offers.forEach { offer ->
                                val club = clubs[offer.buyerId]
                                SquadSaleOffer(offer, club, leagues[club?.leagueId], offer == chosen, enabled) {
                                    buyerId = offer.buyerId
                                    message = null
                                }
                            }
                        }
                        message?.let { Text(it, color = FlowPurple, fontSize = 13.sp) }
                        SaleButton(
                            if (chosen != null) "Vender por ${chosen.price} monedas" else "Elige un club",
                            enabled && chosen != null
                        ) {
                            if (chosen != null && !controller.sellPlayer(chosen) { onSold(chosen) }) {
                                message = "La oferta ya no está disponible."
                                buyerId = null
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SquadSaleOffer(
    offer: CareerIncomingOffer, club: KopaTeam?, league: String?, selected: Boolean,
    enabled: Boolean, onSelect: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(FlowPale.copy(alpha = .65f))
            .border(1.dp, if (selected) FlowPurple else FlowBorder, shape)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        if (club != null) KiryxCrest(club.primary, club.secondary, null, Modifier.size(29.dp, 32.dp))
        Column(Modifier.weight(1f)) {
            Text(club?.name ?: offer.buyerId, color = FlowPurple, fontWeight = FontWeight.Bold,
                fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            league?.let { Text(it, color = FlowPurple, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Text("${offer.price} monedas", color = FlowPurple, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SaleButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp).kopaPressFeedback(press), enabled = enabled,
        interactionSource = press, colors = ButtonDefaults.buttonColors(containerColor = FlowPurple, contentColor = Color.White)) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SquadStatValue(value: String, width: Int, scale: Float) {
    Text(value, Modifier.width((width * scale).dp), color = FlowPurple, fontSize = (14 * scale).sp,
        textAlign = TextAlign.Center, maxLines = 1)
}
