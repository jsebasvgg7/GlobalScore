package me.globalscore.game.career

import kotlin.random.Random
import me.globalscore.game.data.PrototypeTeams
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.domain.*

data class Club(val id: Int, val color: Int, val squad: Squad, val teamId: String? = null, val secondaryColor: Int = color)
data class Fixture(val round: Int, val home: Int, val away: Int, val seed: Int, val cupStage: Int? = null, val kopaStage: Int? = null, val cupLeg: Int? = null) {
    val id: String get() = kopaStage?.let { if (cupLeg == 2) "kopa:$it:return:$home:$away" else "kopa:$it:$home:$away" } ?: cupStage?.let { if (cupLeg == 2) "cup:$it:return:$home:$away" else "cup:$it:$home:$away" } ?: "$round:$home:$away"
    val involvesUser get() = home == 0 || away == 0
}
data class Result(
    val fixtureId: String, val homeGoals: Int, val awayGoals: Int, val userGoals: List<GoalCredit>? = null,
    val homeCredits: List<GoalCredit>? = null, val awayCredits: List<GoalCredit>? = null
) {
    init {
        require(homeGoals in 0..12 && awayGoals in 0..12)
        require(homeCredits == null || homeCredits.size == homeGoals)
        require(awayCredits == null || awayCredits.size == awayGoals)
    }

    fun creditsFor(fixture: Fixture, home: Boolean): List<GoalCredit>? =
        if (home) homeCredits ?: userGoals.takeIf { fixture.home == 0 }
        else awayCredits ?: userGoals.takeIf { fixture.away == 0 }

    companion object {
        fun fromMatch(fixture: Fixture, match: MatchState, userFirst: Boolean = false): Result {
            val mirror = userFirst && fixture.away == 0
            val events = if (match.rulesVersion >= 5) match.events.filter { it.kind == EventKind.GOAL } else null
            fun credits(onHomeSide: Boolean) = events?.filter { it.home == onHomeSide }?.map { requireNotNull(it.goalCredit) }
            return Result(fixture.id, if (mirror) match.awayStats.goals else match.homeStats.goals,
                if (mirror) match.homeStats.goals else match.awayStats.goals,
                homeCredits = credits(!mirror), awayCredits = credits(mirror))
        }
    }
}
data class Season(val id: String, val seed: Int, val clubs: List<Club>, val fixtures: List<Fixture>,
                  val results: List<Result> = emptyList(), val round: Int = 0,
                  val prepared: Squad = clubs[0].squad, val active: MatchState? = null,
                  val revision: Int = 0, val legs: Int = 1, val leagueId: String? = null, val leagueName: String? = null, val cup: CareerCup? = null, val kopa: CareerKopa? = null,
                  val careerId: String = id, val seasonNumber: Int = 1, val nextKopaClubs: List<Club> = emptyList(),
                  val departedPlayers: Map<String, Map<Int, String>> = emptyMap(),
                  val previousMatchDates: Map<String, CareerDate> = emptyMap()) {
    val startYear get() = CareerCalendar.firstSeasonYear + seasonNumber - 1
    val seasonLabel get() = "${startYear % 100}/${(startYear + 1) % 100}"
    val totalRounds: Int get() = 13 * legs
    val leagueFinished: Boolean get() = round == totalRounds
    val finished: Boolean get() = leagueFinished && kopa?.pending == null
    val matchClubs get() = if (next?.kopaStage != null) requireNotNull(kopa).clubs else clubs
    val userClub: Club get() = clubs.first { it.id == 0 }
    val cupRounds: List<CupRound> get() = cup?.rounds(seed).orEmpty()
    val pendingCupRound: CupRound? get() = cupRounds.firstOrNull { it.results.isEmpty() }?.takeIf {
        it.results.isEmpty() && it.fixtures.first().round == round
    }
    internal val parallelKopaDates by lazy { CareerCalendar.parallelKopaDates(startYear, totalRounds) }
    internal val matchDates by lazy { CareerCalendar.schedule(this) }
    internal val nextDomestic: Fixture? get() = pendingCupRound?.fixtures?.firstOrNull { it.involvesUser } ?: nextLeague
    val next: Fixture? get() = nextBy(CareerCalendar::date)
    internal fun nextBy(date: (Season, Fixture) -> CareerDate): Fixture? {
        val continental = kopa?.pending?.fixtures?.firstOrNull { it.involvesUser }
        val domestic = nextDomestic
        return if (kopa?.parallel == true && continental != null && domestic != null &&
            CareerCalendar.order(date(this, continental)) < CareerCalendar.order(date(this, domestic))
        ) continental else domestic ?: continental
    }
    val nextLeague: Fixture? get() = fixtures.firstOrNull { it.round == round && (it.home == 0 || it.away == 0) }
    val cupName get() = "${leagueName?.removeSuffix(" League") ?: "Regional"} Cup"
    val nextRoundLabel get() = next?.takeIf { it.kopaStage != null }?.let { CareerKopa.label(it) } ?: next?.takeIf { it.cupStage != null }?.let(CareerCup.Companion::label) ?: "J${(round + 1).coerceAtMost(totalRounds)}"
    val nextCompetition get() = when { next?.kopaStage != null -> "KOPA League"; next?.cupStage != null -> cupName; else -> leagueName ?: "Liga KOPA" }
    val rival: Squad get() {
        val f = requireNotNull(next)
        return matchClubs.first { it.id == if (f.home == 0) f.away else f.home }.squad
    }
    init {
        require(careerId.isNotBlank() && seasonNumber in 1..CareerRules.maxSeasons)
        require(legs in 1..2 && clubs.size == 14 && clubs.map { it.id }.toSet() == (0..13).toSet())
        require(round in 0..totalRounds && revision >= 0)
        require(fixtures.size == 91 * legs && fixtures.map { it.id }.distinct().size == 91 * legs)
        require(fixtures.all { it.round in 0 until totalRounds && it.home in 0..13 && it.away in 0..13 && it.home != it.away })
        require(fixtures.groupingBy { setOf(it.home, it.away) }.eachCount().let { it.size == 91 && it.values.all { count -> count == legs } })
        if (legs == 2) require(fixtures.filter { it.round < 13 }.all { first -> fixtures.any { it.round == first.round + 13 && it.home == first.away && it.away == first.home } })
        require((0 until totalRounds).all { r -> fixtures.filter { it.round == r }.flatMap { listOf(it.home, it.away) }.sorted() == (0..13).toList() })
        require(results.size == round * 7 && results.map { it.fixtureId }.distinct().size == results.size)
        require(results.map { it.fixtureId }.toSet() == fixtures.filter { it.round < round }.map { it.id }.toSet())
        require(cupRounds.all { stage -> stage.results.isEmpty() || stage.fixtures.first().round <= round })
        require(kopa == null || ((leagueFinished || kopa.parallel) && kopa.leagueWeeks == totalRounds))
        if (kopa != null && !kopa.parallel) require(kopa.pending?.fixtures?.any { it.involvesUser } != false)
        require(prepared.team == userClub.squad.team)
        require(prepared.changes == 0 && prepared.retired.isEmpty())
        val squadIds = prepared.team.players.map { it.id }.toSet()
        val historicalIds = squadIds + departedPlayers[userClub.teamId].orEmpty().keys
        val scoredRounds = results.filter { it.userGoals != null }
        if (scoredRounds.isNotEmpty()) {
            val fixturesById = fixtures.associateBy { it.id }
            scoredRounds.forEach { it.validateUserGoals(fixturesById.getValue(it.fixtureId), historicalIds) }
        }
        (cupRounds.flatMap { it.fixtures.zip(it.results) } + kopa?.rounds().orEmpty().flatMap { it.fixtures.zip(it.results) })
            .forEach { (fixture, result) -> result.score.validateUserGoals(fixture, historicalIds) }
        if (active != null) {
            require(!finished && active.seed == next?.seed)
            if (active.directedShootout || active.penaltyKicksPlayed > 0) {
                require(active.penaltyKicksPlayed <= requireNotNull(penaltyShootout(active)).kicks.size)
            }
            require(active.home.team == prepared.team && active.away.team == rival.team)
            require(active.homeStats.goals == active.events.count { it.home && it.kind == EventKind.GOAL })
            require(active.awayStats.goals == active.events.count { !it.home && it.kind == EventKind.GOAL })
            if (active.rulesVersion >= 5) {
                val rivalIds = active.away.team.players.map { it.id }.toSet()
                active.events.filter { it.kind == EventKind.GOAL }.forEach { event ->
                    val members = if (event.home) squadIds else rivalIds
                    require(requireNotNull(event.goalCredit).belongsTo(members))
                }
            }
        }
    }
}
private fun GoalCredit.belongsTo(ids: Set<Int>) = scorerId in ids && (assistantId == null || assistantId in ids)

