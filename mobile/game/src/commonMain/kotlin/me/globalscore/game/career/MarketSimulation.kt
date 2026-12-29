package me.globalscore.game.career

import kotlin.math.roundToInt
import kotlin.random.Random
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.domain.Formation
import me.globalscore.game.domain.Player
import me.globalscore.game.domain.Position

data class MarketClub(val id: String, val rating: Int, val prestige: Int, val coins: Int)
data class MarketPlayer(val player: Player, val clubId: String, val price: Int) {
    val id get() = player.id
    val requirement get() = MarketRules.requirement(price, player.rating)
}
data class MarketOffer(val buyerId: String, val playerId: Int)
enum class MarketBlock(val label: String) {
    OWN_PLAYER("Ya está en tu club"), PRESTIGE("Prestigio insuficiente"), RATING("Media insuficiente"),
    COINS("Saldo insuficiente"), ATTEMPTED("Bloqueado hasta la siguiente ventana"),
    COVERAGE("El club perdería cobertura"), ROSTER_FULL("La plantilla compradora está llena")
}

data class MarketSimulation(
    val clubs: Map<String, MarketClub>,
    val players: Map<Int, MarketPlayer>,
    val attempts: Set<MarketOffer> = emptySet(),
    val declined: Set<MarketOffer> = emptySet()
) {
    private val rosters = players.values.groupBy { it.clubId }
    private val lineupMinimum = Position.entries.associateWith { position ->
        Formation.entries.maxOf { formation -> formation.positions.count { it == position } }
    }

    fun blocks(buyer: MarketClub, target: MarketPlayer): List<MarketBlock> = buildList {
        val requirement = target.requirement
        if (buyer.id == target.clubId) add(MarketBlock.OWN_PLAYER)
        if (buyer.prestige < requirement.prestige) add(MarketBlock.PRESTIGE)
        if (buyer.rating < requirement.rating) add(MarketBlock.RATING)
        if (buyer.coins < target.price) add(MarketBlock.COINS)
        if (MarketOffer(buyer.id, target.id) in attempts) add(MarketBlock.ATTEMPTED)
        if (rosters.getValue(buyer.id).size >= MarketRules.maxRosterPlayers) add(MarketBlock.ROSTER_FULL)
        if (!hasCoverageAfterSale(target)) add(MarketBlock.COVERAGE)
    }

    internal fun hasCoverageAfterSale(target: MarketPlayer): Boolean {
        val position = target.player.position
        return rosters.getValue(target.clubId).count { it.player.position == position } > lineupMinimum.getValue(position)
    }

    fun buy(offer: MarketOffer, random: Random): Pair<MarketSimulation, Boolean>? {
        val buyer = clubs.getValue(offer.buyerId)
        val target = players.getValue(offer.playerId)
        if (blocks(buyer, target).isNotEmpty()) return null
        val success = random.nextInt(100) < target.requirement.chance(buyer.rating)
        val next = if (success) transfer(buyer, target) else this
        return next.copy(attempts = attempts + offer) to success
    }

    internal fun renewRivals(
        userClubId: String, formations: Map<String, Formation>, random: Random
    ): Pair<MarketSimulation, Map<String, Int>> {
        val starterSlots = (formations.values + Formation.F221).distinct().associateWith { formation ->
            formation.positions.groupingBy { it }.eachCount()
        }
        fun slots(clubId: String) = starterSlots.getValue(formations[clubId] ?: Formation.F221)
        val order = clubs.keys.sorted().filterNot { it == userClubId }.shuffled(random)
            .sortedByDescending { clubId ->
                val roster = rosters.getValue(clubId)
                slots(clubId).count { (position, count) -> roster.count { it.player.position == position } <= count }
            }
        var world = this
        val arrivals = mutableMapOf<String, Int>()
        val moved = mutableSetOf<Int>()
        for (clubId in order) {
            val target = world.recruitForRival(clubId, userClubId, slots(clubId), moved) ?: continue
            val (next, signed) = world.buy(MarketOffer(clubId, target.id), random) ?: continue
            if (signed) {
                world = next
                arrivals[clubId] = target.id
                moved += target.id
            }
        }
        return world.copy(attempts = attempts) to arrivals
    }

    private fun recruitForRival(
        clubId: String, userClubId: String, slots: Map<Position, Int>, moved: Set<Int>
    ): MarketPlayer? {
        val buyer = clubs.getValue(clubId)
        val roster = rosters.getValue(clubId)
        if (roster.size >= MarketRules.maxRosterPlayers || buyer.coins == 0) return null
        val positions = roster.groupBy { it.player.position }
        val needs = slots.filter { (position, count) -> positions[position].orEmpty().size <= count }.keys
        val starters = slots.mapValues { (position, count) ->
            positions[position].orEmpty().map { it.player.rating }.sortedDescending().getOrNull(count - 1) ?: 0
        }
        return players.values.asSequence().filter { player ->
            player.clubId != clubId && player.clubId != userClubId && player.id !in moved &&
                player.price <= buyer.coins && player.player.position in slots
        }.filter { player ->
            val position = player.player.position
            (position in needs || player.player.rating - starters.getValue(position) >= 3) &&
                blocks(buyer, player).isEmpty()
        }.minWithOrNull(
            compareByDescending<MarketPlayer> { it.player.position in needs }
                .thenByDescending { it.player.rating - starters.getValue(it.player.position) }
                .thenBy { it.price }.thenBy { it.id }
        )
    }

    fun incoming(sellerId: String): MarketOffer? =
        rosters.getValue(sellerId).sortedByDescending { it.price }.firstNotNullOfOrNull { player ->
            clubs.values.firstNotNullOfOrNull { buyer ->
                val offer = MarketOffer(buyer.id, player.id)
                offer.takeIf { canBuyForSale(buyer, player) }
            }
        }

    internal fun canBuyForSale(buyer: MarketClub, target: MarketPlayer): Boolean =
        MarketOffer(buyer.id, target.id) !in declined && blocks(buyer, target).isEmpty()

    fun decideSale(sellerId: String, offer: MarketOffer, accept: Boolean): MarketSimulation? {
        val buyer = clubs.getValue(offer.buyerId)
        val target = players.getValue(offer.playerId)
        if (target.clubId != sellerId || !canBuyForSale(buyer, target)) return null
        return if (accept) transfer(buyer, target) else copy(declined = declined + offer)
    }

    private fun transfer(buyer: MarketClub, target: MarketPlayer): MarketSimulation {
        val seller = clubs.getValue(target.clubId)
        val usedNumbers = rosters.getValue(buyer.id).map { it.player.number }.toSet()
        val number = target.player.number.takeUnless { it in usedNumbers } ?: (1..99).first { it !in usedNumbers }
        return copy(
            clubs = clubs + (buyer.id to buyer.copy(coins = buyer.coins - target.price)) +
                (seller.id to seller.copy(coins = seller.coins + target.price)),
            players = players + (target.id to target.copy(player = target.player.copy(number = number), clubId = buyer.id))
        )
    }

    companion object {
        fun initialBudget(prestige: Int): Int = listOf(5, 7, 9, 12, 15)[prestige - 1]

        fun create(catalog: KopaCatalog, seasonNumber: Int, includePastIncome: Boolean = true): MarketSimulation {
            require(seasonNumber in 1..CareerRules.maxSeasons && catalog.players.isNotEmpty())
            val firstYear = CareerCalendar.firstSeasonYear
            val opening = CareerCalendar.leagueOpening(firstYear + seasonNumber - 1)
            val players = mutableMapOf<Int, MarketPlayer>()
            val clubs = catalog.teams.associate { team ->
                val squad = catalog.squad(team.id, 0)
                val prestige = MarketRules.prestige(MarketRules.starterRating(squad))
                val roster = squad.team.players.map { original ->
                    (firstYear + 1 until firstYear + seasonNumber).fold(original) { player, year ->
                        CareerRules.agePlayer(player, CareerCalendar.leagueOpening(year))
                    }
                }
                roster.forEach { players[it.id] = MarketPlayer(it, team.id, MarketRules.playerStars(it, opening)) }
                val rating = roster.filter { it.id in squad.lineup }.map { it.rating }.average().roundToInt()
                val coins = initialBudget(prestige) + if (includePastIncome) (seasonNumber - 1) * prestige else 0
                team.id to MarketClub(team.id, rating, prestige, coins)
            }
            return MarketSimulation(clubs, players)
        }
    }
}
