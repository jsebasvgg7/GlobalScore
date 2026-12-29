package me.globalscore.game.career

import kotlinx.serialization.json.*
import me.globalscore.game.domain.*

class IncompatibleCareer : IllegalArgumentException("El guardado pertenece a otra versión. Se conserva sin sobrescribir.")

object CareerCodec {
    private fun obj(vararg fields: Pair<String, JsonElement>) = JsonObject(mapOf(*fields))
    private fun n(value: Number) = JsonPrimitive(value)
    private fun s(value: String) = JsonPrimitive(value)
    private fun JsonObject.i(key: String) = getValue(key).jsonPrimitive.int
    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.arr(key: String) = getValue(key).jsonArray
    private fun player(p: Player) = obj("id" to n(p.id), "name" to s(p.name), "number" to n(p.number), "position" to s(p.position.name),
        "attack" to n(p.attack), "control" to n(p.control), "defense" to n(p.defense), "keeping" to n(p.keeping),
        "baseRating" to n(p.baseRating), "currentRating" to n(p.currentRating), "projection" to n(p.projection), "birthDate" to (p.birthDate?.let(::s) ?: JsonNull),
        "catalogId" to (p.catalogId?.let(::s) ?: JsonNull))
    private fun readPlayer(o: JsonObject): Player {
        val original = Player(o.i("id"), o.text("name"), o.i("number"), Position.valueOf(o.text("position")), o.i("attack"), o.i("control"), o.i("defense"), o.i("keeping"))
        val base = o["baseRating"]?.jsonPrimitive?.int ?: original.rating
        return original.copy(baseRating = base, currentRating = o["currentRating"]?.jsonPrimitive?.int ?: base,
            projection = o["projection"]?.jsonPrimitive?.int ?: base, catalogId = o["catalogId"]?.jsonPrimitive?.contentOrNull,
            birthDate = o["birthDate"]?.jsonPrimitive?.contentOrNull?.also { CareerDate.parseIso(it) })
    }
    private fun squad(sq: Squad) = obj("team" to buildJsonObject {
            put("name", sq.team.name)
            put("players", JsonArray(sq.team.players.map(::player)))
            if (sq.team.transferRoster) put("transferRoster", true)
        },
        "lineup" to JsonArray(sq.lineup.map(::n)), "formation" to s(sq.formation.name), "tactic" to s(sq.tactic.name),
        "energy" to JsonObject(sq.energy.mapKeys { it.key.toString() }.mapValues { n(it.value) }),
        "retired" to JsonArray(sq.retired.map(::n)), "changes" to n(sq.changes), "playerOrder" to JsonArray(sq.playerOrder.map(::n)))
    private fun readSquad(o: JsonObject): Squad {
        val team = o.getValue("team").jsonObject
        val members = team.arr("players").map { readPlayer(it.jsonObject) }
        return Squad(Team(team.text("name"), members, team["transferRoster"]?.jsonPrimitive?.boolean ?: false),
            o.arr("lineup").map { it.jsonPrimitive.int }, Formation.valueOf(o.text("formation")), Tactic.valueOf(o.text("tactic")),
            o.getValue("energy").jsonObject.map { it.key.toInt() to it.value.jsonPrimitive.int }.toMap(),
            o.arr("retired").map { it.jsonPrimitive.int }.toSet(), o.i("changes"),
            o["playerOrder"]?.jsonArray?.map { it.jsonPrimitive.int } ?: members.map { it.id })
    }
    private fun stats(st: Stats) = JsonArray(listOf(n(st.shots), n(st.onTarget), n(st.goals)))
    private fun readStats(e: JsonElement): Stats {
        val a = e.jsonArray.map { it.jsonPrimitive.int }
        require(a.size == 3)
        return Stats(a[0], a[1], a[2])
    }
    private fun credit(goal: GoalCredit) = obj("scorer" to n(goal.scorerId), "assistant" to (goal.assistantId?.let(::n) ?: JsonNull))
    private fun readCredit(o: JsonObject) = GoalCredit(o.i("scorer"), o["assistant"]?.jsonPrimitive?.intOrNull)

