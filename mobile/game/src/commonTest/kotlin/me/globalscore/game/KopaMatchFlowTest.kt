package me.globalscore.game

import kotlin.test.*
import kotlinx.serialization.json.*
import me.globalscore.game.career.*
import me.globalscore.game.domain.*
import me.globalscore.game.ui.KopaHomeAction
import me.globalscore.game.ui.kopaHomeAction

class KopaMatchFlowTest {
    private fun season(legs: Int = 2): Season {
        val original = CareerRules.create("Mi Club", CareerRules.colors.first(), 732)
        return original.copy(fixtures = CareerRules.calendar(original.seed, legs), legs = legs)
    }

    @Test fun homeActionMatchesTheCurrentCareerState() {
        val career = season()
        assertEquals(KopaHomeAction.NEW_CAREER, kopaHomeAction(null))
        assertEquals(KopaHomeAction.CONTINUE_CAREER, kopaHomeAction(career))
        assertEquals(KopaHomeAction.RESUME_MATCH, kopaHomeAction(CareerRules.startMatch(career, quick = false)))
        assertEquals(KopaHomeAction.CONFIRM_RESULT, kopaHomeAction(CareerRules.startMatch(career, quick = true)))
    }

    @Test fun scoreboardKeepsLocalClubFirstWhenTheUserPlaysAway() {
        val season = season()
        val state = MatchState(season.prepared, season.rival, 32, homeStats = Stats(3, 2, 2), awayStats = Stats(2, 1, 1))
        assertEquals(2 to 1, me.globalscore.game.ui.ticketScores(Fixture(0, 0, 1, 32), state))
        assertEquals(1 to 2, me.globalscore.game.ui.ticketScores(Fixture(0, 1, 0, 32), state))
    }

    @Test fun returnLegInvertsEveryFixtureAndCompletesTwentySixRounds() {
        var season = season()
        assertEquals(182, season.fixtures.size)
        (0..13).forEach { club ->
            assertEquals(26, season.fixtures.count { it.home == club || it.away == club })
            assertEquals(13, season.fixtures.count { it.home == club })
        }
        season.fixtures.take(91).forEach { first ->
            assertTrue(season.fixtures.any { it.round == first.round + 13 && it.home == first.away && it.away == first.home })
        }
        repeat(26) {
            assertFalse(season.finished)
            season = CareerRules.startMatch(season, false)
            season = season.copy(active = MatchEngine.finish(requireNotNull(season.active)))
            season = CareerRules.completeRound(season, season.round, requireNotNull(season.active))
        }
        assertTrue(season.finished)
        assertEquals(182, season.results.size)
        assertTrue(CareerRules.standings(season).all { it.played == 26 })
    }

    @Test fun legacySimulationLimitDoesNotPreventSimulatingTheEntireSeason() {
        val current = season()
        val book = CareerBook(listOf(current), current.id)
        val raw = Json.parseToJsonElement(CareerCodec.encode(book)).jsonObject
        val legacySeason = raw.getValue("seasons").jsonArray.single().jsonObject +
            ("simulationsUsed" to JsonPrimitive(15))
        val legacy = JsonObject(raw + ("seasons" to JsonArray(listOf(JsonObject(legacySeason)))))
        var season = assertNotNull(CareerCodec.decode(legacy.toString()).selected)
        assertEquals(current, season)
        repeat(season.totalRounds) {
            val started = CareerRules.startMatch(season, quick = true)
            val result = assertNotNull(started.active)
            assertTrue(result.finished)
            assertFailsWith<IllegalArgumentException> { CareerRules.startMatch(started, quick = true) }
            season = CareerRules.completeRound(started, started.round, result)
            assertEquals(season, CareerRules.completeRound(season, started.round, result))
        }
        assertTrue(season.finished)
        assertEquals(182, season.results.size)
        assertFailsWith<IllegalArgumentException> { CareerRules.startMatch(season, quick = true) }
    }

    @Test fun everyMinutePersistsAndFinishesAtNinetyWithIdenticalSportingOutcome() {
        val season = season()
        val initial = MatchState(season.prepared, season.rival, requireNotNull(season.next).seed)
        var state = initial
        repeat(90) { index ->
            state = MatchEngine.advanceMinute(state)
            assertEquals(index + 1, state.elapsedMinute)
            assertEquals(index == 89, state.finished)
            val book = CareerBook(listOf(season.copy(active = state)), season.id)
            assertEquals(book, CareerCodec.decode(CareerCodec.encode(book)))
        }
        assertEquals(MatchEngine.finish(initial), state)
        assertTrue(state.events.all { it.minute in 0..90 })
    }

