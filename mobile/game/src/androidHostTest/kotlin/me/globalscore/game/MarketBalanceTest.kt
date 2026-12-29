package me.globalscore.game

import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.*
import me.globalscore.game.career.*
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.domain.Formation
import me.globalscore.game.domain.GoalCredit
import me.globalscore.game.domain.Position
import me.globalscore.game.presentation.GamePage
import me.globalscore.game.presentation.MatchController

class MarketBalanceTest {
    private val catalog by lazy {
        val directory = generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { File(it, "mobile/game/src/commonMain/composeResources/files/kopa") }
            .first { File(it, "leagues.json").isFile }
        KopaCatalog.decode(
            File(directory, "leagues.json").readText(), File(directory, "teams.json").readText(),
            listOf("spain", "anglo", "germa", "calcio", "jogo").map { File(directory, "players/$it.json").readText() }
        )
    }

    @Test fun openingWinterResumesTheRequestedMatchPreparation() = runBlocking {
        val season = CareerRules.create(catalog, "spain_real_madrid", 417).copy(cup = null)
        val (summer, winter) = TradeCalendar.windows(season)
        val winterRound = season.fixtures.first { fixture ->
            fixture.involvesUser && CareerCalendar.order(CareerCalendar.date(season, fixture)) >= CareerCalendar.order(winter.start)
        }.round
        val beforeWinter = season.copy(round = winterRound,
            results = season.fixtures.filter { it.round < winterRound }.map { Result(it.id, 0, 0) })
        var saved = TradeCalendar.open(CareerBook(listOf(season), season.id), catalog, summer.start).update(beforeWinter)
        val storage = object : CareerStore {
            override suspend fun load() = LoadedCareer(saved)
            override suspend fun save(book: CareerBook) { saved = book }
        }
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val controller = MatchController(scope)
            controller.kopaCatalog = catalog
            controller.initialize(storage)
            withTimeout(5000) { while (!controller.ready || controller.busy) delay(1) }
            var callbacks = 0
            controller.prepareCareer { callbacks++ }
            withTimeout(5000) { while (controller.busy || callbacks == 0) delay(1) }
            assertEquals(GamePage.MATCH, controller.page)
            assertEquals(1, callbacks)
            assertEquals(winter.start, saved.markets.getValue(season.careerId).windowStart)
            assertEquals(beforeWinter.next, controller.season?.next)
        } finally {
            scope.cancel()
        }
    }

    @Test fun requestedSaleToAnotherLeagueCreditsTheClubAndFreesOneSlotExactlyOnce() {
        val original = CareerRules.create(catalog, "spain_real_madrid", 417)
        val summer = TradeCalendar.windows(original).first().start
        val opened = TradeCalendar.open(CareerBook(listOf(original), original.id), catalog, summer)
        val market = opened.markets.getValue(original.careerId)
        val seller = requireNotNull(original.userClub.teamId)
        val leagueByClub = catalog.teams.associate { it.id to it.leagueId }
        val (player, quotes) = original.prepared.team.players.asSequence()
            .map { it to CareerMarket.saleOffers(opened, it.id) }
            .first { (_, offers) -> offers.size == 3 && offers.any { leagueByClub[it.buyerId] != original.leagueId } }
        assertEquals(3, quotes.map { it.buyerId }.distinct().size)
        assertTrue(quotes.all { it.price == market.world.players.getValue(player.id).price })
        assertEquals(quotes, CareerMarket.saleOffers(CareerCodec.decode(CareerCodec.encode(opened)), player.id))
        val chosen = quotes.first { leagueByClub[it.buyerId] != original.leagueId }
        val sold = assertNotNull(CareerMarket.sellPlayer(opened, chosen))
        val after = sold.markets.getValue(original.careerId)
        val ready = assertNotNull(opened.selected)
        val updated = assertNotNull(sold.selected)

        assertEquals(ready.prepared.team.players.size - 1, updated.prepared.team.players.size)
        assertTrue(updated.prepared.team.players.none { it.id == player.id })
        assertTrue(updated.prepared.lineup.all { id -> updated.prepared.team.players.any { it.id == id } })
        assertEquals(chosen.buyerId, after.world.players.getValue(player.id).clubId)
        assertEquals(market.world.clubs.getValue(seller).coins + chosen.price, after.world.clubs.getValue(seller).coins)
        assertEquals(market.world.clubs.getValue(chosen.buyerId).coins - chosen.price, after.world.clubs.getValue(chosen.buyerId).coins)
        assertEquals(market.transfers.size + 1, after.transfers.size)
        assertTrue(after.transfers.last().sale)
        assertTrue(after.incomingOffers.none { it.playerId == player.id && it.status == IncomingOfferStatus.PENDING })
        val restored = CareerCodec.decode(CareerCodec.encode(sold))
        assertEquals(sold, restored)
        assertNull(CareerMarket.sellPlayer(restored, chosen))
        assertNull(CareerMarket.sellPlayer(restored, quotes.first { it != chosen }))

        val closed = opened.copy(markets = opened.markets + (original.careerId to market.copy(
            calendarDate = CareerDate(original.startYear, 9, 1)
        )))
        assertTrue(CareerMarket.saleOffers(closed, player.id).isEmpty())
        assertNull(CareerMarket.sellPlayer(closed, chosen))
        val playing = opened.update(CareerRules.startMatch(ready, quick = false))
        assertTrue(CareerMarket.saleOffers(playing, player.id).isEmpty())

        fun withWorld(world: MarketSimulation) =
            opened.copy(markets = opened.markets + (original.careerId to market.copy(world = world)))
        val buyer = market.world.clubs.getValue(chosen.buyerId)
        val noBudget = withWorld(market.world.copy(clubs = market.world.clubs + (buyer.id to buyer.copy(coins = 0))))
        assertTrue(CareerMarket.saleOffers(noBudget, player.id).none { it.buyerId == buyer.id })
        assertNull(CareerMarket.sellPlayer(noBudget, chosen))
        val buyerRosterSize = market.world.players.values.count { it.clubId == buyer.id }
        val replacements = market.world.players.values.filter { it.clubId != seller && it.clubId != buyer.id }
            .take(MarketRules.maxRosterPlayers - buyerRosterSize).associate { it.id to it.copy(clubId = buyer.id) }
        val fullBuyer = withWorld(market.world.copy(players = market.world.players + replacements))
        assertTrue(CareerMarket.saleOffers(fullBuyer, player.id).none { it.buyerId == buyer.id })
        assertNull(CareerMarket.sellPlayer(fullBuyer, chosen))

        val lineupMinimum = Formation.entries.maxOf { it.positions.count { position -> position == player.position } }
        val samePosition = market.world.players.values.filter { it.clubId == seller && it.player.position == player.position }
        val removed = samePosition.filter { it.id != player.id }.take(samePosition.size - lineupMinimum).map { it.id }.toSet()
        val withoutCoverage = withWorld(market.world.copy(players = market.world.players - removed))
        assertTrue(CareerMarket.saleOffers(withoutCoverage, player.id).isEmpty())
        assertNull(CareerMarket.sellPlayer(withoutCoverage, chosen))
    }

    @Test fun automaticOffersVaryBuyersAndPlayersBetweenWindowsWithEligibleAlternatives() {
        val season = CareerRules.create(catalog, "anglo_arsenal", 417)
        val seller = requireNotNull(season.userClub.teamId)
        val world = MarketSimulation.create(catalog, season.seasonNumber).let { initial ->
            initial.copy(clubs = initial.clubs.mapValues { (_, club) -> club.copy(rating = 90, prestige = 5, coins = 15) })
        }
        val (summer, winter) = TradeCalendar.windows(season)
        val initial = CareerMarket(world)
        val first = initial.generateOffers(seller, summer.start, season.seed)
        val next = first.copy(offersGenerated = false).generateOffers(seller, winter.start, season.seed)
        val summerOffers = first.incomingOffers
        val winterOffers = next.incomingOffers.filter { it.window == winter.start }
        assertEquals(first, initial.generateOffers(seller, summer.start, season.seed))
        assertEquals(next, next.generateOffers(seller, winter.start, season.seed))
        assertEquals(3, summerOffers.map { it.buyerId }.toSet().size)
        assertEquals(3, winterOffers.map { it.buyerId }.toSet().size)
        assertTrue(summerOffers.map { it.buyerId }.intersect(winterOffers.map { it.buyerId }.toSet()).isEmpty())
        assertTrue(summerOffers.map { it.playerId }.intersect(winterOffers.map { it.playerId }.toSet()).isEmpty())
        assertTrue(next.incomingOffers.all { offer ->
            val target = world.players.getValue(offer.playerId)
            offer.price == target.price && world.blocks(world.clubs.getValue(offer.buyerId), target).isEmpty()
        })
    }

    @Test fun incomingOffersPersistAndAcceptedSaleIsAppliedOnce() {
        val club = "spain_real_madrid"
        val season = CareerRules.create(catalog, club, 417)
        val (summer, winter) = TradeCalendar.windows(season)
        val book = CareerBook(listOf(season), season.id)
        val opened = TradeCalendar.open(book, catalog, summer.start)
        val market = opened.markets.getValue(season.careerId)
        assertTrue(market.incomingOffers.size in 1..3)
        val offer = market.incomingOffers.first()
        assertEquals(opened, TradeCalendar.open(opened, catalog, summer.start))
        val restored = CareerCodec.decode(CareerCodec.encode(opened))
        val sold = assertNotNull(CareerMarket.decideIncoming(restored, offer, accept = true))
        val soldMarket = sold.markets.getValue(season.careerId)
        assertEquals(IncomingOfferStatus.ACCEPTED, soldMarket.incomingOffers.first().status)
        assertEquals(offer.buyerId, soldMarket.world.players.getValue(offer.playerId).clubId)
        assertEquals(market.world.clubs.getValue(club).coins + offer.price, soldMarket.world.clubs.getValue(club).coins)
        assertEquals(market.world.clubs.getValue(offer.buyerId).coins - offer.price, soldMarket.world.clubs.getValue(offer.buyerId).coins)
        assertTrue(assertNotNull(sold.selected).prepared.team.players.none { it.id == offer.playerId })
        val target = market.world.players.getValue(offer.playerId).player
        val transfer = soldMarket.transfers.single()
        assertTrue(transfer.sale)
        assertEquals(target.rating, offer.rating)
        assertEquals(target.rating, transfer.rating)
        assertEquals(target.position, transfer.position)
        val olderMarket = soldMarket.copy(
            transfers = listOf(transfer.copy(rating = null, position = null)),
            incomingOffers = soldMarket.incomingOffers.map { it.copy(rating = null) }
        )
        val olderBook = sold.copy(markets = sold.markets + (season.careerId to olderMarket))
        val olderJson = CareerCodec.encode(olderBook).replace(",\"rating\":null", "").replace(",\"position\":null", "")
        assertEquals(olderBook, CareerCodec.decode(olderJson))
        assertNull(CareerMarket.decideIncoming(sold, offer, accept = true))
        assertEquals(sold, CareerCodec.decode(CareerCodec.encode(sold)))
        val reopened = TradeCalendar.open(sold, catalog, winter.start).markets.getValue(season.careerId)
        assertEquals(soldMarket.transfers, reopened.transfers)
        assertEquals(IncomingOfferStatus.ACCEPTED, reopened.incomingOffers.first().status)
    }

    @Test fun rejectingOrExpiringAnOfferPreservesTheRosterAndBalance() {
        val season = CareerRules.create(catalog, "spain_real_madrid", 418)
        val (summer, winter) = TradeCalendar.windows(season)
        val opened = TradeCalendar.open(CareerBook(listOf(season), season.id), catalog, summer.start)
        val market = opened.markets.getValue(season.careerId)
        val offer = market.incomingOffers.first()
        val rejected = assertNotNull(CareerMarket.decideIncoming(opened, offer, accept = false))
        val rejectedMarket = rejected.markets.getValue(season.careerId)
        assertEquals(IncomingOfferStatus.REJECTED, rejectedMarket.incomingOffers.first().status)
        assertEquals(market.world, rejectedMarket.world)
        assertEquals(rejected, CareerCodec.decode(CareerCodec.encode(rejected)))
        val buyer = market.world.clubs.getValue(offer.buyerId)
        val noFunds = market.copy(world = market.world.copy(
            clubs = market.world.clubs + (buyer.id to buyer.copy(coins = 0))
        ))
        val invalidated = opened.copy(markets = opened.markets + (season.careerId to noFunds))
        val attempted = assertNotNull(CareerMarket.decideIncoming(invalidated, offer, accept = true))
        assertEquals(noFunds.world, attempted.markets.getValue(season.careerId).world)
        assertEquals(IncomingOfferStatus.EXPIRED, attempted.markets.getValue(season.careerId).incomingOffers.first().status)
        val afterSummer = opened.copy(markets = opened.markets + (season.careerId to
            market.copy(calendarDate = CareerDate(season.startYear, 9, 1))))
        assertNull(CareerMarket.decideIncoming(afterSummer, offer, accept = true))
        val reopened = TradeCalendar.open(afterSummer, catalog, winter.start).markets.getValue(season.careerId)
        assertEquals(IncomingOfferStatus.EXPIRED, reopened.incomingOffers.first().status)
        assertTrue(reopened.transfers.isEmpty())
    }

    @Test fun pricesDependOnAgeAndCurrentRating() {
        val date = CareerDate(2026, 8, 1)
        val player = catalog.players.first().player().copy(currentRating = 79, projection = 99)
        assertEquals(4, MarketRules.playerStars(player.copy(birthDate = "2003-08-01"), date))
        assertEquals(4, MarketRules.playerStars(player.copy(birthDate = "1998-08-01"), date))
        assertEquals(3, MarketRules.playerStars(player.copy(birthDate = "1997-08-01"), date))
        assertEquals(3, MarketRules.playerStars(player.copy(birthDate = null), date))
        assertEquals(4, MarketRules.playerStars(player.copy(currentRating = 83, birthDate = "1989-08-01"), date))
        assertEquals(4, MarketRules.requirement(5, 90).prestige)
        val elite = MarketRules.requirement(5, 91)
        assertEquals(5, elite.prestige)
        assertEquals(75, elite.chance(91))
        assertEquals(90, elite.chance(100))
        assertEquals(8, MarketRules.seasonIncome(4, kopa = false, league = true, cup = true))
        assertEquals(14, MarketRules.seasonIncome(5, kopa = true, league = true, cup = true))
    }

    @Test fun leagueBonusAndTrophyAgreeWithTwoLeadersOrAUniqueChampion() {
        val initial = CareerRules.create(catalog, "spain_real_madrid", 417)
        val contenders = setOf(0, 1)
        val decisive = initial.fixtures.first { setOf(it.home, it.away) == contenders }
        val startingClubs = MarketSimulation.create(catalog, 1).clubs

        for (championId in listOf(null, 0, 1)) {
            val results = initial.fixtures.map { fixture ->
                val winner = when {
                    fixture == decisive -> championId
                    fixture.home in contenders && fixture.away !in contenders -> fixture.home
                    fixture.away in contenders && fixture.home !in contenders -> fixture.away
                    else -> null
                }
                Result(fixture.id, if (winner == fixture.home) 1 else 0, if (winner == fixture.away) 1 else 0)
            }
            val completed = initial.copy(cup = null, round = initial.totalRounds, results = results)
            val book = CareerBook(listOf(completed), completed.id)
            val expectedLeaders = championId?.let { setOf(it) } ?: contenders
            assertEquals(expectedLeaders, CareerRules.standings(completed).filter { it.rank == 1 }.map { it.club.id }.toSet())
            assertEquals(championId, CareerRules.leagueChampion(completed)?.id)
            assertEquals(championId == 0, CareerAchievements.isLeagueChampion(completed))

            val opened = CareerMarket.open(book, catalog)
            val paidClubs = opened.markets.getValue(completed.careerId).world.clubs
            val championTeamId = completed.clubs.firstOrNull { it.id == championId }?.teamId
            startingClubs.forEach { (id, club) ->
                val bonus = if (id == championTeamId) 3 else 0
                assertEquals(club.coins + club.prestige + bonus, paidClubs.getValue(id).coins, id)
            }

            val restored = CareerCodec.decode(CareerCodec.encode(opened))
            assertEquals(opened, CareerMarket.open(restored, catalog))
        }
    }

    @Test fun lastBenchSlotCanBeFilledAndSellingReopensTrade() {
        val initial = MarketSimulation.create(catalog, 1)
        val buyer = initial.clubs.getValue("spain_real_madrid")
        val roster = initial.players.values.filter { it.clubId == buyer.id }
        val firstNewId = initial.players.keys.max() + 1
        val extras = (0 until MarketRules.maxRosterPlayers - 1 - roster.size).associate { index ->
            val id = firstNewId + index
            id to roster.first().copy(player = roster.first().player.copy(id = id, number = 90 + index))
        }
        val market = initial.copy(players = initial.players + extras)
        assertEquals(17, market.players.values.count { it.clubId == buyer.id })
        val candidates = market.players.values.filter { market.blocks(buyer, it).isEmpty() && it.price <= 3 }
        val target = candidates.first()
        val other = candidates.first { it.clubId != target.clubId }
        val roll = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(until: Int): Int = 0
        }
        val (full, success) = assertNotNull(market.buy(MarketOffer(buyer.id, target.id), roll))
        assertTrue(success)
        assertEquals(18, full.players.values.count { it.clubId == buyer.id })
        assertTrue(MarketBlock.ROSTER_FULL in full.blocks(full.clubs.getValue(buyer.id), other))
        assertNull(full.buy(MarketOffer(buyer.id, other.id), roll))
        val sale = assertNotNull(full.incoming(buyer.id))
        val afterSale = assertNotNull(full.decideSale(buyer.id, sale, accept = true))
        assertEquals(17, afterSale.players.values.count { it.clubId == buyer.id })
        assertTrue(afterSale.blocks(afterSale.clubs.getValue(buyer.id), other).isEmpty())
    }

    @Test fun confirmedOffersUpdateBothClubsAndFailedAttemptsBlockOnlyTheBuyer() {
        val market = MarketSimulation.create(catalog, 1)
        val seller = market.clubs.values.first { market.incoming(it.id) != null }
        val offer = assertNotNull(market.incoming(seller.id))
        val target = market.players.getValue(offer.playerId)
        val buyer = market.clubs.getValue(offer.buyerId)
        val failedRoll = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(until: Int): Int = until - 1
        }
        val (failed, success) = assertNotNull(market.buy(offer, failedRoll))
        assertFalse(success)
        assertEquals(buyer.coins, failed.clubs.getValue(buyer.id).coins)
        assertNull(failed.buy(offer, Random(1)))
        val rejected = assertNotNull(market.decideSale(seller.id, offer, false))
        assertEquals(seller.id, rejected.players.getValue(target.id).clubId)
        assertNull(rejected.decideSale(seller.id, offer, true))
        val sold = assertNotNull(market.decideSale(seller.id, offer, true))
        assertEquals(buyer.id, sold.players.getValue(target.id).clubId)
        assertEquals(buyer.coins - target.price, sold.clubs.getValue(buyer.id).coins)
        assertEquals(seller.coins + target.price, sold.clubs.getValue(seller.id).coins)
        assertEquals(market.players.size, sold.players.size)
        val successRoll = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(until: Int): Int = 0
        }
        val (bought, completed) = assertNotNull(market.buy(offer, successRoll))
        assertTrue(completed)
        assertEquals(sold.players, bought.players)
    }

    @Test fun careerMarketRoundTripsAndMovesPlayersInLeagueAndKopa() {
        val owner = "spain_real_madrid"
        var season = CareerRules.create(catalog, owner, 417)
        val external = catalog.teams.filter { it.leagueId != season.leagueId }.take(19).mapIndexed { index, team ->
            Club(14 + index, team.primary, catalog.squad(team.id, 0), team.id, team.secondary)
        }
        val qualifiers = season.clubs.take(5) + external
        fun finish(current: Season) = current.copy(
            cup = null, kopa = null, nextKopaClubs = qualifiers,
            round = current.totalRounds, results = current.fixtures.map {
                Result(it.id, if (it.away == 0) 0 else 1, if (it.away == 0) 2 else 0)
            }
        )
        season = finish(season)
        val other = CareerRules.create(catalog, owner, 811)
        val legacy = CareerBook(listOf(season, other), season.id)
        assertEquals(legacy, CareerCodec.decode(CareerCodec.encode(legacy)))
        val open = CareerMarket.open(legacy, catalog)
        val market = open.markets.getValue(season.careerId)
        val buyer = market.world.clubs.getValue(owner)
        assertEquals(MarketSimulation.initialBudget(buyer.prestige) + buyer.prestige + 3, buyer.coins)
        assertFalse(other.careerId in open.markets)
        assertEquals(open, CareerMarket.open(CareerCodec.decode(CareerCodec.encode(open)), catalog))

        val clubsInKopa = external.mapNotNull { it.teamId }.toSet()
        val candidates = market.world.players.values.filter {
            it.clubId in clubsInKopa && market.world.blocks(buyer, it).isEmpty()
        }
        val options = candidates.mapNotNull { player -> CareerMarket.offer(open, player.id) }
        val success = options.first { it.markets.getValue(season.careerId).ledger.single().succeeded }
        val failure = options.first { !it.markets.getValue(season.careerId).ledger.single().succeeded }
        val failedMarket = failure.markets.getValue(season.careerId)
        assertEquals(buyer.coins, failedMarket.world.clubs.getValue(owner).coins)
        val failedAttempt = failedMarket.ledger.single()
        assertEquals(CareerCalendar.leagueOpening(season.startYear + 1), failedAttempt.date)
        assertEquals(market.world.players.getValue(failedAttempt.playerId).player.rating, failedAttempt.rating)
        assertEquals(failure, CareerCodec.decode(CareerCodec.encode(failure)))
        val olderAttempt = failedAttempt.copy(date = null, rating = null)
        val olderBook = failure.copy(markets = failure.markets + (season.careerId to
            failedMarket.copy(ledger = listOf(olderAttempt))))
        val olderJson = CareerCodec.encode(olderBook).replace(",\"date\":null,\"rating\":null", "")
        assertEquals(olderBook, CareerCodec.decode(olderJson))
        assertNull(CareerMarket.offer(CareerCodec.decode(CareerCodec.encode(failure)), failedMarket.ledger.single().playerId))

        val reopened = CareerCodec.decode(CareerCodec.encode(success))
        assertEquals(success, reopened)
        val traded = reopened.markets.getValue(season.careerId)
        val transfer = traded.ledger.single()
        val playerId = transfer.playerId
        val bought = market.world.players.getValue(playerId).player
        assertEquals(bought.rating, traded.transfers.single().rating)
        assertEquals(bought.position, traded.transfers.single().position)
        assertEquals(owner, traded.world.players.getValue(playerId).clubId)
        assertEquals(buyer.coins - transfer.price, traded.world.clubs.getValue(owner).coins)
        val next = CareerRules.nextSeason(reopened, catalog)
        val current = assertNotNull(next.selected)
        assertNull(next.markets.getValue(season.careerId).openSeason)
        assertEquals(season, next.seasons.first())
        assertTrue(current.prepared.team.players.any { it.id == playerId })
        val kopa = assertNotNull(current.kopa)
        assertTrue(kopa.clubs.first { it.teamId == owner }.squad.team.players.any { it.id == playerId })
        assertTrue(kopa.clubs.first { it.teamId == transfer.sellerId }.squad.team.players.none { it.id == playerId })
        val again = CareerMarket.open(next.update(finish(current)), catalog)
        assertEquals(owner, again.markets.getValue(season.careerId).world.players.getValue(playerId).clubId)
        assertTrue(again.markets.getValue(season.careerId).ledger.isEmpty())
        val removed = CareerMaintenanceRules.withoutCareer(next, next.careers.getValue(season.careerId))
        assertTrue(removed.markets.isEmpty())
        assertTrue(removed.marketFormat)
    }

    @Test fun datedMarketStopsAtJanuaryAndRetainsTheFormerClubsScorer() {
        val id = "spain_real_madrid"
        val original = CareerRules.create(catalog, id, 417).copy(cup = null)
        val (summer, winter) = TradeCalendar.windows(original)
        assertTrue(summer.start in summer)
        assertTrue(CareerDate(original.startYear, 8, 31) in summer)
        assertFalse(CareerDate(original.startYear, 9, 1) in summer)
        assertTrue(winter.start in winter)
        assertTrue(CareerDate(original.startYear + 1, 2, 1) in winter)
        assertFalse(CareerDate(original.startYear + 1, 2, 2) in winter)
        val start = CareerBook(listOf(original), original.id)
        val summerBook = TradeCalendar.open(start, catalog, summer.start)
        val summerMarket = summerBook.markets.getValue(original.careerId)

        val januaryRound = original.fixtures.first {
            it.involvesUser && CareerCalendar.order(CareerCalendar.date(original, it)) >= CareerCalendar.order(winter.start)
        }.round
        val preWinter = assertNotNull(summerBook.selected).copy(round = januaryRound, results = original.fixtures.filter { it.round < januaryRound }
            .map { Result(it.id, 0, 0) })
        val preWinterBook = summerBook.update(preWinter)
        assertEquals(winter.start, TradeCalendar.checkpoint(preWinterBook, preWinter))
        val winterBook = TradeCalendar.open(preWinterBook, catalog, winter.start)
        assertEquals(null, TradeCalendar.checkpoint(winterBook, preWinter))
        val winterMarket = winterBook.markets.getValue(original.careerId)
        val buyer = winterMarket.world.clubs.getValue(id)
        assertEquals(summerMarket.world.clubs.getValue(id).coins, buyer.coins)
        val localClubs = preWinter.clubs.mapNotNull { it.teamId }.toSet()
        val target = winterMarket.world.players.values.first { player ->
            player.clubId in localClubs && winterMarket.world.blocks(buyer, player).isEmpty() &&
                CareerMarket.offer(winterBook, player.id)?.markets?.get(original.careerId)?.ledger?.single()?.succeeded == true
        }
        val seller = preWinter.clubs.first { it.teamId == target.clubId }
        val fixture = original.fixtures.first { it.round == 0 && (it.home == seller.id || it.away == seller.id) }
        val home = fixture.home == seller.id
        val goal = GoalCredit(target.id, null)
        val credited = Result(fixture.id, if (home) 1 else 0, if (home) 0 else 1,
            homeCredits = if (home) listOf(goal) else emptyList(), awayCredits = if (!home) listOf(goal) else emptyList())
        val withGoal = assertNotNull(winterBook.selected).copy(results = preWinter.results.map { if (it.fixtureId == fixture.id) credited else it })
        val transferred = assertNotNull(CareerMarket.offer(winterBook.update(withGoal), target.id))
        val restored = CareerCodec.decode(CareerCodec.encode(transferred))
        assertEquals(transferred, restored)
        val nextMatch = assertNotNull(restored.selected)
        assertEquals(preWinter.round, nextMatch.round)
        assertTrue(nextMatch.prepared.team.players.any { it.id == target.id })
        assertTrue(nextMatch.clubs.first { it.id == seller.id }.squad.team.players.none { it.id == target.id })
        val ranking = CareerLeaderboard.forSeason(nextMatch, CareerCompetition.LEAGUE)
        assertEquals(1, ranking.players.single { it.playerId == target.id && it.clubId == seller.id }.totals.goals)
        assertEquals(winter.start, TradeCalendar.date(restored, nextMatch))
    }

    @Test fun newSummerStartsWithOrWithoutAnOlderOpenMarket() {
        val original = CareerRules.create(catalog, "spain_real_madrid", 416)
        val foreign = catalog.teams.filter { it.leagueId != original.leagueId }.take(19).mapIndexed { index, team ->
            Club(14 + index, team.primary, catalog.squad(team.id, 0), team.id, team.secondary)
        }
        val season = original.copy(cup = null, round = original.totalRounds,
            results = original.fixtures.map { Result(it.id, 1, 0) }, nextKopaClubs = original.clubs.take(5) + foreign)
        val book = CareerBook(listOf(season), season.id)
        val old = CareerMarket.open(book, catalog)
        val oldMarket = old.markets.getValue(season.careerId)
        val upgraded = TradeCalendar.nextSeason(old, catalog)
        val fresh = TradeCalendar.nextSeason(book, catalog)
        val date = CareerDate(season.startYear + 1, 7, 1)
        assertEquals(date, TradeCalendar.date(upgraded, assertNotNull(upgraded.selected)))
        assertEquals(CareerCalendar.leagueClosing(season.startYear), TradeCalendar.date(upgraded, season))
        assertEquals(date, fresh.markets.getValue(season.careerId).windowStart)
        val renewed = upgraded.markets.getValue(season.careerId)
        assertEquals(oldMarket.world.clubs.values.sumOf { it.coins }, renewed.world.clubs.values.sumOf { it.coins })
        val freshMarket = fresh.markets.getValue(season.careerId)
        assertTrue(freshMarket.rivalsProcessed)
        assertEquals(oldMarket.world.clubs.values.sumOf { it.coins }, freshMarket.world.clubs.values.sumOf { it.coins })
        val user = requireNotNull(season.userClub.teamId)
        assertEquals(oldMarket.world.clubs.getValue(user).coins, renewed.world.clubs.getValue(user).coins)
        assertEquals(oldMarket.world.clubs.getValue(user).coins, freshMarket.world.clubs.getValue(user).coins)
        assertTrue(renewed.rivalsProcessed)
        assertEquals(season, upgraded.seasons.first())
        assertEquals(2, fresh.selected?.seasonNumber)
    }

    @Test fun rivalWithNoReserveKeeperPrioritizesSigningOne() {
        val initial = MarketSimulation.create(catalog, 1)
        val buyer = "spain_real_madrid"
        val user = "spain_fc_barcelona"
        val keeper = initial.players.values.first { it.clubId == buyer && it.player.position == Position.GK }
        val squad = initial.players.filterValues { it.id == keeper.id || it.clubId != buyer || it.player.position != Position.GK }
        val before = initial.copy(
            players = squad,
            clubs = initial.clubs.mapValues { (id, club) -> club.copy(coins = if (id == buyer) 15 else 0) }
        )
        val roll = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(until: Int): Int = 0
        }
        val (after, arrivals) = before.renewRivals(user, emptyMap(), roll)
        val signed = after.players.getValue(arrivals.getValue(buyer))
        assertEquals(Position.GK, signed.player.position)
        assertEquals(buyer, signed.clubId)
        val seller = before.players.getValue(signed.id).clubId
        assertTrue(seller != user)
        assertTrue(before.blocks(before.clubs.getValue(buyer), before.players.getValue(signed.id)).isEmpty())
        val saleIncome = before.players.values.filter {
            it.clubId == buyer && after.players.getValue(it.id).clubId != buyer
        }.sumOf { it.price }
        assertEquals(15 - signed.price + saleIncome, after.clubs.getValue(buyer).coins)
        assertEquals(before.clubs.values.sumOf { it.coins }, after.clubs.values.sumOf { it.coins })
        assertEquals(before.players.keys, after.players.keys)
    }

    @Test fun rivalRenewalPersistsAcrossWindowsAndSeasons() {
        val owners = listOf("spain_real_madrid", "anglo_arsenal", "jogo_santos")
        for (owner in owners) {
            val initial = CareerRules.create(catalog, owner, 716)
            var book = TradeCalendar.open(CareerBook(listOf(initial), initial.id), catalog, TradeCalendar.windows(initial).first().start)
            var winterMoves = 0
            var subsequentSummerMoves = 0
            repeat(3) {
                val season = assertNotNull(book.selected)
                val before = book.markets.getValue(season.careerId)
                val winter = TradeCalendar.windows(season).last().start
                val winterBook = TradeCalendar.open(book, catalog, winter)
                val after = winterBook.markets.getValue(season.careerId)
                val moved = after.world.players.values.filter { before.world.players[it.id]?.clubId != it.clubId }
                winterMoves += moved.size
                assertTrue(moved.none { it.clubId == owner || before.world.players[it.id]?.clubId == owner })
                assertTrue(moved.groupingBy { it.clubId }.eachCount().values.all { it == 1 })
                assertEquals(before.world.clubs.values.sumOf { it.coins }, after.world.clubs.values.sumOf { it.coins })
                assertTrue(after.world.clubs.values.all { it.coins >= 0 })
                assertTrue(after.world.players.values.groupingBy { it.clubId }.eachCount().values.all { it <= MarketRules.maxRosterPlayers })
                assertTrue(after.transfers.isEmpty())
                assertEquals(season.prepared, winterBook.selected?.prepared)
                assertTrue(after.rivalsProcessed)
                val restored = CareerCodec.decode(CareerCodec.encode(winterBook))
                assertEquals(winterBook, restored)
                assertEquals(restored, TradeCalendar.open(restored, catalog, winter))

                val updated = assertNotNull(restored.selected)
                (updated.clubs + updated.kopa?.clubs.orEmpty()).forEach { club ->
                    val id = requireNotNull(club.teamId)
                    assertEquals(after.world.players.values.filter { it.clubId == id }.map { it.id }.toSet(),
                        club.squad.team.players.map { it.id }.toSet())
                }
                val completed = updated.copy(
                    cup = null, kopa = null, round = updated.totalRounds,
                    results = updated.fixtures.map { Result(it.id, 1, 0) },
                    nextKopaClubs = updated.clubs.take(5) + catalog.teams.filter { it.leagueId != updated.leagueId }
                        .take(19).mapIndexed { index, team ->
                            Club(index + 14, team.primary, catalog.squad(team.id, 0), team.id, team.secondary)
                        }
                )
                book = TradeCalendar.nextSeason(restored.update(completed), catalog)
                assertEquals(assertNotNull(book.selected).seasonNumber, completed.seasonNumber + 1)
                val next = book.markets.getValue(season.careerId)
                subsequentSummerMoves += next.world.players.values.count { after.world.players[it.id]?.clubId != it.clubId }
                assertTrue(next.rivalsProcessed)
                assertEquals(after.world.players.keys, next.world.players.keys)
                assertEquals(completed, book.seasons.first { it.id == completed.id })
            }
            assertTrue(winterMoves > 0)
            assertTrue(subsequentSummerMoves > 0)
            println("KOPA_RIVALS $owner: $winterMoves fichajes de invierno y $subsequentSummerMoves de verano (tres temporadas)")
        }
    }

    @Test fun marketHistoryStaysUnderTheSaveLimitAtSeasonTen() {
        val initial = CareerRules.create(catalog, "spain_real_madrid", 716)
        val foreign = catalog.teams.filter { it.leagueId != initial.leagueId }.take(19).mapIndexed { index, team ->
            Club(14 + index, team.primary, catalog.squad(team.id, 0), team.id, team.secondary)
        }
        var book = CareerBook(listOf(initial), initial.id)
        repeat(9) {
            val season = assertNotNull(book.selected)
            val completed = season.copy(
                cup = null, kopa = null, nextKopaClubs = season.clubs.take(5) + foreign,
                round = season.totalRounds, results = season.fixtures.map { match -> Result(match.id, 1, 0) }
            )
            book = CareerRules.nextSeason(CareerMarket.open(book.update(completed), catalog), catalog)
        }
        assertEquals(10, book.seasons.size)
        val text = CareerCodec.encode(book)
        assertTrue(text.encodeToByteArray().size < 8_000_000)
        assertEquals(book, CareerCodec.decode(text))
        println("KOPA_TRADE_SAVE_BYTES ${text.encodeToByteArray().size}")
    }

    @Test fun catalogBalanceAndSantosFourthSeason() {
        val first = MarketSimulation.create(catalog, 1)
        val fourth = MarketSimulation.create(catalog, 4)
        assertEquals(70, first.clubs.size)
        assertEquals(1050, first.players.size)
        println("KOPA_MARKET clubes por estrellas: ${first.clubs.values.groupingBy { it.prestige }.eachCount().toSortedMap()}")
        println("KOPA_MARKET jugadores por estrellas: ${first.players.values.groupingBy { it.price }.eachCount().toSortedMap()}")
        catalog.leagues.forEach { league ->
            val teams = catalog.teamsIn(league.id).map { it.id }.toSet()
            val values = first.players.values.filter { it.clubId in teams }
            val positions = values.groupBy { it.player.position }.mapValues { (_, roster) ->
                roster.groupingBy { it.price }.eachCount().toSortedMap()
            }
            println("KOPA_MARKET ${league.name}: $positions")
        }
        first.clubs.values.groupBy { it.prestige }.toSortedMap().forEach { (prestige, clubs) ->
            val coverage = clubs.map { club ->
                first.players.values.filter { first.blocks(club, it).isEmpty() }.map { it.player.position }.distinct().size
            }
            println("KOPA_MARKET prestigio $prestige: ${coverage.min()}–${coverage.max()} posiciones con fichajes asequibles")
        }
        val budgets = listOf(listOf(3, 5, 7, 10, 15), listOf(5, 7, 9, 12, 15), listOf(7, 9, 11, 13, 15))
        val purchasesByBudget = budgets.map { budget ->
            val outcomes = first.clubs.values.associate { club ->
                var scenario = first.copy(clubs = first.clubs + (club.id to club.copy(coins = budget[club.prestige - 1])))
                val random = Random(19)
                var purchases = 0
                Position.entries.forEach { position ->
                    val buyer = scenario.clubs.getValue(club.id)
                    val target = scenario.players.values.filter {
                        it.player.position == position && scenario.blocks(buyer, it).isEmpty()
                    }.maxByOrNull { it.player.rating }
                    if (target != null) {
                        val (result, completed) = assertNotNull(scenario.buy(MarketOffer(club.id, target.id), random))
                        scenario = result
                        if (completed) purchases++
                    }
                }
                club.id to purchases
            }
            val averages = first.clubs.values.groupBy { it.prestige }.toSortedMap().mapValues { (_, clubs) ->
                clubs.map { outcomes.getValue(it.id) }.average()
            }
            println("KOPA_MARKET presupuesto $budget: compras medias por prestigio $averages")
            outcomes.values.sum()
        }
        assertTrue(purchasesByBudget.all { it > 0 })
        val santos = fourth.clubs.getValue("jogo_santos")
        fun lineupRating(window: MarketSimulation): Double = Formation.F221.positions.groupingBy { it }.eachCount()
            .flatMap { (position, count) ->
                window.players.values.filter { it.clubId == santos.id && it.player.position == position }
                    .map { it.player.rating }.sortedDescending().take(count)
            }.average()
        val baseline = lineupRating(fourth)
        val gains = (1..30).map { seed ->
            val random = Random(seed)
            var scenario = fourth
            Position.entries.forEach { position ->
                val candidate = scenario.players.values.filter {
                    it.player.position == position && scenario.blocks(scenario.clubs.getValue(santos.id), it).isEmpty()
                }.maxByOrNull { it.player.rating }
                if (candidate != null) scenario = requireNotNull(scenario.buy(MarketOffer(santos.id, candidate.id), random)).first
            }
            lineupRating(scenario) - baseline
        }
        assertTrue(gains.any { it > 0 })
        println("KOPA_MARKET Santos T4: ${santos.coins} monedas, media inicial ${lineupRating(first)}, T4 sin fichar $baseline, mejora media ${gains.average()} en 30 semillas")
    }
}