    private fun match(m: MatchState) = obj("home" to squad(m.home), "away" to squad(m.away), "seed" to n(m.seed), "tick" to n(m.tick), "elapsedMinute" to n(m.elapsedMinute),
        "homeStats" to stats(m.homeStats), "awayStats" to stats(m.awayStats), "possession" to n(m.possessionSum), "rulesVersion" to n(m.rulesVersion),
        "events" to JsonArray(m.events.map { obj("minute" to n(it.minute), "home" to JsonPrimitive(it.home), "kind" to s(it.kind.name), "player" to s(it.player), "outgoingPlayer" to s(it.outgoingPlayer),
            "goalCredit" to (it.goalCredit?.let(::credit) ?: JsonNull)) })).let {
        when {
            m.quickPlayback -> JsonObject(it + mapOf(
                "quickPlayback" to JsonPrimitive(true), "penaltyKicksPlayed" to n(m.penaltyKicksPlayed)
            ))
            m.directedShootout -> JsonObject(it + mapOf(
                "directedShootout" to JsonPrimitive(true), "penaltyKicksPlayed" to n(m.penaltyKicksPlayed)
            ))
            else -> it
        }
    }
    private fun readMatch(o: JsonObject): MatchState {
        val possession = o.getValue("possession").jsonPrimitive.double
        require(possession.isFinite() && possession >= 0 && possession <= o.i("tick"))
        return MatchState(readSquad(o.getValue("home").jsonObject), readSquad(o.getValue("away").jsonObject), o.i("seed"), o.i("tick"),
            readStats(o.getValue("homeStats")), readStats(o.getValue("awayStats")), possession,
            o.arr("events").map { val e = it.jsonObject
                require(e.i("minute") in 0..(o["elapsedMinute"]?.jsonPrimitive?.int ?: (o.i("tick") * 90 / 12)))
                MatchEvent(e.i("minute"), e.getValue("home").jsonPrimitive.boolean, EventKind.valueOf(e.text("kind")), e.text("player"), e["outgoingPlayer"]?.jsonPrimitive?.content ?: "",
                    e["goalCredit"]?.takeUnless { it == JsonNull }?.jsonObject?.let(::readCredit)) },
            o["rulesVersion"]?.jsonPrimitive?.int ?: 2, o["elapsedMinute"]?.jsonPrimitive?.int ?: (o.i("tick") * 90 / 12),
            o["quickPlayback"]?.jsonPrimitive?.booleanOrNull ?: false, o["penaltyKicksPlayed"]?.jsonPrimitive?.intOrNull ?: 0,
            o["directedShootout"]?.jsonPrimitive?.booleanOrNull ?: false)
    }
    private fun club(club: Club) = obj(
        "id" to n(club.id), "color" to n(club.color), "squad" to squad(club.squad),
        "teamId" to (club.teamId?.let(::s) ?: JsonNull), "secondaryColor" to n(club.secondaryColor)
    )
    private fun readClub(c: JsonObject) = Club(c.i("id"), c.i("color"), readSquad(c.getValue("squad").jsonObject),
        c["teamId"]?.jsonPrimitive?.contentOrNull, c["secondaryColor"]?.jsonPrimitive?.int ?: c.i("color"))
    private fun result(score: Result) = JsonObject(buildMap {
        put("id", s(score.fixtureId))
        put("home", n(score.homeGoals))
        put("away", n(score.awayGoals))
        score.userGoals?.let { put("userGoals", JsonArray(it.map(::credit))) }
        score.homeCredits?.let { put("homeCredits", JsonArray(it.map(::credit))) }
        score.awayCredits?.let { put("awayCredits", JsonArray(it.map(::credit))) }
    })
    private fun readResult(o: JsonObject): Result {
        fun credits(key: String) = o[key]?.jsonArray?.map { readCredit(it.jsonObject) }
        return Result(o.text("id"), o.i("home"), o.i("away"), credits("userGoals"), credits("homeCredits"), credits("awayCredits"))
    }
    private fun cupResult(record: CupResult) =
        JsonObject(result(record.score) + ("penaltiesWinner" to (record.penaltiesWinner?.let(::n) ?: JsonNull)))
    private fun readCupResult(result: JsonObject) = CupResult(readResult(result), result["penaltiesWinner"]?.jsonPrimitive?.intOrNull)
    private fun season(c: Season) = obj("id" to s(c.id), "seed" to n(c.seed), "round" to n(c.round), "revision" to n(c.revision), "legs" to n(c.legs),
        "careerId" to s(c.careerId), "seasonNumber" to n(c.seasonNumber),
        "previousMatchDates" to JsonObject(c.previousMatchDates.mapValues { (_, value) -> date(value) }),
        "leagueId" to (c.leagueId?.let(::s) ?: JsonNull), "leagueName" to (c.leagueName?.let(::s) ?: JsonNull),
        "clubs" to JsonArray(c.clubs.map(::club)),
        "fixtures" to JsonArray(c.fixtures.map { obj("round" to n(it.round), "home" to n(it.home), "away" to n(it.away), "seed" to n(it.seed)) }),
        "results" to JsonArray(c.results.map(::result)),
        "cup" to (c.cup?.let { cup ->
            obj("draw" to JsonArray(cup.draw.map(::n)), "results" to JsonArray(cup.results.map(::cupResult)), "twoLegs" to JsonPrimitive(cup.twoLegs), "interleaved" to JsonPrimitive(cup.interleaved))
        } ?: JsonNull),
        "nextKopaClubs" to JsonArray(c.nextKopaClubs.map(::club)),
        "kopa" to (c.kopa?.let { kopa ->
            obj("clubs" to JsonArray(kopa.clubs.map(::club)), "draw" to JsonArray(kopa.draw.map(::n)),
                "weeks" to n(kopa.leagueWeeks), "parallel" to JsonPrimitive(kopa.parallel), "twoLegs" to JsonPrimitive(kopa.twoLegs), "results" to JsonArray(kopa.results.map(::cupResult)))
        } ?: JsonNull),
        "prepared" to squad(c.prepared), "active" to (c.active?.let(::match) ?: JsonNull)).let { encoded ->
            if (c.departedPlayers.isEmpty()) encoded else JsonObject(encoded + ("departedPlayers" to
                JsonObject(c.departedPlayers.mapValues { (_, players) ->
                    JsonObject(players.mapKeys { it.key.toString() }.mapValues { s(it.value) })
                })))
        }
    private fun readSeason(o: JsonObject): Season {
        val active = o["active"]?.takeUnless { it == JsonNull }?.jsonObject?.let(::readMatch)
        val previousDates = o["previousMatchDates"]?.jsonObject
            ?.mapValues { (_, value) -> requireNotNull(readDate(value)) }
        val season = Season(o.text("id"), o.i("seed"),
            o.arr("clubs").map { readClub(it.jsonObject) },
            o.arr("fixtures").map { val f = it.jsonObject; Fixture(f.i("round"), f.i("home"), f.i("away"), f.i("seed")) },
            o.arr("results").map { readResult(it.jsonObject) },
            o.i("round"), readSquad(o.getValue("prepared").jsonObject), active.takeIf { previousDates != null }, o.i("revision"), o.i("legs"), o["leagueId"]?.jsonPrimitive?.contentOrNull, o["leagueName"]?.jsonPrimitive?.contentOrNull,
            o["cup"]?.takeUnless { it == JsonNull }?.jsonObject?.let { cup ->
                val scores = cup.arr("results").map { readCupResult(it.jsonObject) }
                val canUpgrade = scores.isEmpty() && (o.i("round") < 3 ||
                    (o.i("round") == 3 && o["active"]?.let { it == JsonNull } != false))
                CareerCup(cup.arr("draw").map { it.jsonPrimitive.int }, scores,
                    cup["twoLegs"]?.jsonPrimitive?.boolean ?: canUpgrade,
                    cup["interleaved"]?.jsonPrimitive?.boolean ?: canUpgrade)
            },
            o["kopa"]?.takeUnless { it == JsonNull }?.jsonObject?.let { kopa ->
                val scores = kopa.arr("results").map { readCupResult(it.jsonObject) }
                val parallel = kopa["parallel"]?.jsonPrimitive?.boolean ?: false
                val canUpgrade = parallel && (scores.size < 72 || scores.size == 72 && o["active"]?.let { it == JsonNull } != false)
                CareerKopa(kopa.arr("clubs").map { readClub(it.jsonObject) }, kopa.arr("draw").map { it.jsonPrimitive.int },
                    kopa.i("weeks"), scores, parallel, kopa["twoLegs"]?.jsonPrimitive?.boolean ?: canUpgrade)
            },
            o["careerId"]?.jsonPrimitive?.contentOrNull ?: o.text("id"), o["seasonNumber"]?.jsonPrimitive?.int ?: 1,
            o["nextKopaClubs"]?.jsonArray?.map { readClub(it.jsonObject) }.orEmpty(),
            o["departedPlayers"]?.jsonObject?.mapValues { (_, entries) ->
                entries.jsonObject.mapKeys { it.key.toInt() }.mapValues { it.value.jsonPrimitive.content }
            }.orEmpty(), previousDates.orEmpty())
        return if (previousDates != null) season else season.copy(
            active = active,
            previousMatchDates = CareerCalendar.datesToPreserve(season, active != null)
        )
    }

