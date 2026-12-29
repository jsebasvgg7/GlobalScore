package me.globalscore.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.unit.Dp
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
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
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import me.globalscore.game.career.*
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.data.KopaTeam
import me.globalscore.game.domain.Position
import me.globalscore.game.presentation.MatchController

private val TradeOutline = Color(0xFF6B4FFF)
private val TradeCartPurple = Color(0xFF674FFF)
private val TradeCartPale = Color(0xFFF0EDFF)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun KopaTradeScreen(
    catalog: KopaCatalog?, controller: MatchController,
    trainer: String, titleFont: FontFamily, onProfile: () -> Unit, onSettings: () -> Unit,
    onExit: () -> Unit, onTab: (Int) -> Unit
) {
    val season = controller.season
    val clubId = season?.userClub?.teamId
    val market = controller.book.markets[season?.careerId]
    val buyer = market?.world?.clubs?.get(clubId)
    val currentDate = season?.let { TradeCalendar.date(controller.book, it) }
    val window = if (season != null && currentDate != null) TradeCalendar.window(season, currentDate) else null
    val legacy = controller.legacyMarketAvailable
    val open = buyer != null && controller.marketAvailable &&
        (legacy || (window != null && market.windowStart == window.start))
    val enabled = !controller.busy && !controller.externalBusy && controller.error == null
    val date = if (legacy && season != null) CareerCalendar.leagueOpening(season.startYear + 1) else currentDate
    val nextWindow = if (season != null && currentDate != null) TradeCalendar.windows(season)
        .firstOrNull { CareerCalendar.order(it.start) > CareerCalendar.order(currentDate) } else null
    var searchFocused by remember { mutableStateOf(false) }
    var query by rememberSaveable(season?.id) { mutableStateOf("") }
    var region by rememberSaveable(season?.id) { mutableStateOf("") }
    var position by rememberSaveable(season?.id) { mutableStateOf("") }
    var stars by rememberSaveable(season?.id) { mutableIntStateOf(0) }
    var filters by rememberSaveable { mutableStateOf(false) }
    var cart by rememberSaveable { mutableStateOf(false) }
    var inbox by rememberSaveable { mutableStateOf(false) }
    var confirmClose by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable(season?.id) { mutableStateOf<Int?>(null) }
    val offerWindow = window?.start?.takeIf {
        season != null && !season.finished && controller.book.isLatestSeason(season) && market?.windowStart == it
    }
    val offers = market?.incomingOffers.orEmpty().asReversed().sortedByDescending {
        it.status == IncomingOfferStatus.PENDING && it.window == offerWindow
    }
    val pendingOffers = offers.count { it.status == IncomingOfferStatus.PENDING && it.window == offerWindow }
    val generateOffers = open && !legacy && (!market.offersGenerated || !market.rivalsProcessed) && enabled
    LaunchedEffect(season?.id, window?.start, generateOffers) {
        if (generateOffers) controller.openMarket()
    }
    val teams = remember(catalog) { catalog?.teams.orEmpty().associateBy { it.id } }
    val searchablePlayers = remember(market, open, clubId, query) {
        if (!open) emptyList() else market.world.players.values.filter {
            it.clubId != clubId && it.player.name.contains(query.trim(), ignoreCase = true)
        }
    }
    fun matchesFilters(entry: MarketPlayer, region: String, position: String, stars: Int): Boolean =
        (region.isEmpty() || teams[entry.clubId]?.leagueId == region) &&
            (position.isEmpty() || entry.player.position.name == position) &&
            (stars == 0 || entry.price == stars)

    val rows = remember(searchablePlayers, region, position, stars, teams) {
        searchablePlayers.filter { matchesFilters(it, region, position, stars) }
            .sortedWith(compareByDescending<MarketPlayer> { it.player.rating }.thenBy { it.player.name })
    }
    val filtersActive = region.isNotEmpty() || position.isNotEmpty() || stars != 0
    val listState = rememberLazyListState()
    LaunchedEffect(query, region, position, stars) {
        listState.scrollToItem(0)
    }
    val coins = buyer?.coins ?: if (clubId != null && clubId in teams && catalog != null) {
        MarketSimulation.initialBudget(MarketRules.prestige(MarketRules.starterRating(catalog.squad(clubId, 0))))
    } else null

    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val navigation = careerNavigationGeometry(maxWidth, maxHeight)
        val scale = minOf(maxWidth.value / 402f, maxHeight.value / 760f)
        val dockTopInset = navigation.reservedHeight - (12 * navigation.scale).dp
        val dockBottomInset = (dockTopInset - (66 * navigation.scale).dp).coerceAtLeast(0.dp)
        val overlayDock = open && !legacy
        Column(
            Modifier.align(Alignment.TopCenter).width((402 * scale).dp).fillMaxHeight().padding(bottom = if (overlayDock) dockBottomInset else navigation.reservedHeight),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.fillMaxWidth().height((94 * scale).dp)) {
                FlowHeader(trainer, scale, true, onProfile, onSettings, onExit, !controller.busy && !controller.externalBusy)
            }
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = if (overlayDock) 0.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "MERCADO", Modifier.alignByBaseline(), color = FlowPurple, fontFamily = titleFont, fontWeight = FontWeight.ExtraBold,
                        fontSize = (30 * scale).sp, maxLines = 1
                    )
                    val displayedWindow = window.takeIf { open && !legacy }
                    if (displayedWindow != null) {
                        Text(
                            "${shortTradeDate(displayedWindow.start)}–${shortTradeDate(displayedWindow.end)}",
                            Modifier.alignBy { it.measuredHeight }.background(TradeOutline.copy(alpha = .05f), CircleShape)
                                .border(1.dp, TradeOutline, CircleShape)
                                .padding(horizontal = 7.dp, vertical = 3.5.dp),
                            color = TradeOutline, fontSize = (10 * scale).sp, lineHeight = (12 * scale).sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (coins != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TradeGlyph(TradeIcon.COINS, FlowPurple)
                            Text(" $coins", Modifier.semantics { contentDescription = "$coins monedas" }, color = FlowPurple, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (open && controller.busy) KopaLoadingStatus("Actualizando mercado…")
                if (open && controller.error != null) SaveStatus(controller)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    val searchShape = RoundedCornerShape(12.dp)
                    val searchTextStyle = LocalTextStyle.current.copy(
                        color = TradeOutline, fontSize = 14.sp, lineHeight = 18.sp,
                        platformStyle = compactPlatformText
                    )
                    BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true, enabled = open,
                        textStyle = searchTextStyle, cursorBrush = SolidColor(TradeOutline),
                        modifier = Modifier.weight(1f).onFocusChanged { searchFocused = it.isFocused }
                            .semantics { contentDescription = "Buscar jugador" }
                    ) { input ->
                        Row(
                            Modifier.heightIn(min = 44.dp).clip(searchShape)
                                .background(TradeOutline.copy(alpha = .05f))
                                .border(1.dp, TradeOutline, searchShape).padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TradeGlyph(TradeIcon.SEARCH, TradeOutline)
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty() && !searchFocused) {
                                    Text("Buscar jugador…", style = searchTextStyle, color = TradeOutline.copy(alpha = .65f),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                input()
                            }
                        }
                    }
                    TradeIconButton(
                        TradeIcon.FILTER, if (filtersActive) "Filtros activos" else "Filtros",
                        open, false, marked = filtersActive
                    ) { filters = true }
                    TradeIconButton(
                        TradeIcon.CART,
                        if (pendingOffers > 0) "Movimientos y ofertas · $pendingOffers pendientes" else "Movimientos y ofertas",
                        true, true, marked = pendingOffers > 0
                    ) { cart = true }
                }
                if (open) {
                    TradeTableHeader(Modifier.padding(top = 8.dp))
                    LazyColumn(
                        Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(FlowPale.copy(alpha = .40f)),
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 12.dp, end = 8.dp, top = 4.dp,
                            bottom = if (overlayDock) dockTopInset - dockBottomInset + 4.dp else 4.dp
                        )
                    ) {
                        if (rows.isEmpty()) item {
                            TradeEmptyState(
                                icon = null, title = "No encontramos jugadores",
                                action = when {
                                    filtersActive -> "Limpiar filtros"
                                    query.isNotEmpty() -> "Borrar búsqueda"
                                    else -> null
                                }
                            ) {
                                if (filtersActive) {
                                    region = ""
                                    position = ""
                                    stars = 0
                                } else {
                                    query = ""
                                }
                            }
                        }
                        items(rows, key = { it.id }) { entry ->
                            Row(
                                Modifier.fillMaxWidth().clickable(role = Role.Button) { selected = entry.id }.heightIn(min = 43.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(entry.player.position.label, Modifier.width(37.dp).padding(end = 5.dp), color = FlowPurple, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                Text(tradeSurname(entry.player.name), Modifier.weight(1f).padding(end = 4.dp), color = FlowPurple, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Box(Modifier.width(42.dp), contentAlignment = Alignment.Center) { KopaRatingBadge(entry.player.rating) }
                                TradeCell(tradeAge(entry, date)?.toString() ?: "—")
                                TradeCell(entry.price.toString(), width = 44, coin = true)
                                TradeCell(entry.price.toString(), star = true)
                            }
                        }
                    }
                    if (legacy) {
                        OutlinedButton(
                            { confirmClose = true },
                            enabled = !controller.busy && !controller.externalBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Comenzar temporada") }
                    }
                } else {
                    val available = controller.marketAvailable
                    val status = when {
                        available && controller.busy -> "Preparando mercado…"
                        available && controller.error != null -> "No se pudo abrir Trade"
                        available -> "Mercado abierto"
                        clubId == null -> "Trade no disponible"
                        season.finished && season.seasonNumber == CareerRules.maxSeasons -> "Carrera completada"
                        !controller.book.isLatestSeason(season) -> "Temporada histórica"
                        else -> {
                            val reopening = nextWindow?.start ?: CareerDate(season.startYear + 1, 7, 1)
                            "El mercado está cerrado\nhasta ${tradeHistoryDate(reopening)}"
                        }
                    }
                    val detail = when {
                        controller.error != null -> controller.error
                        available -> null
                        clubId == null -> "Disponible en carreras con clubes del catálogo."
                        !controller.book.isLatestSeason(season) -> "Puedes consultar los movimientos en el carrito."
                        season.finished && season.seasonNumber == CareerRules.maxSeasons -> null
                        else -> null
                    }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TradeWindowState(
                            status, detail, available, controller.busy,
                            action = when {
                                controller.busy -> null
                                controller.error != null -> "Reintentar"
                                else -> "Entrar al mercado"
                            },
                            enabled = !controller.externalBusy && (controller.error != null || (available && catalog != null))
                        ) {
                            when {
                                !available -> controller.retry()
                                controller.error != null -> controller.retryMarketOpening()
                                else -> controller.openMarket()
                            }
                        }
                    }
                }
            }
        }
        CareerNavigationDock(
            4, onTab, navigation, !controller.busy && !controller.externalBusy,
            background = if (overlayDock) Color.Transparent else Color.White
        )
    }

    val target = market?.world?.players?.get(selected)
    if (target != null && buyer != null && open && season != null) {
        val requirements = target.requirement
        val blocks = market.world.blocks(buyer, target)
        val team = teams[target.clubId]
        val totals = remember(season, target.id, target.player.name) {
            CareerCompetition.entries.flatMap { CareerLeaderboard.forSeason(season, it).players }
                .filter { it.playerId == target.id && it.name == target.player.name }
                .map { it.totals }
        }
        TradePlayerSheet(
            tradeSurname(target.player.name), team, team?.name ?: "Club", target.player.rating,
            tradeAge(target, date), target.price, season.seasonLabel,
            totals.takeIf { it.isNotEmpty() }?.sumOf { it.goals },
            totals.takeIf { it.isNotEmpty() }?.sumOf { it.assists }, onDismiss = { selected = null }
        ) {
            val panel = Modifier.background(FlowPale.copy(alpha = .55f), RoundedCornerShape(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Cláusula", Modifier.padding(start = 4.dp), color = FlowPurple, fontSize = 12.sp)
                    Row(
                        Modifier.fillMaxWidth().then(panel).heightIn(min = 38.dp).padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                    ) {
                        Text("Club", color = FlowPurple, fontSize = 12.sp)
                        Row(Modifier.semantics { contentDescription = "${requirements.prestige} estrellas" }) {
                            repeat(requirements.prestige) { KopaStar(size = 14.dp, filled = true) }
                        }
                        Text("· Lv. mín.", color = FlowPurple, fontSize = 12.sp)
                        KopaRatingBadge(requirements.rating, diameter = 20)
                        if (blocks.isNotEmpty()) {
                            Spacer(Modifier.width(2.dp))
                            TradeProfileIcon(Res.drawable.huge_alert_circle, 14.dp)
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Éxito", color = FlowPurple, fontSize = 12.sp)
                    Box(Modifier.then(panel).widthIn(min = 44.dp).heightIn(min = 38.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (blocks.isEmpty()) "${requirements.chance(buyer.rating)}%" else "—",
                            color = FlowPurple, fontSize = 14.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            if (blocks.isNotEmpty()) {
                Text(
                    blocks.joinToString(" · ") { it.label },
                    Modifier.fillMaxWidth().then(panel)
                        .border(1.dp, FlowPurple.copy(alpha = .32f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    color = FlowPurple, fontSize = 11.sp, textAlign = TextAlign.Center
                )
            }
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TradeProfileIcon(Res.drawable.kopa_trade_check, 10.dp)
                Text("Solo pagas si acepta la transferencia", color = FlowPurple, fontSize = 10.sp)
            }
            Button({
                controller.offerForPlayer(target.id)
                selected = null
                cart = true
                inbox = false
            }, enabled = enabled && blocks.isEmpty(), modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FlowPurple, contentColor = Color.White)
            ) {
                Text(if (MarketBlock.ROSTER_FULL in blocks) "Cupos llenos" else "Ofertar", fontWeight = FontWeight.Bold)
            }
        }
    }
    if (filters) {
        var draftRegion by rememberSaveable(region) { mutableStateOf(region) }
        var draftPosition by rememberSaveable(position) { mutableStateOf(position) }
        var draftStars by rememberSaveable(stars) { mutableIntStateOf(stars) }
        val resultCount = remember(searchablePlayers, draftRegion, draftPosition, draftStars, teams) {
            searchablePlayers.count { matchesFilters(it, draftRegion, draftPosition, draftStars) }
        }
        val shape = RoundedCornerShape(28.dp)
        ModalBottomSheet(
            onDismissRequest = { filters = false }, containerColor = Color.Transparent,
            shape = RoundedCornerShape(0.dp), dragHandle = null
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp)
                    .shadow(12.dp, shape, ambientColor = FlowPurple, spotColor = FlowPurple)
                    .background(Color.White, shape).clip(shape)
                    .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)
                    .padding(top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).width(96.dp).height(7.dp)
                    .background(FlowPale, CircleShape))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TradeGlyph(TradeIcon.FILTER, FlowPurple, Modifier.size(21.dp))
                    Text("Filtros", color = FlowPurple, fontFamily = titleFont, fontSize = 25.sp)
                }
                TradeFilterGroup("Región") {
                    TradeFilterChip("Todas", draftRegion.isEmpty()) { draftRegion = "" }
                    catalog?.leagues.orEmpty().forEach { league ->
                        TradeFilterChip(league.country, draftRegion == league.id) { draftRegion = league.id }
                    }
                }
                TradeFilterGroup("Posición") {
                    TradeFilterChip("Todas", draftPosition.isEmpty()) { draftPosition = "" }
                    Position.entries.forEach { option ->
                        TradeFilterChip(option.label, draftPosition == option.name) { draftPosition = option.name }
                    }
                }
                TradeFilterGroup("Estrellas") {
                    TradeFilterChip("Todas", draftStars == 0) { draftStars = 0 }
                    (1..5).forEach { level ->
                        TradeFilterChip(level.toString(), draftStars == level, star = true) { draftStars = level }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton({
                        draftRegion = ""
                        draftPosition = ""
                        draftStars = 0
                    }, enabled = draftRegion.isNotEmpty() || draftPosition.isNotEmpty() || draftStars != 0) {
                        Text("Limpiar")
                    }
                    Button(
                        onClick = {
                            region = draftRegion
                            position = draftPosition
                            stars = draftStars
                            filters = false
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = FlowPurple, contentColor = Color.White)
                    ) {
                        Text("Ver $resultCount ${if (resultCount == 1) "jugador" else "jugadores"}", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
    if (cart) {
        val shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
        ModalBottomSheet(
            onDismissRequest = { cart = false }, containerColor = Color.Transparent,
            shape = RoundedCornerShape(0.dp), dragHandle = null
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .shadow(12.dp, shape, ambientColor = FlowPurple, spotColor = FlowPurple)
                    .background(Color.White, shape).clip(shape).padding(horizontal = 21.dp)
                    .padding(top = 13.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).width(100.dp).height(8.dp)
                    .background(TradeCartPale, CircleShape))
                Row(
                    Modifier.align(Alignment.CenterHorizontally).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TradeCartTab("Movimientos", !inbox) { inbox = false }
                    TradeCartTab(if (pendingOffers > 0) "Ofertas · $pendingOffers" else "Ofertas", inbox) { inbox = true }
                }
                if (controller.busy) KopaLoadingStatus("Guardando movimiento…", Modifier.align(Alignment.CenterHorizontally))
                if (controller.error != null) SaveStatus(controller)
                val transfers = market?.transfers.orEmpty().asReversed()
                val failed = market?.ledger.orEmpty().asReversed().filterNot { it.succeeded }
                LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (inbox) {
                        if (offers.isEmpty()) item {
                            TradeCartEmpty(Res.drawable.kopa_trade_empty_offers, "Aún no has recibido ofertas")
                        }
                        items(offers, key = { "${it.window}:${it.playerId}" }) { offer ->
                            val team = teams[offer.buyerId]
                            val status = if (offer.status == IncomingOfferStatus.PENDING && offer.window != offerWindow)
                                IncomingOfferStatus.EXPIRED else offer.status
                            TradeLedgerCard {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            when (status) {
                                                IncomingOfferStatus.PENDING -> TradeProfileIcon(Res.drawable.huge_clock_alert, 14.dp)
                                                IncomingOfferStatus.ACCEPTED -> TradeProfileIcon(Res.drawable.huge_check, 14.dp)
                                                IncomingOfferStatus.REJECTED -> TradeProfileIcon(Res.drawable.huge_cancel_01, 14.dp)
                                                IncomingOfferStatus.EXPIRED -> Unit
                                            }
                                            TradeLedgerChip(team?.name ?: offer.buyerId, height = 20.dp)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            season?.userClub?.let {
                                                KiryxCrest(it.color, it.secondaryColor, null, Modifier.size(26.dp, 29.dp),
                                                    outlineWidth = 1.dp, outlineColor = FlowBorder)
                                            }
                                            TradeLedgerName(offer.playerName)
                                        }
                                    }
                                    TradeLedgerValue("Oferta", offer.price.toString(), offer.rating)
                                }
                                Row(
                                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (status == IncomingOfferStatus.PENDING) {
                                        TradeDecisionButton(Res.drawable.huge_cancel_01, "Rechazar oferta", enabled && open) {
                                            controller.decideIncomingOffer(offer, accept = false)
                                        }
                                    }
                                    if (status == IncomingOfferStatus.REJECTED) TradeLedgerChip("oferta rechazada", filled = true, icon = Res.drawable.huge_cancel_01)
                                    TradeLedgerChip(tradeHistoryDate(offer.window))
                                    if (status == IncomingOfferStatus.ACCEPTED) TradeLedgerChip("oferta aceptada", filled = true, icon = Res.drawable.huge_check)
                                    if (status == IncomingOfferStatus.EXPIRED) TradeLedgerChip("Vencida")
                                    if (status == IncomingOfferStatus.PENDING) {
                                        TradeDecisionButton(Res.drawable.huge_check, "Aceptar oferta", enabled && open) {
                                            controller.decideIncomingOffer(offer, accept = true)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (transfers.isEmpty() && failed.isEmpty()) item {
                            TradeCartEmpty(Res.drawable.kopa_trade_empty_moves, "Aún no hay movimientos")
                        }
                        items(transfers) { entry ->
                            val team = teams[entry.clubId]
                            TradeLedgerCard {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (team != null) KiryxCrest(team.primary, team.secondary, null, Modifier.size(36.dp, 39.dp),
                                        outlineWidth = 1.dp, outlineColor = FlowBorder)
                                    Column(Modifier.weight(1f)) {
                                        TradeLedgerName(entry.playerName)
                                        Text(team?.name ?: entry.clubId, color = FlowPurple, style = TradeLedgerTextStyle(12, 14),
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    TradeLedgerValue("Valor", "${if (entry.sale) "+" else "−"}${entry.price}", entry.rating)
                                }
                                Row(
                                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TradeLedgerChip(entry.position?.let(::positionLabel) ?: "—", filled = true)
                                    TradeLedgerChip(entry.date?.let(::tradeHistoryDate) ?: "—")
                                    Box(
                                        Modifier.size(40.dp, TradeLedgerChipHeight).background(FlowPurple, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            painterResource(Res.drawable.huge_logout_01), if (entry.sale) "Salida" else "Llegada",
                                            Modifier.size(15.dp).scale(scaleX = if (entry.sale) 1f else -1f, scaleY = 1f),
                                            colorFilter = ColorFilter.tint(Color.White)
                                        )
                                    }
                                }
                            }
                        }
                        if (failed.isNotEmpty()) item {
                            Text("Intentos fallidos", color = FlowPurple, fontWeight = FontWeight.SemiBold)
                        }
                        items(failed, key = { it.playerId }) { entry ->
                            val team = teams[entry.sellerId]
                            TradeLedgerCard {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (team != null) KiryxCrest(team.primary, team.secondary, null, Modifier.size(36.dp, 39.dp),
                                        outlineWidth = 1.dp, outlineColor = FlowBorder)
                                    Column(Modifier.weight(1f)) {
                                        TradeLedgerName(market?.world?.players?.get(entry.playerId)?.player?.name.orEmpty())
                                        Text(team?.name ?: entry.sellerId, color = FlowPurple, style = TradeLedgerTextStyle(12, 14),
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    TradeLedgerRating(entry.rating)
                                }
                                Row(
                                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TradeLedgerChip("fichaje fallido", filled = true, icon = Res.drawable.huge_user_remove_01)
                                    TradeLedgerChip(entry.date?.let(::tradeHistoryDate) ?: "—")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("Comenzar temporada", color = FlowPurple) },
            text = { Text("Se incorporarán los fichajes y comenzará la siguiente temporada.") },
            confirmButton = { Button({ confirmClose = false; controller.advanceSeason { onTab(0) } }, enabled = enabled && open) { Text("Comenzar temporada") } },
            dismissButton = { TextButton({ confirmClose = false }) { Text("Volver a Trade") } }
        )
    }
}

@Composable
private fun TradeWindowState(
    title: String, detail: String?, available: Boolean, busy: Boolean, action: String?, enabled: Boolean, onAction: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(54.dp)) {
            Image(painterResource(Res.drawable.huge_store_01), null, Modifier.align(Alignment.BottomStart).size(48.dp),
                colorFilter = ColorFilter.tint(TradeOutline))
            if (!available) Box(
                Modifier.align(Alignment.TopEnd).size(23.dp).background(Color.White, CircleShape)
                    .border(2.dp, TradeOutline, CircleShape),
                contentAlignment = Alignment.Center
            ) { TradeProfileIcon(Res.drawable.huge_cancel_01, 13.dp) }
        }
        if (!busy || !available) Text(title, color = TradeOutline, fontSize = 17.sp, lineHeight = 20.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (busy) KopaLoadingStatus(if (available) title else "Actualizando mercado…")
        detail?.let { Text(it, color = FlowPurple, textAlign = TextAlign.Center, fontSize = 13.sp) }
        if (action != null) Button(
            onAction, Modifier.padding(top = 12.dp), enabled = enabled,
            colors = ButtonDefaults.buttonColors(
                containerColor = TradeOutline, contentColor = Color.White,
                disabledContainerColor = FlowBorder, disabledContentColor = Color.White
            ),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp)
        ) { Text(action, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
    }
}

@Composable
private fun TradeEmptyState(icon: DrawableResource?, title: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TradeOutline.copy(alpha = .05f)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon == null) TradeGlyph(TradeIcon.SEARCH, FlowPurple, Modifier.size(23.dp))
        else TradeProfileIcon(icon, 23.dp)
        Text(title, color = FlowPurple, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (action != null) TextButton(onAction) { Text(action, color = FlowPurple) }
    }
}

@Composable
private fun TradeCartTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.widthIn(min = 120.dp).heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.widthIn(min = 120.dp).heightIn(min = 35.dp)
                .background(if (selected) TradeCartPurple else TradeCartPale, CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = if (selected) Color.White else TradeCartPurple, fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun TradeCartEmpty(icon: DrawableResource, title: String) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 130.dp).background(Color(0xFFF7F6FF), shape)
            .border(1.dp, Color(0xFFCBC0FF), shape).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        FlowIcon(icon, null, Modifier.size(26.dp), TradeCartPurple)
        Text(title, color = TradeCartPurple, fontSize = 17.sp, lineHeight = 21.sp,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun TradeLedgerCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier.fillMaxWidth().background(TradeOutline.copy(alpha = .05f), shape)
            .border(1.dp, FlowBorder, shape).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content
    )
}

@Composable
private fun TradeLedgerName(name: String) {
    Text(tradeSurname(name), color = FlowPurple, style = TradeLedgerTextStyle(17, 19), fontWeight = FontWeight.Bold,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun TradeLedgerValue(label: String, amount: String, rating: Int?) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        TradeProfileMetric(label) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                TradeGlyph(TradeIcon.COINS, FlowPurple, Modifier.size(15.dp))
                Text(amount, color = FlowPurple, fontSize = 14.sp)
            }
        }
        TradeLedgerRating(rating)
    }
}

@Composable
private fun TradeLedgerRating(rating: Int?) {
    TradeProfileMetric("Lv.") {
        if (rating == null) Text("—", color = FlowPurple, fontSize = 12.sp)
        else KopaRatingBadge(rating, diameter = 26)
    }
}

private val TradeLedgerChipHeight = 28.dp

@Composable
private fun TradeLedgerTextStyle(size: Int, line: Int) = LocalTextStyle.current.copy(
    fontSize = size.sp, lineHeight = line.sp, platformStyle = compactPlatformText
)

@Composable
private fun TradeLedgerChip(
    label: String, filled: Boolean = false, icon: DrawableResource? = null, height: Dp = TradeLedgerChipHeight
) {
    val tint = if (filled) Color.White else FlowPurple
    Row(
        Modifier.height(height).background(if (filled) FlowPurple else Color.Transparent, CircleShape)
            .border(1.dp, if (filled) FlowPurple else FlowBorder, CircleShape).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) Image(painterResource(icon), null, Modifier.size(14.dp), colorFilter = ColorFilter.tint(tint))
        Text(label, color = tint, style = TradeLedgerTextStyle(12, 14), fontWeight = FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TradeDecisionButton(icon: DrawableResource, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp, 44.dp)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label }, contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(40.dp, TradeLedgerChipHeight).background(FlowPurple.copy(alpha = if (enabled) 1f else .45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(painterResource(icon), null, Modifier.size(17.dp), colorFilter = ColorFilter.tint(Color.White))
        }
    }
}

private fun tradeHistoryDate(date: CareerDate): String =
    "${date.day.toString().padStart(2, '0')} ${CareerCalendar.monthNames[date.month - 1].take(3)} ${date.year}"

private fun tradeDate(date: CareerDate): String =
    "${date.day} de ${CareerCalendar.monthNames[date.month - 1]}"

private val tradeSurnameParticles = setOf("ben", "da", "de", "del", "di", "do", "dos", "el", "la", "las", "los", "mac", "van", "von")
private val tradeCompoundSurnames = mapOf(
    "Ruiz de Galarreta" to "Ruiz de Galarreta",
    "Raúl García de Haro" to "García de Haro",
    "Jørgen Strand Larsen" to "Strand Larsen",
    "Emile Smith Rowe" to "Smith Rowe",
    "Randal Kolo Muani" to "Kolo Muani",
    "Daniel Heuer Fernandes" to "Heuer Fernandes",
    "David Møller Wolfe" to "Møller Wolfe",
    "Albert Sambi Lokonga" to "Sambi Lokonga"
)

internal fun tradeSurname(name: String): String {
    tradeCompoundSurnames[name]?.let { return it }
    val parts = name.trim().split(Regex("""\s+"""))
    var start = parts.lastIndex
    while (start > 0 && parts[start - 1].lowercase() in tradeSurnameParticles) {
        start--
    }
    return parts.subList(start, parts.size).joinToString(" ")
}

private fun shortTradeDate(date: CareerDate): String =
    "${date.day} ${CareerCalendar.monthNames[date.month - 1].take(3)}"

private fun tradeAge(entry: MarketPlayer, date: CareerDate?): Int? = if (date == null) null else
    entry.player.birthDate?.let { CareerDate.parseIso(it).ageOn(date).takeIf { age -> age >= 0 } }

@Composable
private fun TradeTableHeader(modifier: Modifier) {
    Row(modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Jugadores", Modifier.weight(1f), color = FlowPurple, fontSize = 12.sp)
        TradeCell("Lv.", 42)
        TradeCell("Edad")
        TradeCell("Valor", 44)
        TradeCell("", star = true)
    }
}

@Composable
private fun TradeCell(label: String, width: Int = 36, coin: Boolean = false, star: Boolean = false) {
    Row(Modifier.width(width.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (coin) TradeGlyph(TradeIcon.COINS, FlowPurple, Modifier.size(12.dp))
        if (star) KopaStar(size = 12.dp, filled = label.isEmpty())
        if (label.isNotEmpty()) Text(label, color = FlowPurple, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TradePlayerSheet(
    name: String, team: KopaTeam?, subtitle: String, rating: Int, age: Int?, price: Int,
    seasonLabel: String, goals: Int?, assists: Int?, onDismiss: () -> Unit,
    showTradeMetrics: Boolean = true, content: @Composable ColumnScope.() -> Unit
) {
    val sheetShape = RoundedCornerShape(28.dp)
    ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = Color.Transparent,
        shape = RoundedCornerShape(0.dp), dragHandle = null
    ) {
        val panel = Modifier.background(FlowPale.copy(alpha = .55f), RoundedCornerShape(10.dp))
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp)
                .shadow(12.dp, sheetShape, ambientColor = FlowPurple, spotColor = FlowPurple)
                .background(Color.White, sheetShape).clip(sheetShape)
                .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)
                .padding(top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(96.dp).height(7.dp)
                .background(FlowPale, CircleShape))
            Spacer(Modifier.height(4.dp))
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (team != null) KiryxCrest(team.primary, team.secondary, null, Modifier.size(40.dp, 44.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        name, color = FlowPurple, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        subtitle, color = FlowPurple, fontSize = 12.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TradeProfileMetric("Lv.") { KopaRatingBadge(rating, diameter = 26) }
                TradeProfileMetric("Edad") {
                    Text("${age ?: "—"}", color = FlowPurple, fontSize = 15.sp)
                }
                TradeProfileMetric("Valor") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TradeGlyph(TradeIcon.COINS, FlowPurple, Modifier.size(16.dp))
                        Text("${price}", color = FlowPurple, fontSize = 15.sp)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Temp. ${seasonLabel}", Modifier.padding(start = 4.dp), color = FlowPurple, fontSize = 12.sp)
                Row(
                    Modifier.fillMaxWidth().then(panel).heightIn(min = 38.dp).padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TradeProfileStat(Res.drawable.kopa_squad_goals, "${goals ?: "—"} ${if (goals == 1) "gol" else "goles"}")
                    TradeProfileStat(Res.drawable.huge_shoes, "${assists ?: "—"} asist.", rotation = 44f)
                    if (showTradeMetrics) {
                        TradeProfileStat(Res.drawable.huge_football_pitch, "— jug.", "Partidos jugados sin registro")
                        TradeProfileStat(Res.drawable.huge_star, "$price", "$price estrellas")
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun TradeProfileIcon(resource: org.jetbrains.compose.resources.DrawableResource, size: Dp, rotation: Float = 0f) {
    Image(painterResource(resource), null, Modifier.size(size).rotate(rotation), colorFilter = ColorFilter.tint(FlowPurple))
}

@Composable
private fun TradeProfileStat(
    icon: org.jetbrains.compose.resources.DrawableResource, label: String, description: String? = null,
    rotation: Float = 0f
) {
    Row(
        Modifier.semantics { if (description != null) contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TradeProfileIcon(icon, 13.dp, rotation)
        Text(label, color = FlowPurple, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun TradeProfileMetric(label: String, content: @Composable () -> Unit) {
    Column(
        Modifier.widthIn(min = 34.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, color = FlowPurple, fontSize = 11.sp)
        Box(Modifier.heightIn(min = 24.dp), contentAlignment = Alignment.Center) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TradeFilterGroup(label: String, content: @Composable FlowRowScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = FlowPurple, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
private fun TradeFilterChip(label: String, selected: Boolean, star: Boolean = false, onClick: () -> Unit) {
    val contentColor = if (selected) Color.White else FlowPurple
    FilterChip(
        selected = selected, onClick = onClick, shape = CircleShape, border = null,
        label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
        leadingIcon = if (star) ({
            Image(
                painterResource(Res.drawable.huge_star), "Estrellas", Modifier.size(13.dp),
                colorFilter = ColorFilter.tint(contentColor)
            )
        }) else null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = FlowPale, labelColor = FlowPurple,
            selectedContainerColor = FlowPurple, selectedLabelColor = Color.White
        )
    )
}

private enum class TradeIcon { SEARCH, FILTER, CART, COINS }

@Composable
private fun TradeIconButton(icon: TradeIcon, label: String, enabled: Boolean, filled: Boolean, marked: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val outline = if (filled) Modifier else Modifier.border(1.dp, TradeOutline, shape)
    Box(
        Modifier.size(44.dp).clip(shape).background(if (filled) FlowPurple else TradeOutline.copy(alpha = .05f))
            .then(outline).semantics { contentDescription = label }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        TradeGlyph(icon, if (filled) Color.White else TradeOutline)
        if (marked) {
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(6.dp).background(if (filled) Color.White else TradeOutline, CircleShape))
        }
    }
}

@Composable
private fun TradeGlyph(icon: TradeIcon, tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
    val resource = when (icon) {
        TradeIcon.SEARCH -> null
        TradeIcon.FILTER -> Res.drawable.huge_filter_vertical
        TradeIcon.CART -> Res.drawable.huge_shopping_cart_02
        TradeIcon.COINS -> Res.drawable.huge_coins_01
    }
    if (resource != null) {
        Image(painterResource(resource), null, modifier, colorFilter = ColorFilter.tint(tint))
    } else {
        Canvas(modifier) {
            val unit = size.width / 24f
            drawCircle(tint, 6.5f * unit, Offset(10f * unit, 10f * unit), style = Stroke(1.6f * unit))
            drawLine(tint, Offset(15f * unit, 15f * unit), Offset(21f * unit, 21f * unit), 1.6f * unit)
        }
    }
}

@Composable
internal fun KopaStar(size: Dp = 16.dp, filled: Boolean = false, description: String? = null) {
    val resource = if (filled) Res.drawable.huge_star_filled else Res.drawable.huge_star
    Image(painterResource(resource), description, Modifier.size(size), colorFilter = ColorFilter.tint(FlowPurple))
}