private fun Result.validateUserGoals(fixture: Fixture, ids: Set<Int>) {
    val goals = userGoals ?: return
    require(fixture.involvesUser && goals.size == (if (fixture.home == 0) homeGoals else awayGoals))
    require(goals.all { it.belongsTo(ids) })
}

data class CareerBook(
    val seasons: List<Season> = emptyList(), val selectedId: String? = null,
    val markets: Map<String, CareerMarket> = emptyMap(), val marketFormat: Boolean = markets.isNotEmpty(),
    val calendarMarketFormat: Boolean = markets.values.any { it.calendarDate != null } || seasons.any { it.departedPlayers.isNotEmpty() }
) {
    init {
        require(seasons.map { it.id }.distinct().size == seasons.size)
        require(seasons.map { it.careerId to it.seasonNumber }.distinct().size == seasons.size)
        require(selectedId == null || seasons.any { it.id == selectedId })
        require((markets.isEmpty() && !calendarMarketFormat) || marketFormat)
        require(calendarMarketFormat || (markets.values.none { it.calendarDate != null } && seasons.none { it.departedPlayers.isNotEmpty() }))
        require(markets.all { (id, market) ->
            val latest = seasons.filter { it.careerId == id }.maxByOrNull { it.seasonNumber }
            latest != null && latest.userClub.teamId in market.world.clubs &&
                (market.openSeason == null || (latest.finished && latest.seasonNumber == market.openSeason))
        })
    }
    val careers by lazy {
        seasons.asReversed().groupBy { it.careerId }.mapValues { (_, history) ->
            history.sortedByDescending { it.seasonNumber }
        }
    }
    val selected: Season? get() = seasons.firstOrNull { it.id == selectedId }
    fun isLatestSeason(season: Season) = seasons.none { it.careerId == season.careerId && it.seasonNumber > season.seasonNumber }
    val canAdvanceSeason: Boolean get() = selected?.let {
        it.finished && it.seasonNumber < CareerRules.maxSeasons && isLatestSeason(it)
    } == true
    fun update(season: Season) = copy(seasons = seasons.map { if (it.id == season.id) season else it })
}
data class Standing(val club: Club, val played: Int, val won: Int, val drawn: Int, val lost: Int,
                    val goalsFor: Int, val goalsAgainst: Int, val rank: Int = 0) {
    val points: Int get() = won * 3 + drawn
    val difference: Int get() = goalsFor - goalsAgainst
}

