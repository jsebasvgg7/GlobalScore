package me.globalscore.game

import kotlin.test.*
import kotlinx.serialization.json.*
import me.globalscore.game.career.*
import me.globalscore.game.domain.MatchState

class CareerCalendarTest {
    private fun season(legs: Int): Season {
        val initial = CareerRules.create("Mi Club", CareerRules.colors.first(), 734)
        return initial.copy(legs = legs, fixtures = CareerRules.calendar(initial.seed, legs))
    }

    private fun dayOfWeek(date: CareerDate) = (CareerMonth(date.year, date.month).firstWeekday + date.day - 1) % 7
    private fun order(date: CareerDate) = date.year * 10000 + date.month * 100 + date.day

    @Test fun allTenSeasonsKeepFourDaysBetweenLeagueCupAndKopaIncludingReturnLegs() {
        for (year in 2026..2035) for (legs in 1..2) for (interleaved in listOf(false, true)) {
            val base = season(legs).copy(seasonNumber = year - 2025)
            val entrants = (0..23).map { base.clubs[it % 14].copy(id = it) }
            val career = base.copy(
                cup = CareerCup((0..13).toList(), twoLegs = true, interleaved = interleaved),
                kopa = CareerKopa(entrants, (0..23).toList(), base.totalRounds, parallel = true, twoLegs = true)
            )
            val plan = career.matchDates
            assertEquals(career.totalRounds + 7 + 13, plan.size)
            assertEquals(CareerCalendar.kopaFinal(year), plan.getValue("kopa:9:0"))
            assertEquals(CareerCalendar.leagueOpening(year), plan.getValue("league:0"))
            val ordered = plan.values.sortedBy(::order)
            assertTrue(ordered.zipWithNext().all { (a, b) -> CareerCalendar.daysBetween(a, b) >= 4 },
                "$year/$legs/$interleaved")
        }
    }

    @Test fun existingOctoberScheduleKeepsPlayedAndActiveDatesAndMovesPendingMatches() {
        val base = season(2).copy(seasonNumber = 2)
        val entrants = (0..23).map { base.clubs[it % 14].copy(id = it) }
        val tournament = CareerKopa(entrants, (0..23).toList(), base.totalRounds, parallel = true, twoLegs = true)
        val opener = assertNotNull(tournament.pending)
        val kopa = tournament.copy(results = opener.fixtures.map { CupResult(Result(it.id, 0, 0)) })
        val cupStart = CareerCup(listOf(1, 2, 0) + (3..13), twoLegs = true, interleaved = true)
        val first = cupStart.rounds(base.seed).first()
        val beforeReturn = base.copy(
            round = 4,
            results = base.fixtures.filter { it.round < 4 }.map { Result(it.id, 0, 0) },
            cup = cupStart.copy(results = first.fixtures.indices.map { first.result(it, 1, 0) }),
            kopa = kopa
        )
        val oldNext = assertNotNull(beforeReturn.nextBy(CareerCalendar::previousDate))
        val cupReturn = assertNotNull(beforeReturn.pendingCupRound).fixtures.first { it.involvesUser }
        val continental = assertNotNull(kopa.pending).fixtures.first { it.involvesUser }
        assertEquals(CareerDate(2027, 10, 6), CareerCalendar.previousDate(beforeReturn, continental))
        assertEquals(CareerDate(2027, 10, 7), CareerCalendar.previousDate(beforeReturn, cupReturn))
        assertEquals(continental, oldNext)
        val rivalId = if (oldNext.home == 0) oldNext.away else oldNext.home
        val active = MatchState(beforeReturn.prepared, kopa.clubs.first { it.id == rivalId }.squad, oldNext.seed)
        val oldSeason = beforeReturn.copy(
            previousMatchDates = CareerCalendar.datesToPreserve(beforeReturn, true), active = active
        )
        val encoded = Json.parseToJsonElement(CareerCodec.encode(CareerBook(listOf(oldSeason), base.id))).jsonObject
        val saved = JsonObject(encoded.getValue("seasons").jsonArray.single().jsonObject - "previousMatchDates")
        val legacy = JsonObject(encoded + ("seasons" to JsonArray(listOf(saved))))
        val restored = assertNotNull(CareerCodec.decode(legacy.toString()).selected)
        assertEquals(active, restored.active)
        assertEquals(oldNext, restored.next)
        assertEquals(CareerDate(2027, 10, 6), CareerCalendar.date(restored, oldNext))
        val firstLeg = first.fixtures.first { it.involvesUser }
        assertEquals(CareerCalendar.previousDate(beforeReturn, firstLeg), CareerCalendar.date(restored, firstLeg))
        assertTrue(CareerCalendar.daysBetween(CareerCalendar.date(restored, oldNext), CareerCalendar.date(restored, cupReturn)) >= 4)
        val reloaded = assertNotNull(CareerCodec.decode(CareerCodec.encode(CareerBook(listOf(restored), base.id))).selected)
        assertEquals(restored.matchDates, reloaded.matchDates)
    }