    private fun date(date: CareerDate?) = date?.let { JsonArray(listOf(n(it.year), n(it.month), n(it.day))) } ?: JsonNull
    private fun readDate(value: JsonElement?): CareerDate? = value?.takeUnless { it == JsonNull }?.jsonArray?.let {
        require(it.size == 3)
        CareerDate(it[0].jsonPrimitive.int, it[1].jsonPrimitive.int, it[2].jsonPrimitive.int)
    }

    private fun market(market: CareerMarket) = obj(
        "date" to date(market.calendarDate),
        "window" to date(market.windowStart),
        "open" to (market.openSeason?.let(::n) ?: JsonNull),
        "clubs" to JsonArray(market.world.clubs.values.map { club ->
            obj("id" to s(club.id), "rating" to n(club.rating), "prestige" to n(club.prestige), "coins" to n(club.coins))
        }),
        "players" to JsonArray(market.world.players.values.map { entry ->
            obj("club" to s(entry.clubId), "price" to n(entry.price), "player" to player(entry.player))
        }),
        "offersGenerated" to JsonPrimitive(market.offersGenerated),
        "rivalsProcessed" to JsonPrimitive(market.rivalsProcessed),
        "incomingOffers" to JsonArray(market.incomingOffers.map { entry ->
            obj("buyer" to s(entry.buyerId), "player" to n(entry.playerId), "name" to s(entry.playerName),
                "price" to n(entry.price), "window" to date(entry.window), "status" to s(entry.status.name),
                "rating" to (entry.rating?.let(::n) ?: JsonNull))
        }),
        "transfers" to JsonArray(market.transfers.map { entry ->
            obj("name" to s(entry.playerName), "club" to s(entry.clubId), "price" to n(entry.price),
                "date" to date(entry.date), "sale" to JsonPrimitive(entry.sale),
                "rating" to (entry.rating?.let(::n) ?: JsonNull), "position" to (entry.position?.name?.let(::s) ?: JsonNull))
        }),
        "ledger" to JsonArray(market.ledger.map { entry ->
            obj("player" to n(entry.playerId), "seller" to s(entry.sellerId), "price" to n(entry.price), "success" to JsonPrimitive(entry.succeeded),
                "date" to date(entry.date), "rating" to (entry.rating?.let(::n) ?: JsonNull))
        })
    )