object CareerRules {
    const val maxSeasons = 10
    private const val energyRecoveredPerDay = 6

    fun nextSeason(book: CareerBook, catalog: KopaCatalog? = null): CareerBook {
        require(book.canAdvanceSeason)
        val previous = requireNotNull(book.selected)
        val number = previous.seasonNumber + 1
        val seed = Random(previous.seed xor (number * 7919)).nextInt()
        val market = book.markets[previous.careerId]
        require(market == null || market.openSeason == previous.seasonNumber)
        val opening = CareerCalendar.leagueOpening(previous.startYear + 1)
        val prepared = if (market == null) {
            val team = previous.prepared.team.copy(players = previous.prepared.team.players.map { player ->
                val birthDate = catalog?.birthDateFor(player) ?: player.birthDate
                agePlayer(player.copy(birthDate = birthDate), opening)
            })
            fresh(previous.prepared.copy(team = team))
        } else market.squad(requireNotNull(previous.userClub.teamId), previous.prepared)
        val clubs = previous.clubs.map { club ->
            when {
                club.id == 0 -> club.copy(squad = prepared)
                market != null && club.teamId in market.world.clubs -> club.copy(squad = market.squad(requireNotNull(club.teamId), club.squad))
                else -> club
            }
        }
        val draft = Season(
            id = "${previous.careerId}-t$number", seed = seed, clubs = clubs,
            fixtures = calendar(seed, previous.legs), prepared = prepared, legs = previous.legs,
            leagueId = previous.leagueId, leagueName = previous.leagueName,
            cup = if (previous.cup != null || previous.leagueId != null) CareerCup.create(seed) else null,
            careerId = previous.careerId, seasonNumber = number
        )
        val qualifiers = previous.nextKopaClubs.ifEmpty {
            if (catalog != null && previous.leagueId != null) qualifyForKopa(previous, catalog) else emptyList()
        }
        val next = if (qualifiers.isEmpty()) draft else {
            val entrants = qualifiers.map { qualified ->
                clubs.firstOrNull { it.id == qualified.id } ?: if (market != null && qualified.teamId in market.world.clubs) {
                    qualified.copy(squad = market.squad(requireNotNull(qualified.teamId), qualified.squad))
                } else qualified
            }
            val draw = entrants.map { it.id }.shuffled(Random(seed xor 0x4B4F5041))
            draft.copy(kopa = CareerKopa(entrants, draw, draft.totalRounds, parallel = true, twoLegs = true))
        }
        val markets = if (market == null) book.markets else book.markets + (previous.careerId to market.copy(openSeason = null))
        return book.copy(seasons = book.seasons + next, selectedId = next.id, markets = markets)
    }