    @Test fun nextSeasonUsesPreviousQualifiersAndPlaysCompetitionsInDateOrder() {
        val base = season(1)
        val entrants = base.clubs.take(5) + (14..32).map { base.clubs[1].copy(id = it) }
        val first = base.copy(round = base.totalRounds, results = base.fixtures.map { Result(it.id, 1, 0) },
            nextKopaClubs = entrants)
        assertNull(first.kopa)
        val book = CareerRules.nextSeason(CareerBook(listOf(first), first.id))
        var current = assertNotNull(CareerCodec.decode(CareerCodec.encode(book)).selected)
        assertEquals(2, current.seasonNumber)
        assertEquals(entrants.map { it.id }.toSet(), current.kopa?.clubs?.map { it.id }?.toSet())
        var lastDay = 0
        var continentalBeforeLeagueEnds = 0
        while (!current.finished) {
            val fixture = assertNotNull(current.next)
            val date = CareerCalendar.date(current, fixture)
            val day = order(date)
            assertTrue(day > lastDay)
            lastDay = day
            if (fixture.kopaStage != null && !current.leagueFinished) continentalBeforeLeagueEnds++
            val started = CareerRules.startMatch(current, quick = true)
            val finished = assertNotNull(started.active)
            current = CareerRules.completeRound(started, started.round, finished)
            current.next?.let { next ->
                val days = CareerCalendar.daysBetween(date, CareerCalendar.date(current, next))
                val expected = finished.home.energy.mapValues { (_, energy) -> (energy + days * 6).coerceAtMost(100) }
                assertEquals(expected, current.prepared.energy)
            }
        }
        assertTrue(continentalBeforeLeagueEnds >= 6)
        assertNotNull(current.kopa?.champion)
    }

    @Test fun leagueOpensInAugustAndEndsInMayForBothFormats() {
        assertEquals(CareerDate(2026, 8, 22), CareerCalendar.leagueOpening(2026))
        assertEquals("14/05/27", CareerCalendar.leagueClosing(2026).shortLabel)
        assertEquals("14 may, 2027", CareerCalendar.leagueClosing(2026).label)
        for (year in 2026..2055) {
            for (rounds in listOf(13, 26)) {
                val dates = (0 until rounds).map { CareerCalendar.leagueDate(it, rounds, year) }
                val opening = dates.first()
                assertEquals(8, opening.month)
                assertTrue(opening.day in 20..26)
                assertEquals(setOf(0, 5, 6), dates.map(::dayOfWeek).toSet())
                assertEquals(CareerCalendar.leagueClosing(year), dates.last())
                assertTrue(dates.last().day in 14..23)
                assertTrue(dates.zipWithNext().all { (before, after) -> order(before) < order(after) })
            }
        }
    }