    private fun readMarket(o: JsonObject, buyer: String): CareerMarket {
        val clubs = o.arr("clubs").map {
            val club = it.jsonObject
            MarketClub(club.text("id"), club.i("rating"), club.i("prestige"), club.i("coins")).also { value ->
                require(value.rating in 1..100 && value.prestige in 1..5 && value.coins >= 0)
            }
        }
        val players = o.arr("players").map {
            val entry = it.jsonObject
            MarketPlayer(readPlayer(entry.getValue("player").jsonObject), entry.text("club"), entry.i("price"))
        }
        val ledger = o.arr("ledger").map {
            val entry = it.jsonObject
            CareerMarketAttempt(entry.i("player"), entry.text("seller"), entry.i("price"), entry.getValue("success").jsonPrimitive.boolean,
                readDate(entry["date"]), entry["rating"]?.jsonPrimitive?.intOrNull)
        }
        val byId = clubs.associateBy { it.id }
        val playerMap = players.associateBy { it.id }
        require(clubs.size == byId.size && buyer in byId && players.size == playerMap.size)
        require(players.all { it.clubId in byId && it.price in 1..5 })
        require(ledger.all { it.playerId in playerMap && it.sellerId in byId && it.price in 1..5 })
        require(ledger.map { it.playerId }.distinct().size == ledger.size)
        val offers = o["incomingOffers"]?.jsonArray.orEmpty().map {
            val entry = it.jsonObject
            CareerIncomingOffer(entry.text("buyer"), entry.i("player"), entry.text("name"), entry.i("price"),
                requireNotNull(readDate(entry["window"])), IncomingOfferStatus.valueOf(entry.text("status")),
                entry["rating"]?.jsonPrimitive?.intOrNull)
        }
        require(offers.all { it.buyerId != buyer && it.buyerId in byId && it.price in 1..5 && it.playerName.isNotBlank() })
        require(offers.map { it.window to it.playerId }.distinct().size == offers.size)
        val transfers = o["transfers"]?.jsonArray?.map {
            val entry = it.jsonObject
            CareerTransfer(entry.text("name"), entry.text("club"), entry.i("price"), readDate(entry["date"]),
                entry.getValue("sale").jsonPrimitive.boolean, entry["rating"]?.jsonPrimitive?.intOrNull,
                entry["position"]?.jsonPrimitive?.contentOrNull?.let(Position::valueOf))
        } ?: ledger.filter { it.succeeded }.map {
            CareerTransfer(playerMap.getValue(it.playerId).player.name, it.sellerId, it.price, date = null, sale = false)
        }
        require(transfers.all { it.clubId != buyer && it.clubId in byId && it.price in 1..5 && it.playerName.isNotBlank() })
        return CareerMarket(
            MarketSimulation(byId, playerMap, ledger.map { MarketOffer(buyer, it.playerId) }.toSet()),
            o["open"]?.jsonPrimitive?.intOrNull, ledger, readDate(o["date"]), readDate(o["window"]),
            transfers, offers, o["offersGenerated"]?.jsonPrimitive?.booleanOrNull ?: false,
            o["rivalsProcessed"]?.jsonPrimitive?.booleanOrNull ?: (readDate(o["window"]) != null)
        )
    }

