package me.globalscore.game.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.game.generated.resources.*
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.painterResource
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.*
import me.globalscore.game.career.*
import me.globalscore.game.presentation.*

private val Purple = Color(0xFF694AFF)
private val Pale = Color(0xFFF0ECFF)
private val Edge = Color(0xFFD8CEFF)

@Composable
fun KopaApp(
    environment: GameEnvironment?,
    controller: MatchController,
    cloud: CareerCloudController,
    onExitHost: (() -> Unit)? = null,
    hostNavigation: (@Composable () -> Unit)? = null,
    hostHeader: (@Composable (() -> Unit) -> Unit)? = null,
    hostAvatar: (@Composable (Modifier, @Composable () -> Unit) -> Unit)? = null,
    hostDarkTheme: Boolean = false,
    hostStatusBar: (@Composable (Boolean) -> Unit)? = null,
) {
    val catalog by produceState<KopaCatalog?>(null) {
        value = try { KopaCatalog.load() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
    }
    LaunchedEffect(catalog) { controller.kopaCatalog = catalog }
    val body = FontFamily(Font(Res.font.elms_regular), Font(Res.font.elms_bold, FontWeight.Bold))
    val title = FontFamily(Font(Res.font.outfit, FontWeight.ExtraBold))
    val base = Typography()
    val typography = Typography(bodyLarge = base.bodyLarge.copy(fontFamily = body), bodyMedium = base.bodyMedium.copy(fontFamily = body), bodySmall = base.bodySmall.copy(fontFamily = body), labelLarge = base.labelLarge.copy(fontFamily = body), titleLarge = base.titleLarge.copy(fontFamily = body, fontWeight = FontWeight.Bold), titleMedium = base.titleMedium.copy(fontFamily = body, fontWeight = FontWeight.Bold), headlineLarge = base.headlineLarge.copy(fontFamily = body, fontWeight = FontWeight.Bold), headlineMedium = base.headlineMedium.copy(fontFamily = body, fontWeight = FontWeight.Bold))
    var destination by rememberSaveable { mutableStateOf("home") }
    var newOrigin by rememberSaveable { mutableStateOf("home") }
    var profileOrigin by rememberSaveable { mutableStateOf("home") }
    var preview by rememberSaveable { mutableStateOf(false) }
    var previewFromClub by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(controller.page, controller.match) {
        if (controller.page != GamePage.MATCH || controller.match != null) {
            preview = false
            previewFromClub = false
        }
    }
    var owner by rememberSaveable { mutableStateOf(cloud.identity?.id) }
    LaunchedEffect(cloud.identity?.id) { if (owner != cloud.identity?.id) { owner = cloud.identity?.id; destination = "home" } }
    LaunchedEffect(destination, controller.busy, controller.externalBusy, controller.page) {
        if ((destination == "profile" || (onExitHost != null && destination == "home")) && !controller.busy && !controller.externalBusy && controller.page != GamePage.HOME) controller.home()
    }
    val openCareerProfile: () -> Unit = {
        controller.home()
        profileOrigin = destination
        destination = "profile"
    }
    val goHome: () -> Unit = {
        controller.home()
        destination = "home"
        onExitHost?.invoke()
    }
    val dockIndicator = remember(cloud.identity?.id, controller.season?.careerId) { Animatable(-1f) }
    val showHostedHome = onExitHost != null && (destination == "home" || !cloud.initialized || !controller.ready)
    val darkHome = showHostedHome && hostDarkTheme
    val colors = if (darkHome) MaterialTheme.colorScheme else lightColorScheme(
        primary = Purple, onPrimary = Color.White, background = Color.White,
        surface = Color.White, onSurface = Purple, outline = Edge,
    )
    hostStatusBar?.invoke(darkHome)
    CompositionLocalProvider(LocalCareerDockIndicator provides dockIndicator, LocalKopaTrainerAvatar provides hostAvatar) {
        MaterialTheme(colorScheme = colors, typography = typography) {
            Surface(Modifier.fillMaxSize()) {
                when {
                    showHostedHome -> KopaHome(
                        controller, cloud, title,
                        onNew = { newOrigin = "home"; destination = "new" },
                        onOpened = { destination = "career" },
                        onProfile = { if (controller.ready && cloud.initialized) openCareerProfile() },
                        hostNavigation = hostNavigation,
                        hostHeader = hostHeader,
                        dark = darkHome,
                    )
                    cloud.identity == null -> Login(cloud, controller)
                    !controller.ready -> Column(Modifier.safeContentPadding().padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (controller.error == null) KopaLoadingStatus("Preparando KOPA…")
                        else SaveStatus(controller)
                    }
                    destination == "profile" -> KopaProfileScreen(cloud, controller, catalog, title,
                        { destination = if (onExitHost != null) profileOrigin else if (controller.season == null) "home" else "career" },
                        controller::openSettings,
                        { saved -> controller.selectSeason(saved.id); destination = "career" },
                        { newOrigin = "profile"; destination = "new" })
                    destination == "squad" && controller.season != null -> KopaSquadStatsScreen(
                        controller, cloud.trainerName, title, catalog, openCareerProfile,
                        controller::openSettings, goHome
                    ) { index ->
                        when (index) {
                            0 -> destination = "career"
                            1 -> { controller.prepareCareer(); destination = "career" }
                            2 -> destination = "rank"
                            3 -> destination = "calendar"
                            4 -> destination = "trade"
                        }
                    }
                    destination == "rank" -> KopaRankScreen(controller, cloud, openCareerProfile,
                        controller::openSettings, goHome,
                        { destination = "career"; controller.club() },
                        { destination = "career"; controller.prepareCareer() },
                        { destination = "career"; controller.prepareCareer(); preview = true }, { destination = "calendar" }, { destination = "trade" })
                    destination == "calendar" -> KopaCalendarScreen(controller, cloud, openCareerProfile,
                        controller::openSettings, goHome,
                        { destination = "career"; controller.club() },
                        { destination = "career"; controller.prepareCareer() },
                        { destination = "rank" }, { destination = "trade" })
                    destination == "trade" -> KopaTradeScreen(
                        catalog, controller, cloud.trainerName, title, openCareerProfile, controller::openSettings,
                        goHome
                    ) { index ->
                        when (index) {
                            0 -> { destination = "career"; controller.club() }
                            1 -> { destination = "career"; controller.prepareCareer() }
                            2 -> destination = "rank"
                            3 -> destination = "calendar"
                        }
                    }
                    destination == "achievements" -> KopaAchievementsScreen(controller, cloud, openCareerProfile,
                        controller::openSettings, goHome,
                        { destination = "career"; controller.club() },
                        { destination = "career"; controller.prepareCareer() },
                        { destination = "rank" }, { destination = "calendar" }, { destination = "trade" })
                    (onExitHost == null || destination == "career") && controller.page == GamePage.MATCH && controller.isCareerMatch && controller.match != null -> KopaMatchScreen(controller, cloud, openCareerProfile, controller::openSettings, goHome)
                    (onExitHost == null || destination == "career") && controller.page == GamePage.MATCH && controller.isCareerMatch && preview -> KopaMatchPreviewScreen(controller, cloud, {
                        if (previewFromClub) controller.club()
                        preview = false
                        previewFromClub = false
                        destination = "career"
                    }, openCareerProfile, controller::openSettings, { preview = false; goHome() }, { preview = false; controller.club(); destination = "rank" }, { preview = false; controller.club(); destination = "calendar" }, { preview = false; controller.club(); destination = "trade" })
                    (onExitHost == null || destination == "career") && controller.page == GamePage.MATCH && controller.match == null && controller.isCareerMatch -> KopaTeamPage(
                        controller, cloud, catalog, openCareerProfile,
                        controller::openSettings,
                        goHome, { destination = "career"; preview = true }, { controller.club(); destination = "rank" }, { controller.club(); destination = "calendar" }, { controller.club(); destination = "trade" })
                    environment != null && controller.page == GamePage.MATCH -> MatchPrototype(environment, controller, cloud)
                    destination == "new" -> KopaNewCareerFlow(
                        title, controller, { destination = "career" }, { destination = newOrigin })
                    destination == "career" -> CareerDashboard(controller, cloud, title, catalog, goHome, openCareerProfile, controller::openSettings, { destination = "rank" }, { destination = "calendar" }, { destination = "achievements" }, { destination = "trade" }, { destination = "squad" }) {
                        controller.prepareCareer {
                            if (controller.match == null) {
                                previewFromClub = true
                                preview = true
                            }
                        }
                    }
                    else -> KopaHome(
                        controller, cloud, title,
                        onNew = { newOrigin = "home"; destination = "new" },
                        onOpened = { destination = "career" },
                        onProfile = if (onExitHost != null) openCareerProfile else null,
                        hostNavigation = null,
                        hostHeader = null,
                    )
                }
                if (controller.settingsOpen && cloud.identity != null && controller.ready) {
                    KopaSettingsDialog(cloud, controller, title) {
                        controller.closeSettings()
                        if (controller.season == null && destination != "profile") destination = "home"
                    }
                }
            }
        }
    }
}

@Composable
private fun Login(cloud: CareerCloudController, controller: MatchController) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val enabled = cloud.initialized && controller.scopeAvailable && !cloud.busy && !controller.externalBusy
    Column(Modifier.fillMaxSize().safeContentPadding().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(36.dp).background(Purple), contentAlignment = Alignment.Center) {
                Image(painterResource(Res.drawable.huge_award_01), null, Modifier.size(26.dp), colorFilter = ColorFilter.tint(Color.White))
            }
            Text("GLOBALSCORE", color = Color(0xFF19191E), style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(12.dp))
        Text("Iniciar\nsesión", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 48.sp, lineHeight = 49.sp), color = Color(0xFF19191E))
        Text("·  ACCEDE A TU CUENTA  ·", color = Color.Gray, style = MaterialTheme.typography.labelLarge)
        Image(painterResource(Res.drawable.auth_login_illustration), "Ilustración de predicciones de fútbol", Modifier.fillMaxWidth().height(210.dp))
        HorizontalDivider(color = Pale)
        Text("Correo", color = Color.Gray)
        OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), placeholder = { Text("usuario@gmail.com") }, singleLine = true, shape = CircleShape, enabled = !cloud.busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        Text("Contraseña", color = Color.Gray)
        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), placeholder = { Text("••••••••") }, singleLine = true, shape = CircleShape, visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(), trailingIcon = { TextButton(onClick = { visible = !visible }) { Text(if (visible) "Ocultar" else "Ver") } }, enabled = !cloud.busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        cloud.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        controller.error?.let { SaveStatus(controller) }
        if (cloud.busy) KopaLoadingStatus("Verificando sesión…")
        Button(onClick = { val credential = password; password = ""; cloud.signIn(email.trim(), credential) }, enabled = enabled && email.isNotBlank() && password.isNotBlank(), modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Inicia sesión") }
        if (!cloud.initialized && !cloud.busy) OutlinedButton(onClick = cloud::retryInitialization, modifier = Modifier.fillMaxWidth()) { Text("Reintentar conexión") }
        Text("Usa tu cuenta de GlobalScore test", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun KopaHome(
    controller: MatchController, cloud: CareerCloudController, title: FontFamily,
    onNew: () -> Unit, onOpened: () -> Unit,
    onProfile: (() -> Unit)?,
    hostNavigation: (@Composable () -> Unit)?,
    hostHeader: (@Composable (() -> Unit) -> Unit)?,
    dark: Boolean = false,
) {
    val book = controller.book
    val careers = book.careers
    val history = controller.season?.let { careers[it.careerId] } ?: careers.values.firstOrNull()
    val season = history?.first()
    val action = remember(season) { kopaHomeAction(season) }
    val categories = remember(history) { season?.let { CareerAchievements.categories(book, it.careerId) }.orEmpty() }
    val completed = categories.sumOf { it.completed }
    val total = categories.sumOf { it.milestones.size }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val upcoming: (String) -> Unit = { section -> scope.launch { snackbar.showSnackbar("$section · Próximamente") } }
    val error = controller.error
    val preparing = hostHeader != null && (!controller.ready || !cloud.initialized)
    val checkingCloud = !preparing && cloud.checkingHostedCloud && !cloud.recoveryPending
    LaunchedEffect(error, controller.busy, preparing) {
        if (error != null && !controller.busy && !preparing) {
            val result = snackbar.showSnackbar(error, actionLabel = "Reintentar", duration = SnackbarDuration.Indefinite)
            if (result == SnackbarResult.ActionPerformed) controller.retry()
        }
    }
    val seasonContext = season?.let {
        val status = when {
            it.finished -> "Temporada finalizada"
            action == KopaHomeAction.CONFIRM_RESULT -> "Resultado pendiente"
            action == KopaHomeAction.RESUME_MATCH ->
                if (it.active?.finished == true) "Tanda de penales" else "Minuto ${it.active?.elapsedMinute}′"
            else -> it.nextRoundLabel
        }
        "${cardClubName(it.userClub.squad.team.name)} · $status"
    }
    Box(Modifier.fillMaxSize()) {
        KopaHomeScreen(
            username = cloud.trainerName,
            seasonYear = season?.seasonLabel,
            seasonLabel = seasonContext ?: "Tu historia empieza aquí",
            progressLabel = if (season == null) "Elige tu región y tu equipo" else "$completed de $total objetivos completados",
            progress = if (total > 0) completed.toFloat() / total else null,
            actionLabel = action.label,
            enabled = !preparing && !checkingCloud && !controller.busy && !controller.externalBusy && error == null,
            titleFont = title,
            onContinue = { if (season != null) controller.openCareerFromHome(season.id, onOpened) else onNew() },
            onPlus = { upcoming("Plus") },
            onNotifications = { upcoming("Notificaciones") },
            onHome = { upcoming("Inicio") },
            onRanking = { upcoming("Ranking") },
            onStats = { upcoming("Estadísticas") },
            hostHeader = if (hostHeader == null) null else ({ hostHeader(requireNotNull(onProfile)) }),
            preparationStatus = if (!preparing && !checkingCloud) null else ({
                val failure = cloud.message ?: error
                if (failure == null) KopaLoadingStatus(if (checkingCloud) "Buscando carreras…" else "Preparando KOPA…", dark = dark)
                else {
                    Text(failure, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                    TextButton(
                        onClick = { if (!cloud.initialized) cloud.retryInitialization() else controller.retry() },
                        enabled = !cloud.busy && !controller.busy,
                    ) { Text("Reintentar") }
                }
            }),
            reviewSync = if (hostHeader != null && (cloud.hasConflict || cloud.recoveryPending)) ({
                controller.openSettings()
            }) else null,
            showNavigation = hostNavigation == null,
            dark = dark,
        )
        if (hostNavigation != null) Box(Modifier.align(Alignment.BottomCenter)) { hostNavigation() }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeContentPadding())
    }
}

@Composable
private fun CareerDashboard(controller: MatchController, cloud: CareerCloudController, title: FontFamily, catalog: KopaCatalog?, back: () -> Unit, profile: () -> Unit, tools: () -> Unit, rank: () -> Unit, calendar: () -> Unit, achievements: () -> Unit, trade: () -> Unit, squad: () -> Unit, onReviewSquad: () -> Unit) {
    val season = controller.season ?: return
    var tab by rememberSaveable(season.id) { mutableIntStateOf(0) }
    var showHistory by rememberSaveable(season.id) { mutableStateOf(false) }
    val history = controller.book.careers[season.careerId].orEmpty()
    val objectives = remember(history, season.careerId) {
        CareerAchievements.categories(controller.book, season.careerId)
    }
    val clubPalette = catalog?.teams?.firstOrNull { it.id == season.userClub.teamId }
    val rivalClub = if (season.finished) null else season.matchClubs.first { it.squad.team == season.rival.team }
    val rivalPalette = catalog?.teams?.firstOrNull { it.id == rivalClub?.teamId }
    val standings = CareerRules.standings(season)
    val standing = standings.first { it.club.id == 0 }
    val seasonTrophies = remember(season) {
        if (!season.finished) emptyList()
        else listOf(
            KopaSeasonTrophy("Liga", achievementTrophy(season.leagueId), CareerAchievements.isLeagueChampion(season)),
            KopaSeasonTrophy("KOPA", Res.drawable.kopa_championship_trophy, season.kopa?.champion?.id == 0),
            KopaSeasonTrophy("Copa", achievementCup(season.leagueId), season.cup?.champion(season.seed) == 0)
        )
    }
    val details = if (tab == 2) standings.map { "${it.rank}. ${it.club.squad.team.name}" to "${it.points} pts" } else
        season.fixtures.filter { it.home == 0 || it.away == 0 }.sortedBy { it.round }.map { fixture ->
            val result = season.results.firstOrNull { it.fixtureId == fixture.id }
            "J${fixture.round + 1} · ${season.clubs.first { it.id == fixture.home }.squad.team.name} / ${season.clubs.first { it.id == fixture.away }.squad.team.name}" to (result?.let { "${it.homeGoals}–${it.awayGoals}" } ?: "Pendiente")
        }
    val snackbar = remember { SnackbarHostState() }
    val error = controller.error
    val canRetry = !controller.busy && !controller.externalBusy
    LaunchedEffect(error, canRetry) {
        if (error != null && canRetry &&
            snackbar.showSnackbar(error, actionLabel = "Reintentar", duration = SnackbarDuration.Indefinite) == SnackbarResult.ActionPerformed
        ) controller.retry()
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        KopaCareerScreen(
            overview = KopaCareerOverview(
                username = cloud.trainerName,
                clubName = season.userClub.squad.team.name,
                leagueName = season.leagueName ?: "Liga KOPA",
                primary = if (season.leagueId == null) 0xFFBF0D14.toInt() else clubPalette?.primary ?: season.userClub.color,
                secondary = if (season.leagueId == null) 0xFFBF0D14.toInt() else clubPalette?.secondary ?: season.userClub.secondaryColor,
                rivalPrimary = if (season.finished || season.leagueId == null) 0xFF9BA9FF.toInt() else rivalPalette?.primary ?: requireNotNull(rivalClub).color,
                rivalSecondary = if (season.finished || season.leagueId == null) 0xFF9BA9FF.toInt() else rivalPalette?.secondary ?: requireNotNull(rivalClub).secondaryColor,
                rivalName = if (season.finished) "" else season.rival.team.name,
                rank = standing.rank,
                points = standing.points,
                totalRounds = season.totalRounds,
                seasonLabel = season.seasonLabel,
                seasonNumber = season.seasonNumber,
                seasonLimit = CareerRules.maxSeasons,
                canAdvanceSeason = controller.book.canAdvanceSeason,
                marketAvailable = controller.legacyMarketAvailable,
                hasSeasonHistory = history.size > 1,
                squadProgress = "${season.prepared.team.players.size}/${MarketRules.maxRosterPlayers}",
                objectiveProgress = "${objectives.sumOf { it.completed }}/${objectives.sumOf { it.milestones.size }}",
                cupRound = season.next?.let { fixture ->
                    when {
                        fixture.cupStage == 0 -> when (fixture.cupLeg) {
                            1 -> "R1 · Ida"
                            2 -> "R1 · Vuelta"
                            else -> "R1"
                        }
                        fixture.cupStage != null || fixture.kopaStage != null -> season.nextRoundLabel
                        else -> null
                    }
                },
                round = (season.round + 1).coerceAtMost(season.totalRounds),
                home = season.next?.home == 0,
                finished = season.finished,
                enabled = !controller.busy && !controller.externalBusy,
                seasonTrophies = seasonTrophies
            ),
            titleFont = title,
            selectedTab = tab,
            detailRows = details,
            onProfile = profile,
            onSettings = tools,
            onExit = back,
            onPlay = {
                when {
                    controller.legacyMarketAvailable -> controller.openMarket(trade)
                    controller.book.canAdvanceSeason -> controller.advanceSeason()
                    else -> controller.prepareCareer()
                }
            },
            onReviewSquad = onReviewSquad.takeIf { season.next != null && season.active == null },
            onSeasonHistory = { showHistory = true },
            onSquad = squad,
            onAchievements = achievements,
            onTab = { index ->
                when (index) {
                    0 -> tab = index
                    3 -> calendar()
                    2 -> rank()
                    1 -> controller.prepareCareer()
                    else -> trade()
                }
            }
        )
        if (showHistory) {
            KopaSeasonHistorySheet(
                "Temporadas", history, season.id, title, canRetry,
                onDismiss = { showHistory = false },
                onOpen = { entry -> showHistory = false; controller.selectSeason(entry.id) }
            )
        }
        val dockHeight = careerNavigationGeometry(maxWidth, maxHeight).reservedHeight
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeContentPadding().padding(bottom = dockHeight))
    }
}