    @Test fun kopaHasTenDistinctDatesAndFinalIsTheLastSaturdayOfMay() {
        assertEquals(CareerDate(2027, 5, 29), CareerCalendar.kopaFinal(2026))
        for (year in 2026..2055) {
            val dates = (0..9).map { CareerCalendar.kopaDate(it, year) }
            assertTrue(dates.all { it.month == 5 && it.year == year + 1 })
            assertTrue(order(dates.first()) > order(CareerDate(year + 1, 5, 14)))
            assertTrue(dates.zipWithNext().all { (before, after) -> before.day < after.day })
            val final = dates.last()
            assertEquals(6, dayOfWeek(final))
            assertTrue(final.day + 7 > 31)
            assertEquals(CareerCalendar.kopaFinal(year), final)
        }
    }

    @Test fun cupDatesFallBetweenTheAdjacentLeagueMatches() {
        val season = season(2)
        val cupRounds = listOf(3, 6, 9, 12)
        cupRounds.forEachIndexed { stage, round ->
            val date = CareerCalendar.date(season, Fixture(round, 0, 1, 123, cupStage = stage))
            assertTrue(order(date) > order(CareerCalendar.leagueDate(round - 1, season.totalRounds)))
            assertTrue(order(date) < order(CareerCalendar.leagueDate(round, season.totalRounds)))
        }
    }

    @Test fun bothCupLegsAreScheduledInOrderBeforeTheSameLeagueRound() {
        val seedSeason = season(2)
        val initial = seedSeason.copy(cup = CareerCup(listOf(1, 2, 0) + (3..13), twoLegs = true))
        val matches = initial.cupRounds.map { round -> round.fixtures.first { it.involvesUser } }
        assertEquals(2, matches.size)
        val before = CareerCalendar.date(initial, initial.fixtures.first { it.round == 2 })
        val dates = matches.map { CareerCalendar.date(initial, it) }
        val after = CareerCalendar.date(initial, initial.fixtures.first { it.round == 3 })
        assertTrue((listOf(before) + dates + after).zipWithNext().all { (a, b) -> order(a) < order(b) })
        dates.zip(matches).forEach { (date, fixture) ->
            assertTrue(fixture in CareerCalendar.fixtures(initial, CareerMonth(date.year, date.month), pendingOnly = true))
        }
    }

    @Test fun calendarShowsTheNextKopaMatchAfterACompletedLeague() {
        val initial = season(2)
        val results = initial.fixtures.map { Result(it.id, 1, 0) }
        val finalists = (0..23).map { id -> initial.clubs[id % 14].copy(id = id) }
        val tournament = CareerKopa(finalists, (0..23).toList(), initial.totalRounds)
        val season = initial.copy(round = initial.totalRounds, results = results, kopa = tournament)
        val month = CareerCalendar.currentMonth(season)
        assertEquals(CareerMonth(2027, 5), month)
        val fixtures = CareerCalendar.fixtures(season, month, pendingOnly = true)
        assertEquals(4, fixtures.size)
        assertEquals(season.next, fixtures.first())
        assertEquals(CareerDate(2027, 5, 18), CareerCalendar.date(season, fixtures.first()))
    }

    @Test fun playedCardsUseSavedHomeAwayScoresAndKeepShootoutWinners() {
        val initial = season(2)
        val awayMatch = initial.fixtures.first { it.away == 0 }
        val leagueResults = initial.fixtures.map { Result(it.id, 3, 1) }

        val cup = CareerCup(listOf(1, 2, 0) + (3..13))
        val cupFixtures = cup.rounds(initial.seed).first().fixtures
        val cupScores = cupFixtures.map { fixture -> CupResult(Result(fixture.id, 1, 1), fixture.home) }
        val clubs = (0..23).map { id -> initial.clubs[id % 14].copy(id = id) }
        var kopa = CareerKopa(clubs, (0..23).toList(), initial.totalRounds)
        while (kopa.pending != null) {
            val phase = assertNotNull(kopa.pending)
            kopa = kopa.copy(results = kopa.results + phase.fixtures.map { fixture ->
                if (phase.index >= 6) CupResult(Result(fixture.id, 2, 2), fixture.home)
                else CupResult(Result(fixture.id, 3, 1))
            })
        }
        val saved = initial.copy(round = initial.totalRounds, results = leagueResults, cup = cup.copy(results = cupScores), kopa = kopa)
        val restored = assertNotNull(CareerCodec.decode(CareerCodec.encode(CareerBook(listOf(saved), saved.id))).selected)
        val results = CareerCalendar.results(restored)
        val month = CareerCalendar.date(restored, awayMatch).let { CareerMonth(it.year, it.month) }
        assertTrue(awayMatch in CareerCalendar.fixtures(restored, month))
        assertFalse(awayMatch in CareerCalendar.fixtures(restored, month, pendingOnly = true))
        assertEquals(CupResult(Result(awayMatch.id, 3, 1)), results[awayMatch.id])
        assertEquals(cupScores.first(), results[cupFixtures.first().id])
        val final = kopa.rounds().last().fixtures.single()
        assertEquals(CupResult(Result(final.id, 2, 2), 0), results[final.id])
    }

