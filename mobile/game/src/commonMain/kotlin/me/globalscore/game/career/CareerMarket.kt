package me.globalscore.game.career

import kotlin.random.Random
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.domain.Player
import me.globalscore.game.domain.Position
import me.globalscore.game.domain.Squad
import me.globalscore.game.domain.Team

data class CareerMarketAttempt(
    val playerId: Int, val sellerId: String, val price: Int, val succeeded: Boolean,
    val date: CareerDate? = null, val rating: Int? = null
)

enum class IncomingOfferStatus { PENDING, ACCEPTED, REJECTED, EXPIRED }

data class CareerIncomingOffer(
    val buyerId: String, val playerId: Int, val playerName: String, val price: Int,
    val window: CareerDate, val status: IncomingOfferStatus = IncomingOfferStatus.PENDING, val rating: Int? = null
)

data class CareerTransfer(
    val playerName: String, val clubId: String, val price: Int, val date: CareerDate?, val sale: Boolean,
    val rating: Int? = null, val position: Position? = null
)

data class CareerMarket(
    val world: MarketSimulation, val openSeason: Int? = null, val ledger: List<CareerMarketAttempt> = emptyList(),
    val calendarDate: CareerDate? = null, val windowStart: CareerDate? = null,
    val transfers: List<CareerTransfer> = emptyList(),
    val incomingOffers: List<CareerIncomingOffer> = emptyList(),
    val offersGenerated: Boolean = false,
    val rivalsProcessed: Boolean = false
) {
    internal fun renewRivals(season: Season, window: CareerDate): Pair<CareerMarket, Season> {
        if (rivalsProcessed) return this to season
        val user = requireNotNull(season.userClub.teamId)
        val formations = (season.kopa?.clubs.orEmpty() + season.clubs).mapNotNull { club ->
            club.teamId?.let { it to club.squad.formation }
        }.toMap()
        val random = Random(season.seed xor (window.year * 7919) xor window.month)
        val (nextWorld, arrivals) = world.renewRivals(user, formations, random)
        val next = copy(world = nextWorld, rivalsProcessed = true)
        if (arrivals.isEmpty()) return next to season
        val sellers = arrivals.values.map { world.players.getValue(it).clubId }
        return next to next.applyTransfers(season, arrivals.keys + sellers, arrivals)
    }

    internal fun generateOffers(sellerId: String, window: CareerDate, seed: Int): CareerMarket {
        if (offersGenerated) return this
        val random = offerRandom(seed, window)
        val previousWindow = incomingOffers.map { it.window }.filter { CareerCalendar.order(it) < CareerCalendar.order(window) }
            .maxByOrNull(CareerCalendar::order)
        val recent = incomingOffers.filter { it.window == previousWindow }
        val previousBuyers = recent.map { it.buyerId }.toSet()
        val previousPlayers = recent.map { it.playerId }.toSet()
        val remainingBudget = world.clubs.mapValues { it.value.coins }.toMutableMap()
        val usedBuyers = mutableSetOf<String>()
        val buyers = world.clubs.values.sortedBy { it.id }.shuffled(random)
        val offers = world.players.values.filter { it.clubId == sellerId }.sortedBy { it.id }.shuffled(random)
            .sortedBy { it.id in previousPlayers }.asSequence().mapNotNull { player ->
                val buyer = buyers.asSequence()
                    .filter { remainingBudget.getValue(it.id) >= player.price && world.canBuyForSale(it, player) }
                    .minWithOrNull(compareBy<MarketClub> { it.id in usedBuyers }.thenBy { it.id in previousBuyers })
                    ?: return@mapNotNull null
                usedBuyers += buyer.id
                remainingBudget[buyer.id] = remainingBudget.getValue(buyer.id) - player.price
                saleQuote(buyer, player, window)
            }.take(3).toList()
        return copy(incomingOffers = incomingOffers + offers, offersGenerated = true)
    }

    fun squad(clubId: String, previous: Squad, resetEnergy: Boolean = true): Squad {
        val players = world.players.values.filter { it.clubId == clubId }.map { it.player }
        val members = players.associateBy { it.id }
        val oldOrder = previous.playerOrder.filter { it in members }
        val kept = previous.lineup.filter { it in members }.toSet()
        val available = players.filterNot { it.id in kept }.toMutableList()
        val lineup = previous.lineup.mapIndexed { index, id ->
            if (id in kept) id else {
                val position = previous.formation.positions[index]
                val replacement = available.filter { (it.position == Position.GK) == (position == Position.GK) }
                    .maxBy { it.effectiveRating(position) }
                available.remove(replacement)
                replacement.id
            }
        }
        return Squad(
            Team(previous.team.name, players, transferRoster = true), lineup, previous.formation, previous.tactic,
            energy = players.associate { it.id to if (resetEnergy) 100 else previous.energy[it.id] ?: 100 },
            playerOrder = oldOrder + players.map { it.id }.filterNot { it in oldOrder }
        )
    }

    private fun applyTransfer(season: Season, buyer: String, seller: String): Season =
        applyTransfers(season, setOf(buyer, seller))

    private fun applyTransfers(
        season: Season, clubsChanged: Set<String>, recruits: Map<String, Int> = emptyMap()
    ): Season {
        val departed = season.departedPlayers.toMutableMap()
        fun update(club: Club): Club {
            val id = club.teamId ?: return club
            if (id !in clubsChanged) return club
            val previous = if (club.id == 0) season.prepared else club.squad
            val roster = squad(id, previous, resetEnergy = false)
            val recruit = recruits[id]?.let(roster.team::player)
            val weakestSlot = recruit?.let {
                roster.formation.positions.indices.filter { slot -> roster.formation.positions[slot] == recruit.position }
                    .minByOrNull { slot -> roster.effectiveRating(slot) }
            }
            val next = if (recruit != null && recruit.id !in roster.lineup && weakestSlot != null &&
                recruit.rating > roster.effectiveRating(weakestSlot)
            ) roster.copy(lineup = roster.lineup.mapIndexed { slot, player -> if (slot == weakestSlot) recruit.id else player })
            else roster
            val remaining = next.team.players.map { it.id }.toSet()
            val removed = previous.team.players.filterNot { it.id in remaining }.associate { it.id to it.name }
            if (removed.isNotEmpty()) departed[id] = departed[id].orEmpty() + removed
            return club.copy(squad = next)
        }
        val clubs = season.clubs.map(::update)
        val continental = season.kopa?.let { it.copy(clubs = it.clubs.map(::update)) }
        return season.copy(
            clubs = clubs,
            prepared = if (season.userClub.teamId in clubsChanged) clubs.first { it.id == 0 }.squad else season.prepared,
            kopa = continental,
            departedPlayers = departed,
            revision = season.revision + 1
        )
    }

    companion object {
        fun open(book: CareerBook, catalog: KopaCatalog, opening: CareerDate? = null): CareerBook {
            require(book.canAdvanceSeason)
            val season = requireNotNull(book.selected)
            val existing = book.markets[season.careerId]
            if (existing?.openSeason == season.seasonNumber) return book
            val date = opening ?: CareerCalendar.leagueOpening(season.startYear + 1)
            val market = prepare(season, catalog, existing, date, betweenSeasons = true)
            return book.copy(markets = book.markets + (season.careerId to market), marketFormat = true)
        }

        internal fun prepare(
            season: Season, catalog: KopaCatalog, existing: CareerMarket?,
            opening: CareerDate, betweenSeasons: Boolean
        ): CareerMarket {
            val user = requireNotNull(season.userClub.teamId)
            require(catalog.teams.any { it.id == user })
            val base = existing?.world ?: MarketSimulation.create(catalog, season.seasonNumber, includePastIncome = false)
            val realClubs = (season.kopa?.clubs.orEmpty() + season.clubs).mapNotNull { club ->
                club.teamId?.takeIf { it in base.clubs }?.let { it to club.squad }
            }.toMap() + (user to season.prepared)
            val players = base.players.filterValues { it.clubId !in realClubs }.toMutableMap()
            var generatedId = (base.players.keys.maxOrNull() ?: 0) + 1
            realClubs.forEach { (id, squad) ->
                squad.team.players.forEach { player ->
                    val unique = if (player.id in players) {
                        while (generatedId in players) generatedId++
                        player.copy(id = generatedId++)
                    } else player
                    players[unique.id] = MarketPlayer(unique, id, 1)
                }
            }
            val aged = players.mapValues { (_, entry) ->
                val dated = entry.player.copy(birthDate = catalog.birthDateFor(entry.player))
                val player = if (betweenSeasons) CareerRules.agePlayer(dated, opening) else dated
                entry.copy(player = player, price = MarketRules.playerStars(player, opening))
            }
            val draft = CareerMarket(
                MarketSimulation(base.clubs, aged), season.seasonNumber.takeIf { betweenSeasons },
                transfers = existing?.transfers.orEmpty(),
                incomingOffers = existing?.incomingOffers.orEmpty().map {
                    if (it.status == IncomingOfferStatus.PENDING) it.copy(status = IncomingOfferStatus.EXPIRED) else it
                }
            )
            val regionalChampion = if (betweenSeasons) CareerRules.leagueChampion(season)?.teamId else null
            val cupChampion = season.cup?.champion(season.seed)?.let { winner -> season.clubs.firstOrNull { it.id == winner }?.teamId }
            val kopaChampion = season.kopa?.champion?.teamId
            val clubs = base.clubs.mapValues { (id, club) ->
                val squad = realClubs[id] ?: catalog.squad(id, 0)
                val rating = MarketRules.starterRating(draft.squad(id, squad))
                val income = if (betweenSeasons) {
                    MarketRules.seasonIncome(club.prestige, id == kopaChampion, id == regionalChampion, id == cupChampion)
                } else 0
                club.copy(rating = rating, coins = club.coins + income)
            }
            return draft.copy(world = draft.world.copy(clubs = clubs))
        }

        fun offer(book: CareerBook, playerId: Int): CareerBook? {
            val season = book.selected ?: return null
            val buyer = season.userClub.teamId ?: return null
            val market = book.markets[season.careerId] ?: return null
            val currentWindow = TradeCalendar.window(season, TradeCalendar.date(book, season))
            val dated = currentWindow != null && currentWindow.start == market.windowStart
            if ((!dated && market.openSeason != season.seasonNumber) || season.active != null) return null
            val target = market.world.players[playerId] ?: return null
            val random = Random(season.seed xor buyer.hashCode() xor (playerId * 7919) xor season.seasonNumber xor (market.windowStart?.month ?: 0))
            val (world, success) = market.world.buy(MarketOffer(buyer, playerId), random) ?: return null
            val attemptDate = if (dated) TradeCalendar.date(book, season) else CareerCalendar.leagueOpening(season.startYear + 1)
            val attempt = CareerMarketAttempt(playerId, target.clubId, target.price, success, attemptDate, target.player.rating)
            val transfers = if (success) market.transfers + CareerTransfer(
                target.player.name, target.clubId, target.price, attemptDate,
                sale = false, rating = target.player.rating, position = target.player.position
            ) else market.transfers
            val updated = market.copy(world = world, ledger = market.ledger + attempt, transfers = transfers)
            val withMarket = book.copy(markets = book.markets + (season.careerId to updated))
            return if (dated && success) withMarket.update(updated.applyTransfer(season, buyer, target.clubId)) else withMarket
        }

        private fun offerRandom(seed: Int, window: CareerDate): Random =
            Random(seed xor (CareerCalendar.order(window) * 7919))

        private fun saleQuote(buyer: MarketClub, player: MarketPlayer, window: CareerDate) =
            CareerIncomingOffer(buyer.id, player.id, player.player.name, player.price, window, rating = player.player.rating)

        internal fun saleOffers(book: CareerBook, playerId: Int): List<CareerIncomingOffer> {
            val season = book.selected ?: return emptyList()
            val window = TradeCalendar.saleWindow(book, season)?.start ?: return emptyList()
            val market = book.markets[season.careerId]?.takeIf { it.windowStart == window } ?: return emptyList()
            val player = market.world.players[playerId]?.takeIf { it.clubId == season.userClub.teamId } ?: return emptyList()
            val recentBuyers = market.incomingOffers.filter { it.playerId == playerId }.map { it.buyerId }.toSet()
            return market.world.clubs.values
                .filter { market.world.canBuyForSale(it, player) }
                .sortedBy { it.id }.shuffled(offerRandom(season.seed xor playerId, window))
                .sortedBy { it.id in recentBuyers }
                .take(3).map { saleQuote(it, player, window) }
        }

        internal fun sellPlayer(book: CareerBook, offer: CareerIncomingOffer): CareerBook? {
            if (offer !in saleOffers(book, offer.playerId)) return null
            return resolveSale(book, offer, accept = true, incoming = false)
        }

        fun decideIncoming(book: CareerBook, offer: CareerIncomingOffer, accept: Boolean): CareerBook? =
            resolveSale(book, offer, accept, incoming = true)

        private fun resolveSale(book: CareerBook, offer: CareerIncomingOffer, accept: Boolean, incoming: Boolean): CareerBook? {
            val season = book.selected ?: return null
            if (TradeCalendar.saleWindow(book, season)?.start != offer.window) return null
            val sellerId = season.userClub.teamId ?: return null
            val market = book.markets[season.careerId] ?: return null
            if (market.windowStart != offer.window || offer.status != IncomingOfferStatus.PENDING ||
                (incoming && offer !in market.incomingOffers)
            ) return null

            val target = market.world.players[offer.playerId]
            val transfer = if (accept && target?.price == offer.price) {
                market.world.decideSale(sellerId, MarketOffer(offer.buyerId, offer.playerId), accept = true)
            } else null
            if (transfer == null && !incoming) return null
            val status = when {
                !accept -> IncomingOfferStatus.REJECTED
                transfer != null -> IncomingOfferStatus.ACCEPTED
                else -> IncomingOfferStatus.EXPIRED
            }
            val transfers = if (transfer != null) market.transfers + CareerTransfer(
                offer.playerName, offer.buyerId, offer.price, TradeCalendar.date(book, season), sale = true,
                rating = target?.player?.rating, position = target?.player?.position
            ) else market.transfers
            val updated = market.copy(
                world = transfer ?: market.world, transfers = transfers,
                incomingOffers = market.incomingOffers.map {
                    when {
                        incoming && it == offer -> it.copy(status = status)
                        transfer != null && it.playerId == offer.playerId && it.status == IncomingOfferStatus.PENDING ->
                            it.copy(status = IncomingOfferStatus.EXPIRED)
                        else -> it
                    }
                }
            )
            val withMarket = book.copy(markets = book.markets + (season.careerId to updated))
            return if (transfer != null) withMarket.update(updated.applyTransfer(season, offer.buyerId, sellerId)) else withMarket
        }
    }
}