    fun qualifyForKopa(season: Season, catalog: KopaCatalog, market: CareerMarket? = null): List<Club> {
        require(season.leagueFinished)
        val region = requireNotNull(season.leagueId)
        val local = standings(season).take(CareerKopa.quota(region)).map { it.club }
        return local + CareerKopa.regionalQualifiers(catalog, region, season.seed, market)
    }

    fun agePlayer(player: Player, opening: CareerDate): Player {
        val birthDate = player.birthDate ?: return player
        val age = CareerDate.parseIso(birthDate).ageOn(opening)
        if (age < 0) return player
        val oldRating = player.rating
        val rating = when {
            age < 30 -> maxOf(oldRating, minOf(player.projection, oldRating + if (age <= 25) 2 else 1))
            age <= 31 -> oldRating - 1
            age <= 34 -> oldRating - 2
            else -> oldRating - 3
        }.coerceIn(1, 100)
        val delta = rating - oldRating
        fun adjust(attribute: Int) = (attribute + delta).coerceIn(1, 100)
        return player.copy(
            currentRating = rating,
            attack = adjust(player.attack), control = adjust(player.control), defense = adjust(player.defense),
            keeping = if (player.position == Position.GK) adjust(player.keeping) else player.keeping
        )
    }

    val colors = listOf(0xFFBEA0FF.toInt(), 0xFF80CBC4.toInt(), 0xFFFFC870.toInt(), 0xFFFFA59D.toInt())
    fun create(name: String, color: Int, seed: Int): Season {
        require(name.trim().length in 2..24 && color in colors)
        val names = listOf(name.trim(), "Norte SC", "Ferro Azul", "Lumen", "Atlético Bruma", "Puerto Sol", "Cumbre", "Estrella Sur", "Horizonte", "Distrito FC", "Bosque Unido", "Órbita", "Costa Ámbar", "Valle Real")
        val random = Random(seed)
        val clubs = names.mapIndexed { index, club ->
            Club(index, if (index == 0) color else colors[index % colors.size],
                PrototypeTeams.team(club, if (index == 0) 68 else random.nextInt(63, 75), 1000 * (index + 1)))
        }
        return Season("season-$seed", seed, clubs, calendar(seed))
    }
    fun create(catalog: KopaCatalog, teamId: String, seed: Int): Season {
        val chosen = catalog.team(teamId)
        val teams = listOf(chosen) + catalog.teamsIn(chosen.leagueId).filter { it.id != teamId }
        val clubs = teams.mapIndexed { index, team ->
            Club(index, team.primary, catalog.squad(team.id, 1000 * (index + 1)), team.id, team.secondary)
        }
        return Season("season-$seed", seed, clubs, calendar(seed, 2), legs = 2, leagueId = chosen.leagueId, leagueName = catalog.league(chosen.leagueId).name, cup = CareerCup.create(seed))
    }
    fun calendar(seed: Int, legs: Int = 1): List<Fixture> {
        require(legs in 1..2)
        val random = Random(seed)
        val ring = (0..13).shuffled(random).toMutableList()
        return buildList {
            repeat(13) { round ->
                repeat(7) { pair ->
                    val a = ring[pair]
                    val b = ring[13 - pair]
                    val distance = (a - b + 14) % 14
                    val home = distance in 1..6 || (distance == 7 && a < b)
                    add(if (home) Fixture(round, a, b, random.nextInt()) else Fixture(round, b, a, random.nextInt()))
                }
                ring.add(1, ring.removeAt(13))
            }
            if (legs == 2) addAll(toList().map { Fixture(it.round + 13, it.away, it.home, random.nextInt()) })
        }
    }
    fun startMatch(season: Season, quick: Boolean, quickPlayback: Boolean = false): Season {
        require(!season.finished && season.active == null)
        val state = MatchState(season.prepared, season.rival, requireNotNull(season.next).seed, quickPlayback = quickPlayback)
        return season.copy(active = if (quick) MatchEngine.finish(state) else state,
            revision = season.revision + 1)
    }
    fun fresh(squad: Squad) = squad.copy(energy = squad.team.players.associate { it.id to 100 }, retired = emptySet(), changes = 0)
    fun recordMatchState(season: Season, match: MatchState): Season =
        season.copy(active = match, revision = season.revision + 1)