    @Test fun sundayFirstGridHandlesFiveAndSixWeekMonths() {
        val december = CareerMonth(2026, 12)
        assertEquals(2, december.firstWeekday)
        assertEquals(35, december.cells.size)
        assertEquals(listOf(null, null, 1, 2, 3, 4, 5), december.cells.take(7))
        assertEquals((1..31).toList(), december.cells.filterNotNull())
        assertEquals(42, CareerMonth(2026, 8).cells.size)
        assertEquals(0, CareerMonth(2026, 11).firstWeekday)
    }

    @Test fun monthsAndLeapYearsAreConsistent() {
        assertEquals(CareerMonth(2027, 1), CareerMonth(2026, 12).shifted(1))
        assertEquals(CareerMonth(2026, 12), CareerMonth(2027, 1).shifted(-1))
        assertEquals(29, CareerCalendar.daysInMonth(2028, 2))
        assertEquals(28, CareerCalendar.daysInMonth(2100, 2))
        assertEquals(29, CareerCalendar.daysInMonth(2000, 2))
        assertFails { CareerDate(2027, 2, 29) }
    }

    @Test fun fixturesUseExistingScheduleWithoutChangingLegacyOrReturnLegCareers() {
        listOf(1, 2).forEach { legs ->
            val season = season(legs)
            val original = CareerCodec.encode(CareerBook(listOf(season), season.id))
            val fixtures = (0..9).flatMap { offset -> CareerCalendar.fixtures(season, CareerMonth(2026, 8).shifted(offset)) }
            assertEquals(13 * legs, fixtures.size)
            assertEquals(season.fixtures.filter { it.home == 0 || it.away == 0 }.sortedBy { it.round }, fixtures)
            assertEquals(original, CareerCodec.encode(CareerBook(listOf(season), season.id)))
            assertEquals(CareerMonth(2026, 8), CareerCalendar.currentMonth(season))
            assertTrue(CareerCalendar.fixtures(season, CareerMonth(2026, 7), true).isEmpty())
        }
    }
    @Test fun pendingMatchesFollowProgressAndFinishedSeasonsHaveNone() {
        var season = season(2)
        repeat(7) {
            season = CareerRules.startMatch(season, false)
            season = season.copy(active = me.globalscore.game.domain.MatchEngine.finish(requireNotNull(season.active)))
            season = CareerRules.completeRound(season, season.round, requireNotNull(season.active))
        }
        val upcoming = assertNotNull(season.next)
        val nextDate = CareerCalendar.date(season, upcoming)
        val month = CareerMonth(nextDate.year, nextDate.month)
        assertEquals(month, CareerCalendar.currentMonth(season))
        val pending = CareerCalendar.fixtures(season, month, true)
        assertEquals(upcoming, pending.first())
        val history = CareerCalendar.fixtures(season, month)
        assertEquals(history.filter { it.round >= season.round }, pending)
        while (!season.finished) {
            season = CareerRules.startMatch(season, false)
            season = season.copy(active = me.globalscore.game.domain.MatchEngine.finish(requireNotNull(season.active)))
            season = CareerRules.completeRound(season, season.round, requireNotNull(season.active))
        }
        assertEquals(CareerMonth(2027, 5), CareerCalendar.currentMonth(season))
        assertTrue(CareerCalendar.fixtures(season, CareerMonth(2027, 5), true).isEmpty())
    }

}
