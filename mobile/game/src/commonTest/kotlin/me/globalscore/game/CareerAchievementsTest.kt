package me.globalscore.game

import kotlin.test.*
import me.globalscore.game.career.*

class CareerAchievementsTest {
    private fun season(seed: Int, legs: Int = 2): Season {
        val initial = CareerRules.create("Mi Club", CareerRules.colors.first(), seed)
        return initial.copy(legs = legs, fixtures = CareerRules.calendar(seed, legs))
    }
    private fun resolved(initial: Season, rounds: Int = initial.totalRounds, winner: Int? = 0): Season {
        val results = initial.fixtures.filter { it.round < rounds }.map {
            Result(it.id, if (it.home == winner) 1 else 0, if (it.away == winner) 1 else 0)
        }
        return initial.copy(round = rounds, results = results)
    }

    @Test fun victoryThresholdsUnlockAtThirtyAndOneHundredTwenty() {
        val careerId = "victory-career"
        fun category(wins: Int): CareerAchievementCategory {
            val seasons = (0 until 10).map { index ->
                val current = season(734 + index).copy(careerId = careerId, seasonNumber = index + 1)
                resolved(current, (wins - index * 26).coerceIn(0, 26))
            }
            return CareerAchievements.categories(CareerBook(seasons), careerId).first()
        }
        assertEquals(listOf(5, 10, 30, 60, 90, 120, 150, 180, 250), category(0).milestones.map { it.target })
        assertEquals(0, category(29).activeLevel)
        assertEquals(1, category(30).activeLevel)
        assertEquals(1, category(119).activeLevel)
        assertEquals(2, category(120).activeLevel)
        assertEquals(8, category(249).completed)
        assertEquals(9, category(250).completed)
    }

    @Test fun activeMatchesAndOtherCareersDoNotCountAndSavedProgressIsStable() {
        val first = resolved(season(745), 5)
        val next = resolved(season(746).copy(careerId = first.careerId, seasonNumber = 2), 7)
        val active = CareerRules.startMatch(next, quick = true)
        val other = resolved(season(747))
        val book = CareerBook(listOf(first, active, other), active.id)
        val categories = CareerAchievements.categories(book, first.careerId)
        assertEquals(45, categories.sumOf { it.milestones.size })
        assertEquals(12, categories[0].milestones.first().current)
        assertEquals(12, categories[1].milestones.first().current)
        assertEquals(0, categories[2].completed)
        assertEquals(categories, CareerAchievements.categories(CareerCodec.decode(CareerCodec.encode(book)), first.careerId))
    }

    @Test fun cupPenaltyVictoryCountsOnceAndShootoutDoesNotAddGoals() {
        val initial = resolved(season(748), 3)
        val cup = CareerCup(listOf(1, 2, 0) + (3..13))
        val round = cup.rounds(initial.seed).first()
        val scores = round.fixtures.map { fixture ->
            CupResult(Result(fixture.id, 1, 1), if (fixture.involvesUser) 0 else fixture.home)
        }
        val saved = initial.copy(cup = cup.copy(results = scores))
        val categories = CareerAchievements.categories(CareerBook(listOf(saved)), saved.careerId)
        assertEquals(4, categories[0].milestones.first().current)
        assertEquals(4, categories[1].milestones.first().current)
    }

    @Test fun laterSeasonAndTrophyMilestonesCanBeEarnedBeforeTheirLevelOpens() {
        val champion = resolved(season(749))
        val categories = CareerAchievements.categories(CareerBook(listOf(champion)), champion.careerId)
        val seasons = categories[2]
        assertEquals(1, seasons.activeLevel)
        assertTrue(seasons.levels[1].last().completed)
        assertEquals(1, categories[3].completed)
    }

    @Test fun defenseCountsConfirmedShutoutsIncludingDrawsAndUsesNineThresholds() {
        val first = resolved(season(780), 8, winner = null)
        val second = resolved(season(781).copy(careerId = first.careerId, seasonNumber = 2), 7)
        val other = resolved(season(782))
        val active = CareerRules.startMatch(second, quick = true)
        val book = CareerBook(listOf(first, active, other), active.id)
        val defense = CareerAchievements.categories(book, first.careerId).single { it.title == "Defensa" }
        assertEquals(listOf(3, 8, 15, 25, 40, 60, 80, 110, 150), defense.milestones.map { it.target })
        assertEquals(15, defense.milestones.first().current)
        assertEquals(3, defense.completed)
        assertEquals(1, defense.activeLevel)
    }

    @Test fun trophyRequiresAUniqueUserLeaderAndACompleteSeason() {
        listOf(1, 2).forEach { legs ->
            val initial = season(740 + legs, legs)
            assertTrue(CareerAchievements.isLeagueChampion(resolved(initial)))
            assertFalse(CareerAchievements.isLeagueChampion(resolved(initial, initial.totalRounds - 1)))
            assertFalse(CareerAchievements.isLeagueChampion(resolved(initial, winner = null)))
            assertFalse(CareerAchievements.isLeagueChampion(resolved(initial, winner = 1)))
        }
    }

    @Test fun collectionUsesOnlyTheProvidedBookAndDoesNotChangeSavedData() {
        val winner = resolved(season(750))
        val tie = resolved(season(751), winner = null)
        val ongoing = resolved(season(752), 5)
        val book = CareerBook(listOf(winner, tie, ongoing), winner.id)
        val saved = CareerCodec.encode(book)
        repeat(3) { assertEquals(listOf(winner), CareerAchievements.leagueTrophies(book)) }
        assertEquals(saved, CareerCodec.encode(book))
        assertTrue(CareerAchievements.leagueTrophies(CareerBook()).isEmpty())
        assertEquals(listOf(winner), CareerAchievements.leagueTrophies(CareerCodec.decode(saved)))
    }
}
