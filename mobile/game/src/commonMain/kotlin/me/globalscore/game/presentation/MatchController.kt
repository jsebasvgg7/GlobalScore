package me.globalscore.game.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlin.time.Duration.Companion.milliseconds
import me.globalscore.game.data.PrototypeTeams
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.domain.*
import me.globalscore.game.career.*

enum class GamePage { HOME, LEAGUE, MATCH }

class MatchController : ViewModel {
    constructor() : super()
    internal constructor(scope: CoroutineScope) : super(scope)


    var preparation by mutableStateOf(PrototypeTeams.home()); private set
    var match by mutableStateOf<MatchState?>(null); private set
    var paused by mutableStateOf(false); private set
    var resumeAfterSave by mutableStateOf(false); private set
    var panelSlot by mutableStateOf<Int?>(null); private set
    internal var defaultMatchSpeed = 1
    var speed by mutableStateOf(1); private set
    var page by mutableStateOf(GamePage.HOME); private set
    var book by mutableStateOf(CareerBook()); private set
    var ready by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var notice by mutableStateOf<String?>(null); private set
    var isCareerMatch by mutableStateOf(false); private set
    val season: Season? get() = book.selected
    val opponent: Squad get() = if (isCareerMatch && season?.finished == false) requireNotNull(season).rival else PrototypeTeams.away()
    private var clock: Job? = null
    private var nextMinuteAt: TimeMark? = null
    private var savingMatchCheckpoint = false
    internal var foreground = false; private set
    private var store: CareerStore? = null
    private var pending: Pair<CareerBook, () -> Unit>? = null
    var externalBusy by mutableStateOf(false)
    var onSaved: (CareerBook) -> Unit = {}
    var settingsOpen by mutableStateOf(false); private set
    private val storageAvailable get() = foreground && ready && !busy && pending == null
    val scopeAvailable get() = storageAvailable && page == GamePage.HOME
    internal val cloudOperationsAvailable get() = storageAvailable && (page == GamePage.HOME || settingsOpen)
    private val blocked get() = !ready || busy || pending != null || externalBusy
    val canChangeSpeed get() = !blocked || savingMatchCheckpoint

    suspend fun switchStorage(storage: CareerStore) {
        clock?.cancel()
        settingsOpen = false
        ready = false
        book = CareerBook()
        match = null
        isCareerMatch = false
        page = GamePage.HOME
        panelSlot = null
        paused = true
        store = storage
        try {
            val loaded = storage.load()
            book = loaded.book
            notice = if (loaded.recovered) "Se recuperó la copia anterior." else null
            error = null
            ready = true
        } catch (failure: Exception) {
            error = "No se pudo abrir el guardado de esta cuenta. Reintenta sin sobrescribirlo."
            throw failure
        }
    }

    suspend fun installCloudBook(next: CareerBook) {
        require(page == GamePage.HOME || settingsOpen)
        val keepMatch = settingsOpen && next.selected == season
        requireNotNull(store).save(next)
        book = next
        if (keepMatch) return
        if (page == GamePage.MATCH) page = if (next.selected == null) GamePage.HOME else GamePage.LEAGUE
        match = null
        isCareerMatch = false
        panelSlot = null
        paused = true
    }