    fun completeRound(season: Season, expectedRound: Int, match: MatchState): Season {
        if (expectedRound < season.round) return season
        require(expectedRound == season.round && !season.finished)
        require(match.finished && match == season.active)
        val userFixture = requireNotNull(season.next)
        val playedOn = CareerCalendar.date(season, userFixture)
        if (userFixture.kopaStage != null) {
            val tournament = requireNotNull(season.kopa)
            val resolved = tournament.resolve(requireNotNull(tournament.pending), match)
            val completed = if (tournament.parallel) resolved else resolved.advanceWithoutUser()
            val advanced = advanceCupWithoutUser(season.copy(kopa = completed, active = null, revision = season.revision + 1))
            return recoverEnergy(advanced, match.home, playedOn)
        }
        if (userFixture.cupStage != null) {
            val cup = CareerCup.complete(season, requireNotNull(season.pendingCupRound), match)
            val advanced = advanceCupWithoutUser(season.copy(cup = cup, active = null, revision = season.revision + 1))
            return recoverEnergy(advanced, match.home, playedOn)
        }
        val results = season.fixtures.filter { it.round == season.round }.map { fixture ->
            if (fixture == userFixture) {
                Result.fromMatch(fixture, match, userFirst = true)
            } else {
                val home = season.clubs.first { it.id == fixture.home }.squad
                val away = season.clubs.first { it.id == fixture.away }.squad
                val end = MatchEngine.finishAutomatic(MatchState(home, away, fixture.seed))
                Result.fromMatch(fixture, end)
            }
        }
        val advanced = season.copy(results = season.results + results, round = season.round + 1,
            active = null, revision = season.revision + 1)
        return recoverEnergy(advanceCupWithoutUser(advanced), match.home, playedOn)
    }

    private fun recoverEnergy(season: Season, played: Squad, playedOn: CareerDate): Season {
        val next = season.next ?: return season
        val restDays = CareerCalendar.daysBetween(playedOn, CareerCalendar.date(season, next))
        val recovered = played.energy.mapValues { (_, energy) ->
            (energy + restDays * energyRecoveredPerDay).coerceAtMost(100)
        }
        return season.copy(prepared = season.prepared.copy(energy = recovered))
    }

    private fun advanceCupWithoutUser(season: Season): Season {
        var current = season
        while (true) {
            val round = current.pendingCupRound ?: break
            if (round.fixtures.any { it.involvesUser }) break
            current = current.copy(cup = CareerCup.complete(current, round, null))
        }
        var tournament = current.kopa ?: return current
        if (!tournament.parallel) return current
        val domestic = current.nextDomestic?.let { CareerCalendar.order(CareerCalendar.date(current, it)) }
        while (true) {
            val round = tournament.pending ?: break
            if (round.fixtures.any { it.involvesUser }) break
            val date = CareerCalendar.order(CareerCalendar.date(current, round.fixtures.first()))
            if (domestic != null && date >= domestic) break
            tournament = tournament.resolve(round, null)
        }
        return current.copy(kopa = tournament)
    }

    internal fun leagueChampion(season: Season): Club? =
        if (season.leagueFinished) standings(season).singleOrNull { it.rank == 1 }?.club else null

    fun standings(season: Season): List<Standing> {
        val fixtures = season.fixtures.associateBy { it.id }
        val table = season.clubs.map { club ->
            val games = season.results.mapNotNull { result ->
                val f = fixtures.getValue(result.fixtureId)
                when (club.id) { f.home -> result.homeGoals to result.awayGoals; f.away -> result.awayGoals to result.homeGoals; else -> null }
            }
            Standing(club, games.size, games.count { it.first > it.second }, games.count { it.first == it.second }, games.count { it.first < it.second },
                games.sumOf { it.first }, games.sumOf { it.second })
        }.sortedWith(compareByDescending<Standing> { it.points }.thenByDescending { it.difference }.thenByDescending { it.goalsFor }.thenBy { it.club.id })
        var rank = 0
        return table.mapIndexed { index, row ->
            val previous = table.getOrNull(index - 1)
            if (previous == null || previous.points != row.points || previous.difference != row.difference || previous.goalsFor != row.goalsFor) rank = index + 1
            row.copy(rank = rank)
        }
    }
}