    fun encode(book: CareerBook): String = buildJsonObject {
        put("schema", if (book.calendarMarketFormat) 3 else if (book.marketFormat) 2 else 1)
        put("engine", MatchEngine.VERSION)
        put("selected", book.selectedId?.let(::s) ?: JsonNull)
        put("seasons", JsonArray(book.seasons.map(::season)))
        if (book.marketFormat) put("markets", JsonObject(book.markets.mapValues { (_, value) -> market(value) }))
    }.toString()

    fun decode(text: String): CareerBook {
        require(text.length <= 8_000_000)
        val o = Json.parseToJsonElement(text).jsonObject
        val schema = o.i("schema")
        if (schema !in 1..3 || o.i("engine") !in 2..MatchEngine.VERSION) throw IncompatibleCareer()
        val seasons = o.arr("seasons").map { readSeason(it.jsonObject) }
        val markets = if (schema >= 2) o.getValue("markets").jsonObject.mapValues { (id, value) ->
            val buyer = seasons.first { it.careerId == id }.userClub.teamId
            readMarket(value.jsonObject, requireNotNull(buyer))
        } else emptyMap()
        return CareerBook(seasons, o["selected"].takeUnless { it == JsonNull }?.jsonPrimitive?.content, markets, schema >= 2, schema == 3)
    }
}

data class LoadedCareer(val book: CareerBook, val recovered: Boolean = false)
interface CareerStore {
    suspend fun load(): LoadedCareer
    suspend fun save(book: CareerBook)
}
