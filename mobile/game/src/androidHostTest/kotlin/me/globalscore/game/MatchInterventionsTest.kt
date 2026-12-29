package me.globalscore.game

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import me.globalscore.game.career.CareerBook
import me.globalscore.game.career.CareerCodec
import me.globalscore.game.career.CareerCup
import me.globalscore.game.career.CareerRules
import me.globalscore.game.career.CareerStore
import me.globalscore.game.career.LoadedCareer
import me.globalscore.game.career.Result
import me.globalscore.game.career.penaltyShootout
import me.globalscore.game.domain.MatchEngine
import me.globalscore.game.domain.MatchState
import me.globalscore.game.domain.Tactic
import me.globalscore.game.presentation.GamePage
import me.globalscore.game.presentation.MatchController

class MatchInterventionsTest {
    @Test fun directedMatchOpensInterventionsAtHalftimeAndCanResumeAfterReload() = runBlocking {
        val initial = CareerRules.create("Mi Club", CareerRules.colors.first(), 841)
        val started = CareerRules.startMatch(initial, quick = false)
        val minute44 = generateSequence(requireNotNull(started.active), MatchEngine::advanceMinute).drop(44).first()
        var saved = CareerCodec.encode(CareerBook(listOf(started.copy(active = minute44)), initial.id))
        val storage = object : CareerStore {
            override suspend fun load() = LoadedCareer(CareerCodec.decode(saved))
            override suspend fun save(book: CareerBook) { saved = CareerCodec.encode(book) }
        }
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val controller = MatchController(scope)
            controller.setForeground(true)
            controller.initialize(storage)
            withTimeout(3000) { while (!controller.ready || controller.busy) delay(1) }
            controller.openCareerFromHome(initial.id) {}
            controller.togglePause()
            withTimeout(3000) { while (controller.season?.active?.elapsedMinute != 45 || controller.busy) delay(1) }
            assertTrue(controller.paused)

            val recovered = MatchController(scope)
            recovered.setForeground(true)
            recovered.initialize(storage)
            withTimeout(3000) { while (!recovered.ready || recovered.busy) delay(1) }
            assertEquals(GamePage.HOME, recovered.page)
            assertEquals(null, recovered.match)
            recovered.openCareerFromHome(initial.id) {}
            assertEquals(45, recovered.match?.elapsedMinute)
            assertTrue(recovered.paused)
            recovered.toggleInterventions()
            withTimeout(3000) { while (requireNotNull(recovered.match).elapsedMinute <= 45) delay(1) }
            assertFalse(recovered.paused)
        } finally {
            scope.cancel()
        }
    }

    @Test fun directedCupShootoutResumesAfterSavedKickAndUsesTheFinalLineup() = runBlocking {
        val (career, beforeWhistle) = (1..100).firstNotNullOf { seed ->
            val base = CareerRules.create("Mi Club", CareerRules.colors.first(), seed)
            val season = base.copy(round = 3, cup = CareerCup(listOf(1, 2, 0) + (3..13)),
                results = base.fixtures.filter { it.round < 3 }.map { Result(it.id, 0, 0) })
            val fixture = assertNotNull(season.next)
            val at89 = MatchState(season.prepared, season.rival, fixture.seed, tick = 11,
                elapsedMinute = 89, rulesVersion = 4)
            val outgoing = at89.home.team.player(at89.home.lineup.last())
            val replacement = at89.home.team.players.filter { it.position == outgoing.position && it.id !in at89.home.lineup }
                .maxBy { it.attack }
            val substituted = MatchEngine.substitute(at89, at89.home.lineup.lastIndex, replacement.id)
            val finished = MatchEngine.advanceMinute(substituted).copy(directedShootout = true)
            val shootout = season.penaltyShootout(finished)
            if (shootout?.kicks?.any { it.userSide && it.playerId == replacement.id } == true) season to substituted else null
        }
        val fixture = assertNotNull(career.next)
        val prepared = career.copy(active = beforeWhistle)
        var saved = CareerCodec.encode(CareerBook(listOf(prepared), career.id))
        val storage = object : CareerStore {
            override suspend fun load() = LoadedCareer(CareerCodec.decode(saved))
            override suspend fun save(book: CareerBook) { saved = CareerCodec.encode(book) }
        }
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val controller = MatchController(scope)
            controller.setForeground(true)
            controller.initialize(storage)
            withTimeout(3000) { while (!controller.ready || controller.busy) delay(1) }
            controller.openCareerFromHome(career.id) {}
            assertTrue(controller.paused)
            controller.togglePause()
            withTimeout(4000) { while ((controller.match?.penaltyKicksPlayed ?: 0) < 1 || controller.busy) delay(1) }
            controller.setForeground(false)
            val savedMatch = assertNotNull(CareerCodec.decode(saved).selected?.active)
            assertEquals(1, savedMatch.penaltyKicksPlayed)
            assertFalse(savedMatch.quickPlayback)
            assertTrue(savedMatch.directedShootout)

            val shootout = assertNotNull(career.penaltyShootout(savedMatch))
            val outgoing = career.prepared.lineup.last()
            val incoming = beforeWhistle.home.lineup.last()
            assertTrue(shootout.kicks.any { it.userSide && it.playerId == incoming })
            assertTrue(shootout.kicks.none { it.userSide && it.playerId == outgoing })
            assertTrue(shootout.kicks.all { it.playerId in if (it.userSide) savedMatch.home.lineup else savedMatch.away.lineup })

            val recovered = MatchController(scope)
            recovered.setForeground(true)
            recovered.initialize(storage)
            withTimeout(3000) { while (!recovered.ready || recovered.busy) delay(1) }
            recovered.openCareerFromHome(career.id) {}
            assertEquals(savedMatch, recovered.match)
            recovered.confirmRound()
            assertEquals(savedMatch, recovered.match)
            withTimeout(20000) {
                while (recovered.match?.penaltyKicksPlayed != shootout.kicks.size || recovered.busy) delay(1)
            }
            recovered.confirmRound()
            withTimeout(4000) { while (recovered.match != null || recovered.busy) delay(1) }
            val savedSeason = assertNotNull(CareerCodec.decode(saved).selected)
            val result = assertNotNull(savedSeason.cup).results.first { it.score.fixtureId == fixture.id }
            assertEquals(if (shootout.userWon) 0 else if (fixture.home == 0) fixture.away else fixture.home,
                result.penaltiesWinner)
        } finally {
            scope.cancel()
        }
    }

    @Test fun quickSimulationSavesNinetyMinutesWithoutPausingForInterventions() = runBlocking {
        val season = CareerRules.create("Mi Club", CareerRules.colors.first(), 841)
        var saved = CareerBook(listOf(season), season.id)
        val storage = object : CareerStore {
            override suspend fun load() = LoadedCareer(saved)
            override suspend fun save(book: CareerBook) { saved = book }
        }
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val controller = MatchController(scope)
            controller.setForeground(true)
            controller.initialize(storage)
            withTimeout(3000) { while (!controller.ready || controller.busy) delay(1) }
            controller.prepareCareer()
            controller.startSimulation()
            withTimeout(3000) { while (controller.busy || controller.match == null) delay(1) }
            assertEquals(90, saved.selected?.active?.elapsedMinute)
            assertTrue(requireNotNull(controller.match).quickPlayback)
            assertFalse(controller.paused)

            val started = CareerRules.startMatch(season, quick = false, quickPlayback = true)
            val oldHalftime = generateSequence(requireNotNull(started.active), MatchEngine::advanceMinute).drop(45).first()
            saved = saved.update(started.copy(active = oldHalftime))
            val recovered = MatchController(scope)
            recovered.setForeground(true)
            recovered.initialize(storage)
            withTimeout(3000) { while (!recovered.ready || recovered.busy) delay(1) }
            assertEquals(GamePage.HOME, recovered.page)
            recovered.openCareerFromHome(season.id) {}
            withTimeout(3000) { while (recovered.match?.elapsedMinute?.let { it > 45 } != true) delay(1) }
            assertFalse(recovered.paused)
        } finally {
            scope.cancel()
        }
    }

    @Test fun homeOpensClubOrAnUnconfirmedResultWithoutReplacingTheSavedMatch() = runBlocking {
        val clubSeason = CareerRules.create("Mi Club", CareerRules.colors.first(), 841)
        val other = CareerRules.create("Mi Rival", CareerRules.colors.first(), 842)
        val finished = CareerRules.startMatch(other, quick = true, quickPlayback = true)
        var saved = CareerBook(listOf(clubSeason, finished), clubSeason.id)
        var saves = 0
        val storage = object : CareerStore {
            override suspend fun load() = LoadedCareer(saved)
            override suspend fun save(book: CareerBook) { saved = book; saves++ }
        }
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val controller = MatchController(scope)
            controller.setForeground(true)
            controller.initialize(storage)
            withTimeout(3000) { while (!controller.ready || controller.busy) delay(1) }
            controller.openCareerFromHome(clubSeason.id) {}
            assertEquals(GamePage.LEAGUE, controller.page)
            assertEquals(0, saves)
            controller.home()

            val opened = CompletableDeferred<Unit>()
            controller.openCareerFromHome(finished.id) { opened.complete(Unit) }
            withTimeout(3000) { opened.await() }
            assertEquals(1, saves)
            assertEquals(GamePage.MATCH, controller.page)
            assertEquals(finished.active, controller.match)
            assertEquals(finished, saved.selected)
        } finally {
            scope.cancel()
        }
    }

    private class DelayedSave(private val startingMinute: Int = 0) : CareerStore {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Boolean>()
        val savedMinutes = mutableListOf<Int>()

        override suspend fun load(): LoadedCareer {
            val startedSeason = CareerRules.startMatch(CareerRules.create("Mi Club", CareerRules.colors.first(), 841), false)
            var state = requireNotNull(startedSeason.active)
            repeat(startingMinute) { state = MatchEngine.advanceMinute(state) }
            val season = startedSeason.copy(active = state)
            return LoadedCareer(CareerBook(listOf(season), season.id))
        }

        override suspend fun save(book: CareerBook) {
            savedMinutes += requireNotNull(book.selected?.active).elapsedMinute
            started.complete(Unit)
            check(release.await())
        }
    }

    @Test fun openingCareerHistoryKeepsTheCurrentMatchAndUsesThePreferredSpeedWhenReturning() = runBlocking {
        val original = CareerRules.create("Mi Club", CareerRules.colors.first(), 841)
        val first = original.copy(round = original.totalRounds,
            results = original.fixtures.map { Result(it.id, 2, 1) })
        val advanced = CareerRules.nextSeason(CareerBook(listOf(first), first.id))
        val latest = CareerRules.startMatch(requireNotNull(advanced.selected), false)
        var saved = advanced.update(latest)
        val storage = object : CareerStore {
            override suspend fun load() = LoadedCareer(saved)
            override suspend fun save(book: CareerBook) { saved = book }
        }
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val controller = MatchController(scope)
            controller.defaultMatchSpeed = 2
            controller.initialize(storage)
            withTimeout(3000) { while (!controller.ready) delay(1) }
            controller.openCareerFromHome(latest.id) {}
            assertEquals(2, controller.speed)

            controller.selectSeason(first.id)
            withTimeout(3000) { while (controller.busy) delay(1) }
            assertEquals(first, saved.selected)
            assertEquals(listOf(latest, first), saved.careers.getValue(first.careerId))
            assertEquals(null, controller.match)

            controller.selectSeason(latest.id)
            withTimeout(3000) { while (controller.busy) delay(1) }
            controller.prepareCareer()
            assertEquals(latest.active, controller.match)
            assertEquals(2, controller.speed)
            controller.changeSpeed()
            assertEquals(1, controller.speed)
            controller.prepareCareer()
            assertEquals(2, controller.speed)
        } finally {
            scope.cancel()
        }
    }

    @Test fun settingsKeepTheMatchInPlaceAndProtectItFromAChangedCloudSave() = runBlocking {
        val season = CareerRules.startMatch(CareerRules.create("Mi Club", CareerRules.colors.first(), 841), false)
        val initial = CareerBook(listOf(season), season.id)
        val storage = object : CareerStore {
            override suspend fun load() = LoadedCareer(initial)
            override suspend fun save(book: CareerBook) = Unit
        }
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val controller = MatchController(scope)
            controller.initialize(storage)
            withTimeout(3000) { while (!controller.ready) delay(1) }
            controller.setForeground(true)
            controller.openCareerFromHome(season.id) {}
            controller.togglePause()
            assertFalse(controller.paused)
            assertFalse(controller.cloudOperationsAvailable)

            controller.openSettings()
            assertTrue(controller.settingsOpen)
            assertTrue(controller.paused)
            assertTrue(controller.cloudOperationsAvailable)
            assertEquals(GamePage.MATCH, controller.page)
            controller.installCloudBook(initial)
            assertEquals(season.active, controller.match)

            controller.closeSettings()
            assertEquals(GamePage.MATCH, controller.page)
            assertTrue(controller.paused)
            assertFalse(controller.cloudOperationsAvailable)

            controller.openSettings()
            val replacement = season.copy(active = null, revision = season.revision + 1)
            controller.installCloudBook(initial.update(replacement))
            assertEquals(GamePage.LEAGUE, controller.page)
            assertEquals(null, controller.match)
            assertEquals(replacement, controller.season)
        } finally {
            scope.cancel()
        }
    }

    @Test fun clockRunsDuringCheckpointAndResumeWaitsForThePausedMinute() = runBlocking {
        val storage = DelayedSave(startingMinute = 46)
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val controller = MatchController(scope)
            controller.setForeground(true)
            controller.initialize(storage)
            withTimeout(3000) { while (!controller.ready) delay(1) }
            controller.openCareerFromHome(requireNotNull(controller.season).id) {}
            controller.changeSpeed()
            controller.toggleInterventions()
            withTimeout(10_000) { storage.started.await() }
            assertTrue(controller.busy)
            withTimeout(3000) { while (requireNotNull(controller.match).elapsedMinute < 77) delay(1) }
            controller.toggleInterventions()
            assertTrue(controller.paused)
            val pausedMinute = requireNotNull(controller.match).elapsedMinute
            controller.toggleInterventions()
            assertTrue(controller.resumeAfterSave)
            assertTrue(controller.paused)
            storage.release.complete(true)
            withTimeout(3000) { while (controller.busy) delay(1) }
            assertFalse(controller.resumeAfterSave)
            assertFalse(controller.paused)
            assertEquals(listOf(76, pausedMinute), storage.savedMinutes)
            assertEquals(pausedMinute, controller.season?.active?.elapsedMinute)
        } finally {
            scope.cancel()
        }
    }

    @Test fun failedInterventionWriteKeepsTheMatchPaused() = runBlocking {
        val storage = DelayedSave()
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val controller = MatchController(scope)
            controller.setForeground(true)
            controller.initialize(storage)
            withTimeout(3000) { while (!controller.ready) delay(1) }
            controller.openCareerFromHome(requireNotNull(controller.season).id) {}
            controller.tactic(Tactic.OFFENSIVE)
            withTimeout(3000) { storage.started.await() }
            controller.toggleInterventions()
            assertTrue(controller.resumeAfterSave)
            storage.release.complete(false)
            withTimeout(3000) { while (controller.busy) delay(1) }
            assertTrue(controller.paused)
            assertFalse(controller.resumeAfterSave)
            assertNotNull(controller.error)
            assertEquals(Tactic.BALANCED, controller.match?.home?.tactic)
        } finally {
            scope.cancel()
        }
    }
}