    @Test fun versionThreeKeepsItsOriginalPeriodBasedRulesAfterReload() {
        val season = season()
        val initial = MatchState(season.prepared, season.rival, assertNotNull(season.next).seed, rulesVersion = 3)
        val active = generateSequence(initial, MatchEngine::advanceMinute).drop(47).first()
        val book = CareerBook(listOf(season.copy(active = active)), season.id)
        val restored = assertNotNull(CareerCodec.decode(CareerCodec.encode(book)).selected?.active)
        val final = MatchEngine.finish(restored)
        val periodEndings = (1..12).map { it * 90 / 12 }
        assertEquals(3, restored.rulesVersion)
        assertEquals(MatchEngine.finish(initial), final)
        assertTrue(final.events.all { it.minute in periodEndings })
    }

    @Test fun simulatedReturnLegRestoresItsShootoutAndRecordsTheShownWinner() {
        val initial = season(1)
        val cup = CareerCup(listOf(1, 2, 0) + (3..13), twoLegs = true, interleaved = true)
        val first = cup.rounds(initial.seed).first()
        val beforeReturn = initial.copy(
            round = 4,
            results = initial.fixtures.filter { it.round < 4 }.map { Result(it.id, 0, 0) },
            cup = cup.copy(results = first.fixtures.indices.map { first.result(it, 2, 0) })
        )
        val fixture = assertNotNull(beforeReturn.next)
        assertEquals(0, fixture.away)
        assertEquals(2, fixture.cupLeg)
        val match = MatchState(
            beforeReturn.prepared, beforeReturn.rival, fixture.seed, tick = 12,
            awayStats = Stats(2, 2, 2), rulesVersion = 4, quickPlayback = true,
            events = listOf(30, 60).map { MatchEvent(it, false, EventKind.GOAL) }
        )
        assertNull(beforeReturn.penaltyShootout(match.copy(quickPlayback = false)))
        val shootout = assertNotNull(beforeReturn.penaltyShootout(match))
        val partial = beforeReturn.copy(active = match.copy(penaltyKicksPlayed = 3))
        val restored = assertNotNull(CareerCodec.decode(CareerCodec.encode(CareerBook(listOf(partial), partial.id))).selected)
        val active = assertNotNull(restored.active)
        assertEquals(3, active.penaltyKicksPlayed)
        assertEquals(KopaHomeAction.RESUME_MATCH, kopaHomeAction(restored))
        assertEquals(shootout.kicks, restored.penaltyShootout(active)?.kicks)
        assertFailsWith<IllegalArgumentException> { CareerRules.completeRound(restored, restored.round, active) }

        val end = active.copy(penaltyKicksPlayed = shootout.kicks.size)
        val finished = restored.copy(active = end)
        assertEquals(KopaHomeAction.CONFIRM_RESULT, kopaHomeAction(finished))
        val completed = CareerRules.completeRound(finished, restored.round, end)
        val result = completed.cupRounds.flatMap { it.results }.single { it.score.fixtureId == fixture.id }
        assertEquals(if (shootout.userWon) fixture.away else fixture.home, result.penaltiesWinner)
        assertEquals(2 to 0, result.score.homeGoals to result.score.awayGoals)
    }