    fun initialize(storage: CareerStore) {
        if (store != null) return
        store = storage
        load()
    }
    private fun load() {
        busy = true
        viewModelScope.launch {
            try {
                val loaded = requireNotNull(store).load()
                book = loaded.book
                ready = true
                error = null
                notice = if (loaded.recovered) "Se recuperó la copia anterior. Puede faltar el último avance." else null
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { error = "No se pudo abrir el guardado. Se conserva sin sobrescribir; reintenta." }
            finally { busy = false }
        }
    }
    fun retry() {
        if (busy) return
        val failed = pending
        if (failed != null) save(failed.first, apply = failed.second) else if (!ready) load()
    }
    private fun save(next: CareerBook, matchCheckpoint: Boolean = false, apply: () -> Unit) {
        savingMatchCheckpoint = matchCheckpoint
        if (!matchCheckpoint) clock?.cancel()
        busy = true
        pending = next to apply
        viewModelScope.launch {
            try {
                requireNotNull(store).save(next)
                book = next
                pending = null
                error = null
                busy = false
                savingMatchCheckpoint = false
                onSaved(next)
                apply()
                if (resumeAfterSave && !blocked) {
                    resumeAfterSave = false
                    if (foreground && page == GamePage.MATCH && match?.finished == false) paused = false
                }
                schedule()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                resumeAfterSave = false
                nextMinuteAt = null
                if (matchCheckpoint) {
                    savingMatchCheckpoint = false
                    clock?.cancel()
                    if (match?.finished == false) paused = true
                }
                error = "No se pudo guardar. El avance queda pendiente; pulsa Reintentar."
            }
            finally { if (pending == null || pending?.first === next) busy = false }
        }
    }
    private fun saveMatchProgress() {
        val state = match ?: return
        val current = season ?: return
        if (!isCareerMatch || blocked || state === current.active) return
        val next = CareerRules.recordMatchState(current, state)
        val checkpoint = !paused && !state.finished
        save(book.update(next), matchCheckpoint = checkpoint) {
            if (paused || match?.finished == true) saveMatchProgress()
        }
    }
    private fun update(prepared: Squad = preparation, active: MatchState? = match, after: () -> Unit = {}) {
        if (isCareerMatch) {
            val current = requireNotNull(season)
            val next = if (active == null) current.copy(prepared = prepared, active = null, revision = current.revision + 1)
                else CareerRules.recordMatchState(current, active)
            save(book.update(next)) {
                preparation = next.prepared
                match = next.active
                after()
            }
        } else {
            preparation = prepared
            match = active
            after()
            schedule()
        }
    }
    fun createCareer(name: String, color: Int) {
        if (blocked || name.trim().length !in 2..24) return
        var seed = Random.nextInt()
        while (book.seasons.any { it.id == "season-$seed" }) seed = Random.nextInt()
        val newSeason = CareerRules.create(name, color, seed)
        save(book.copy(seasons = book.seasons + newSeason, selectedId = newSeason.id)) { page = GamePage.LEAGUE }
    }
    fun createCareer(catalog: KopaCatalog, teamId: String): Boolean {
        if (blocked || catalog.teams.none { it.id == teamId }) return false
        var seed = Random.nextInt()
        while (book.seasons.any { it.id == "season-$seed" }) seed = Random.nextInt()
        val season = CareerRules.create(catalog, teamId, seed)
        save(book.copy(seasons = book.seasons + season, selectedId = season.id)) { page = GamePage.LEAGUE }
        return true
    }
    fun selectSeason(id: String) = selectSeason(id) {}

    internal fun openCareerFromHome(id: String, onOpened: () -> Unit) = selectSeason(id) {
        if (season?.active != null) prepareCareer()
        onOpened()
    }

    private fun selectSeason(id: String, onSelected: () -> Unit) {
        if (blocked) return
        val saved = book.seasons.firstOrNull { it.id == id } ?: return
        val select = {
            clock?.cancel()
            nextMinuteAt = null
            preparation = saved.prepared
            match = null
            isCareerMatch = false
            panelSlot = null
            paused = true
            page = GamePage.LEAGUE
            onSelected()
        }
        if (book.selectedId == id) select() else save(book.copy(selectedId = id), apply = select)
    }
    internal fun openSettings() {
        if (blocked || settingsOpen) return
        settingsOpen = true
        if (page == GamePage.MATCH) pause()
    }

    internal fun closeSettings() {
        settingsOpen = false
        resumeAutomaticPlayback()
    }

    fun home() {
        if (blocked) return
        pause()
        page = GamePage.HOME
    }
    fun friendly() {
        if (blocked) return
        clock?.cancel()
        isCareerMatch = false
        preparation = PrototypeTeams.home()
        match = null
        panelSlot = null
        paused = false
        speed = defaultMatchSpeed
        page = GamePage.MATCH
    }
    fun club() {
        if (blocked || match != null) return
        panelSlot = null
        isCareerMatch = false
        page = GamePage.LEAGUE
    }
    fun prepareCareer() = prepareCareer {}

    fun prepareCareer(onPrepared: () -> Unit) {
        if (blocked) return
        val current = season ?: return
        if (current.active == null) {
            val resume = { prepareCareer(onPrepared) }
            if (openFirstSummerBeforeMatch(current, resume) || openWinterBeforeMatch(current, resume)) return
        }
        isCareerMatch = true
        preparation = current.prepared
        match = current.active
        panelSlot = null
        paused = current.active != null
        speed = defaultMatchSpeed
        page = GamePage.MATCH
        resumeAutomaticPlayback()
        onPrepared()
    }
    fun formation(value: Formation) {
        if (blocked || match?.finished == true) return
        val state = match
        update(preparation.copy(formation = value), state?.copy(home = state.home.copy(formation = value)))
    }
    fun tactic(value: Tactic) {
        if (blocked || match?.finished == true) return
        val state = match
        update(preparation.copy(tactic = value), state?.copy(home = state.home.copy(tactic = value)))
    }
    fun start(quick: Boolean) = start(quick, quickPlayback = false)

    fun startSimulation() = start(quick = true, quickPlayback = true)

    private fun start(quick: Boolean, quickPlayback: Boolean) {
        if (blocked || match != null || (isCareerMatch && season?.next == null)) return
        if (isCareerMatch && openWinterBeforeMatch(requireNotNull(season)) { start(quick, quickPlayback) }) return
        paused = false
        if (isCareerMatch) {
            val started = CareerRules.startMatch(requireNotNull(season), quick, quickPlayback)
            save(book.update(started)) { match = started.active }
        } else {
            val state = MatchState(preparation, opponent, Random.nextInt())
            update(active = if (quick) MatchEngine.finish(state) else state)
        }
    }
    fun pause() {
        resumeAfterSave = false
        if (match?.finished == false || match?.let { hasPendingPenalties(it) } == true) {
            paused = true
            nextMinuteAt = null
            clock?.cancel()
            saveMatchProgress()
        }
    }
    fun toggleInterventions() {
        if (!foreground || !ready || externalBusy || error != null || match?.finished != false) return
        if (!paused) pause()
        else if (busy && pending != null) resumeAfterSave = true
        else togglePause()
    }
    fun setForeground(value: Boolean) {
        foreground = value
        if (!value) {
            resumeAfterSave = false
            paused = true
            nextMinuteAt = null
            clock?.cancel()
            saveMatchProgress()
        } else resumeAutomaticPlayback()
    }
    fun togglePause() {
        if (blocked) return
        if (paused) { paused = false; schedule() } else pause()
    }
    fun changeSpeed() {
        if (!canChangeSpeed) return
        speed = if (speed == 1) 2 else 1
        nextMinuteAt = null
        schedule()
    }
    fun openSlot(slot: Int) {
        if (blocked || match?.finished == true) return
        nextMinuteAt = null
        clock?.cancel()
        panelSlot = slot
    }
    fun closePanel() { if (!blocked) { panelSlot = null; schedule() } }
    fun replace(incoming: Int) {
        if (blocked) return
        val slot = panelSlot ?: return
        val state = match
        if (state == null) update(preparation.replace(slot, incoming, false), null) { panelSlot = null }
        else update(active = MatchEngine.substitute(state, slot, incoming)) { panelSlot = null }
    }
    fun swapPreparation(first: Int, second: Int): Boolean {
        if (blocked || page != GamePage.MATCH || match != null) return false
        val next = try { preparation.exchange(first, second) }
        catch (_: IllegalArgumentException) { return false }
        update(next, null) { panelSlot = null }
        return true
    }
    fun swapStarters(first: Int, second: Int): Boolean {
        if (blocked || !paused) return false
        val current = match ?: return false
        val next = try { MatchEngine.exchangeStarters(current, first, second) }
        catch (_: IllegalArgumentException) { return false }
        update(active = next)
        return true
    }

    val legacyMarketAvailable: Boolean get() = season?.let {
        book.canAdvanceSeason && book.markets[it.careerId]?.openSeason == it.seasonNumber
    } == true

    val marketAvailable: Boolean get() {
        val current = season ?: return false
        return legacyMarketAvailable || TradeCalendar.saleWindow(book, current) != null
    }

    private fun openFirstSummerBeforeMatch(current: Season, onOpened: () -> Unit): Boolean {
        if (current.userClub.teamId == null || current.round != 0 || !book.isLatestSeason(current) ||
            book.markets[current.careerId]?.windowStart != null
        ) return false
        openDatedMarket(TradeCalendar.windows(current).first().start, onOpened)
        return true
    }

    private fun openWinterBeforeMatch(current: Season, onOpened: () -> Unit): Boolean {
        if (current.userClub.teamId == null) return false
        val date = TradeCalendar.checkpoint(book, current) ?: return false
        openDatedMarket(date, onOpened)
        return true
    }

    internal fun openMarket(onOpened: () -> Unit = {}) {
        if (blocked || !marketAvailable) return
        if (legacyMarketAvailable) onOpened()
        else openDatedMarket(TradeCalendar.date(book, requireNotNull(season)), onOpened)
    }

    internal fun retryMarketOpening() {
        if (pending != null) retry() else openMarket()
    }

    private fun openDatedMarket(date: CareerDate, onOpened: () -> Unit) {
        val catalog = kopaCatalog ?: run {
            error = "El catálogo todavía no está disponible. Vuelve a intentar."
            return
        }
        val current = requireNotNull(season)
        val market = book.markets[current.careerId]
        if (market?.offersGenerated == true && market.rivalsProcessed && market.windowStart == TradeCalendar.window(current, date)?.start) {
            onOpened()
            return
        }
        val snapshot = book
        busy = true
        viewModelScope.launch {
            try {
                val next = withContext(Dispatchers.Default) { TradeCalendar.open(snapshot, catalog, date) }
                save(next, apply = onOpened)
            } catch (cancelled: CancellationException) {
                busy = false
                throw cancelled
            } catch (_: Exception) {
                busy = false
                error = "No se pudo abrir Trade. El guardado se conserva."
            }
        }
    }

    internal fun offerForPlayer(playerId: Int) {
        if (blocked || !marketAvailable) return
        val next = CareerMarket.offer(book, playerId) ?: return
        save(next) { preparation = requireNotNull(next.selected).prepared }
    }

    internal fun decideIncomingOffer(offer: CareerIncomingOffer, accept: Boolean) {
        if (blocked || !marketAvailable) return
        val next = CareerMarket.decideIncoming(book, offer, accept) ?: return
        save(next) { preparation = requireNotNull(next.selected).prepared }
    }

    internal fun searchSaleOffers() {
        val current = season ?: return
        if (blocked || TradeCalendar.saleWindow(book, current) == null) return
        openMarket()
    }

    internal fun sellPlayer(offer: CareerIncomingOffer, onSold: () -> Unit): Boolean {
        if (blocked) return false
        val next = CareerMarket.sellPlayer(book, offer) ?: return false
        save(next) {
            preparation = requireNotNull(next.selected).prepared
            onSold()
        }
        return true
    }

    fun advanceSeason(onAdvanced: () -> Unit = {}) {
        if (blocked || !book.canAdvanceSeason) return
        val catalog = kopaCatalog
        val current = season ?: return
        if (current.userClub.teamId != null && catalog == null) {
            error = "El catálogo todavía no está disponible. Vuelve a intentar."
            return
        }
        val snapshot = book
        busy = true
        viewModelScope.launch {
            val next = try {
                withContext(Dispatchers.Default) {
                    if (current.userClub.teamId != null && catalog != null) TradeCalendar.nextSeason(snapshot, catalog)
                    else CareerRules.nextSeason(snapshot, catalog)
                }
            } catch (cancelled: CancellationException) {
                busy = false
                throw cancelled
            } catch (_: Exception) {
                busy = false
                error = "No se pudo preparar la siguiente temporada."
                return@launch
            }
            save(next) {
                preparation = requireNotNull(next.selected).prepared
                match = null
                isCareerMatch = false
                panelSlot = null
                page = GamePage.LEAGUE
                onAdvanced()
            }
        }
    }

    var kopaCatalog by mutableStateOf<KopaCatalog?>(null)

    fun confirmRound() {
        if (blocked) return
        val current = season ?: return
        val result = match ?: return
        if (!result.finished || !isCareerMatch || hasPendingPenalties(result)) return
        finishCareerOperation(current) { CareerRules.completeRound(current, current.round, result) }
    }

    private fun finishCareerOperation(current: Season, resolve: () -> Season) {
        val catalog = kopaCatalog
        val region = current.leagueId
        val market = book.markets[current.careerId]
        busy = true
        viewModelScope.launch {
            val completed = try {
                withContext(Dispatchers.Default) {
                    val advanced = resolve()
                    if (advanced.leagueFinished && !current.leagueFinished && advanced.seasonNumber < CareerRules.maxSeasons &&
                        catalog != null && region != null) {
                        advanced.copy(nextKopaClubs = CareerRules.qualifyForKopa(advanced, catalog, market))
                    } else advanced
                }
            } catch (cancelled: CancellationException) {
                busy = false
                throw cancelled
            } catch (_: Exception) {
                busy = false
                error = "No se pudo completar la competición. Vuelve a intentar."
                return@launch
            }
            save(book.update(completed)) {
                match = null
                preparation = completed.prepared
                panelSlot = null
                isCareerMatch = false
                page = GamePage.LEAGUE
            }
        }
    }
    fun reset() { if (!blocked) friendly() }

    private fun hasPendingPenalties(state: MatchState): Boolean =
        season?.penaltyShootout(state)?.let { state.penaltyKicksPlayed < it.kicks.size } == true

    private fun resumeAutomaticPlayback() {
        val state = match ?: return
        if (!foreground || settingsOpen || page != GamePage.MATCH) return
        if (!(if (state.finished) hasPendingPenalties(state) else state.quickPlayback)) return
        paused = false
        schedule()
    }

    private fun schedule() {
        clock?.cancel()
        clock = null
        val state = match
        if (!foreground || settingsOpen || (blocked && !savingMatchCheckpoint) || page != GamePage.MATCH || state == null || paused || panelSlot != null) {
            nextMinuteAt = null
            return
        }
        if (state.finished) {
            nextMinuteAt = null
            if (!blocked && hasPendingPenalties(state)) {
                clock = viewModelScope.launch {
                    delay(700)
                    clock = null
                    update(active = state.copy(penaltyKicksPlayed = state.penaltyKicksPlayed + 1))
                }
            }
            return
        }
        val duration = (if (state.quickPlayback) 12_000L else 30_000L) / speed
        fun minuteInterval(minute: Int) = ((minute + 1) * duration / 90 - minute * duration / 90).milliseconds

        val deadline = nextMinuteAt ?: (TimeSource.Monotonic.markNow() + minuteInterval(state.elapsedMinute))
        clock = viewModelScope.launch {
            delay((-deadline.elapsedNow()).coerceAtLeast(1.milliseconds))
            clock = null
            val minute = MatchEngine.advanceMinute(state)
            val next = if (isCareerMatch && minute.finished && !minute.quickPlayback) {
                val shootout = minute.copy(directedShootout = true)
                if (season?.penaltyShootout(shootout) != null) shootout else minute
            } else minute
            nextMinuteAt = deadline + minuteInterval(next.elapsedMinute)
            match = next
            val halftime = isCareerMatch && !next.quickPlayback && next.isHalftime
            if (halftime) paused = true
            if (isCareerMatch && (halftime || next.finished || next.elapsedMinute - (season?.active?.elapsedMinute ?: 0) >= 30)) {
                saveMatchProgress()
            }
            schedule()
        }
    }
}