    @Test fun kopaReturnAndFinalUseTheSameShootoutInBothModes() {
        val base = season()
        val entrants = (0..23).map { base.clubs[it % 14].copy(id = it) }
        var kopa = CareerKopa(entrants, (0..23).toList(), base.totalRounds, parallel = true, twoLegs = true)

        fun advanceWithUserWinning() {
            val round = assertNotNull(kopa.pending)
            val results = round.fixtures.mapIndexed { index, fixture ->
                val home = if (fixture.away == 0) 0 else 2
                val away = if (fixture.away == 0) 2 else 0
                round.knockout?.result(index, home, away) ?: CupResult(Result(fixture.id, home, away))
            }
            kopa = kopa.copy(results = kopa.results + results)
        }

        repeat(6) { advanceWithUserWinning() }
        val finalLeagueResults = base.fixtures.map { Result(it.id, 0, 0) }
        for (target in listOf(6, 9)) {
            while (assertNotNull(kopa.pending).let { it.index < target || it.fixtures.first().cupLeg == 1 }) {
                advanceWithUserWinning()
            }
            val career = base.copy(round = base.totalRounds, results = finalLeagueResults, kopa = kopa)
            val fixture = assertNotNull(career.next)
            assertEquals(target, fixture.kopaStage)
            assertEquals(if (target == 6) 2 else null, fixture.cupLeg)
            val goals = if (target == 6) 2 else 0
            val match = MatchState(career.prepared, career.rival, fixture.seed, tick = 12, rulesVersion = 4,
                quickPlayback = true, awayStats = Stats(goals, goals, goals),
                events = List(goals) { MatchEvent(30 + it, false, EventKind.GOAL) })
            val shootout = assertNotNull(career.penaltyShootout(match))
            val directed = match.copy(quickPlayback = false, directedShootout = true)
            for (mode in listOf(match, directed)) {
                val partial = career.copy(active = mode.copy(penaltyKicksPlayed = 3))
                val restored = assertNotNull(CareerCodec.decode(CareerCodec.encode(CareerBook(listOf(partial), partial.id))).selected)
                val active = assertNotNull(restored.active)
                assertEquals(mode.directedShootout, active.directedShootout)
                assertEquals(KopaHomeAction.RESUME_MATCH, kopaHomeAction(restored))
                assertEquals(shootout.kicks, restored.penaltyShootout(active)?.kicks)
                val end = active.copy(penaltyKicksPlayed = shootout.kicks.size)
                val completed = CareerRules.completeRound(restored.copy(active = end), restored.round, end)
                val expectedWinner = if (shootout.userWon) 0 else listOf(fixture.home, fixture.away).first { it != 0 }
                assertEquals(expectedWinner, completed.kopa?.results?.single { it.score.fixtureId == fixture.id }?.penaltiesWinner)
                if (target == 9) assertEquals(expectedWinner, completed.kopa?.champion?.id)
            }
        }
    }

    @Test fun shootoutAlternatesCurrentPlayersAndContinuesPastFiveWhenTied() {
        val season = season()
        val initial = MatchState(season.prepared, season.rival, 1)
        val substitute = initial.home.bench.first { it.position != Position.GK }
        val outgoing = initial.home.lineup[1]
        val end = MatchEngine.finish(MatchEngine.substitute(initial, 1, substitute.id))
        val examples = (1..100).map { PenaltyShootout.play(end.copy(seed = it)) }
        assertTrue(examples.any { it.kicks.size > 10 })
        assertTrue(examples.any { it.kicks.size < 10 })
        examples.forEach { shootout ->
            shootout.kicks.forEachIndexed { index, kick ->
                assertEquals(index % 2 == 0, kick.userSide)
                assertContains(if (kick.userSide) end.home.lineup else end.away.lineup, kick.playerId)
                if (kick.userSide) assertNotEquals(outgoing, kick.playerId)
            }
            val userScore = shootout.kicks.count { it.userSide && it.scored }
            val rivalScore = shootout.kicks.count { !it.userSide && it.scored }
            assertEquals(userScore > rivalScore, shootout.userWon)
            assertNotEquals(userScore, rivalScore)
        }
    }

    @Test fun legacySingleLegSavesKeepFixturesAndDefaultMissingFields() {
        val season = season(1)
        val book = CareerBook(listOf(season), season.id)
        val raw = Json.parseToJsonElement(CareerCodec.encode(book)).jsonObject
        val oldSeason = raw.getValue("seasons").jsonArray.first().jsonObject
        val old = JsonObject(raw + ("seasons" to JsonArray(listOf(JsonObject(oldSeason - "seasonNumber")))))
        val restored = CareerCodec.decode(old.toString())
        assertEquals(book, restored)
        assertEquals(13, requireNotNull(restored.selected).totalRounds)
    }

    @Test fun legacyActiveWithoutMinuteRestoresAtItsSavedSegment() {
        val season = season(1)
        val active = MatchEngine.advance(MatchState(season.prepared, season.rival, requireNotNull(season.next).seed))
        val raw = Json.parseToJsonElement(CareerCodec.encode(CareerBook(listOf(season.copy(active = active)), season.id))).jsonObject
        val saved = raw.getValue("seasons").jsonArray.first().jsonObject
        val oldActive = JsonObject(saved.getValue("active").jsonObject - "elapsedMinute")
        val old = JsonObject(raw + ("seasons" to JsonArray(listOf(JsonObject(saved + ("active" to oldActive))))))
        assertEquals(active, CareerCodec.decode(old.toString()).selected!!.active)
    }
}
