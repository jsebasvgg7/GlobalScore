package me.globalscore.game.domain

import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.random.Random

enum class Position(val label: String) { GK("POR"), DEF("DEF"), MID("MED"), ATT("DEL") }
enum class Formation(val label: String, val lines: List<Int>) {
    F221("2–2–1", listOf(2, 2, 1)), F212("2–1–2", listOf(2, 1, 2)), F122("1–2–2", listOf(1, 2, 2)), F113("1–1–3", listOf(1, 1, 3)),
    F131("1–3–1", listOf(1, 3, 1)), F311("3–1–1", listOf(3, 1, 1));
    val positions: List<Position> get() = listOf(Position.GK) +
        lines.flatMapIndexed { index, count -> List(count) { Position.entries[index + 1] } }
}
enum class Tactic(val label: String, val attack: Double, val protection: Double, val drain: Int) {
    DEFENSIVE("Defensiva", .75, 1.35, 3), BALANCED("Equilibrada", 1.0, 1.0, 4), OFFENSIVE("Ofensiva", 1.25, .75, 5)
}
private fun playerRating(position: Position, attack: Int, control: Int, defense: Int, keeping: Int): Int = when (position) {
    Position.GK -> keeping
    Position.DEF -> (.15 * attack + .25 * control + .60 * defense).roundToInt()
    Position.MID -> (.25 * attack + .50 * control + .25 * defense).roundToInt()
    Position.ATT -> (.60 * attack + .25 * control + .15 * defense).roundToInt()
}

data class Player(val id: Int, val name: String, val number: Int, val position: Position,
                  val attack: Int, val control: Int, val defense: Int, val keeping: Int = 1,
                  val baseRating: Int = playerRating(position, attack, control, defense, keeping),
                  val currentRating: Int = baseRating, val projection: Int = baseRating, val catalogId: String? = null,
                  val birthDate: String? = null) {
    init {
        require(listOf(attack, control, defense, keeping, baseRating, currentRating, projection).all { it in 1..100 })
        require(catalogId == null || catalogId.isNotBlank())
    }
    val rating: Int get() = currentRating
    fun adaptation(role: Position): Double = when {
        position == role -> 1.0
        position == Position.GK || role == Position.GK -> 0.0
        position == Position.DEF && role == Position.MID -> .85
        position == Position.DEF && role == Position.ATT -> .55
        position == Position.MID && role == Position.DEF -> .80
        position == Position.MID && role == Position.ATT -> .85
        position == Position.ATT && role == Position.DEF -> .55
        else -> .80
    }
    fun effectiveRating(role: Position): Int = (rating * adaptation(role)).roundToInt().coerceAtLeast(1)
}
data class Team(val name: String, val players: List<Player>, val transferRoster: Boolean = false) {
    init {
        require(players.map { it.id }.distinct().size == players.size)
        require(players.map { it.number }.distinct().size == players.size)
        val keepers = players.count { it.position == Position.GK }
        if (transferRoster) {
            require(players.size in 6..99 && keepers >= 1 && players.size - keepers >= 5)
        } else {
            require(players.size == 15 && keepers == 2)
        }
    }
    fun player(id: Int): Player = players.first { it.id == id }
}
private fun freshness(energy: Int, rulesVersion: Int): Double =
    if (rulesVersion >= 4) .78 + .22 * energy / 100.0 else .70 + .30 * energy / 100.0

data class Squad(val team: Team, val lineup: List<Int>, val formation: Formation = Formation.F221,
                 val tactic: Tactic = Tactic.BALANCED, val energy: Map<Int, Int> = team.players.associate { it.id to 100 },
                 val retired: Set<Int> = emptySet(), val changes: Int = 0,
                 val playerOrder: List<Int> = team.players.map { it.id }) {
    init {
        require(lineup.size == 6 && lineup.distinct().size == 6)
        require(lineup.all { id -> team.players.any { it.id == id } })
        require(team.player(lineup[0]).position == Position.GK)
        require(lineup.drop(1).none { team.player(it).position == Position.GK })
        require(energy.keys == team.players.map { it.id }.toSet() && energy.values.all { it in 0..100 })
        require(changes in 0..3 && retired.none { it in lineup })
        require(playerOrder.size == team.players.size && playerOrder.toSet() == team.players.map { it.id }.toSet())
    }
    val bench: List<Player> get() = playerOrder.filter { it !in lineup }.map { team.player(it) }
    fun effectiveRating(slot: Int): Int = team.player(lineup[slot]).effectiveRating(formation.positions[slot])
    fun matchRating(slot: Int, rulesVersion: Int = MatchEngine.VERSION): Int =
        (effectiveRating(slot) * freshness(energy.getValue(lineup[slot]), rulesVersion)).roundToInt().coerceAtLeast(1)

    fun benchRating(player: Player, rulesVersion: Int = MatchEngine.VERSION): Int =
        (player.rating * freshness(energy.getValue(player.id), rulesVersion)).roundToInt().coerceAtLeast(1)

    val rating: Int get() = lineup.indices.map { effectiveRating(it) }.average().roundToInt()
    fun exchange(first: Int, second: Int): Squad {
        require(first != second && first in playerOrder && second in playerOrder)
        require(first !in retired && second !in retired)
        val firstSlot = lineup.indexOf(first)
        val secondSlot = lineup.indexOf(second)
        val nextLineup = lineup.map { if (it == first) second else if (it == second) first else it }
        if (firstSlot >= 0 || secondSlot >= 0) {
            require(team.player(nextLineup[0]).position == Position.GK)
            require(nextLineup.drop(1).none { team.player(it).position == Position.GK })
        }
        val nextOrder = if (firstSlot >= 0 && secondSlot >= 0) playerOrder else
            playerOrder.map { if (it == first) second else if (it == second) first else it }
        return copy(lineup = nextLineup, playerOrder = nextOrder)
    }
    fun replace(slot: Int, incoming: Int, duringMatch: Boolean): Squad {
        require(slot in lineup.indices && incoming !in lineup && incoming !in retired)
        val player = team.player(incoming)
        require((slot == 0) == (player.position == Position.GK))
        require(!duringMatch || changes < 3)
        return copy(lineup = lineup.toMutableList().also { it[slot] = incoming },
            retired = if (duringMatch) retired + lineup[slot] else retired,
            changes = changes + if (duringMatch) 1 else 0)
    }
}
enum class EventKind { WIDE, SAVE, GOAL, QUIET, SUBSTITUTION }
data class GoalCredit(val scorerId: Int, val assistantId: Int? = null) {
    init { require(scorerId != assistantId) }
}

data class MatchEvent(
    val minute: Int, val home: Boolean, val kind: EventKind, val player: String = "",
    val outgoingPlayer: String = "", val goalCredit: GoalCredit? = null
) {
    init { require(goalCredit == null || kind == EventKind.GOAL) }
}
data class Stats(val shots: Int = 0, val onTarget: Int = 0, val goals: Int = 0) {
    init { require(goals >= 0 && goals <= onTarget && onTarget <= shots) }
}
data class MatchState(val home: Squad, val away: Squad, val seed: Int, val tick: Int = 0,
                      val homeStats: Stats = Stats(), val awayStats: Stats = Stats(),
                      val possessionSum: Double = 0.0, val events: List<MatchEvent> = emptyList(),
                      val rulesVersion: Int = MatchEngine.VERSION, val elapsedMinute: Int = tick * 90 / 12,
                      val quickPlayback: Boolean = false, val penaltyKicksPlayed: Int = 0,
                      val directedShootout: Boolean = false) {
    init { require(tick in 0..12 && rulesVersion in 2..MatchEngine.VERSION && elapsedMinute in (tick * 90 / 12)..(if (tick == 12) 90 else ((tick + 1) * 90 / 12 - 1))) }
    init { require(!directedShootout || !quickPlayback && finished) }
    init { require(penaltyKicksPlayed >= 0 && (penaltyKicksPlayed == 0 || playsShootout && finished)) }
    internal val playsShootout: Boolean get() = quickPlayback || directedShootout
    val finished: Boolean get() = tick == 12
    val isHalftime: Boolean get() = elapsedMinute == 45
    val homePossession: Int get() = if (tick == 0) 50 else (possessionSum / tick * 100).roundToInt()
}

object MatchEngine {
    const val VERSION = 6
    private data class Strength(val attack: Double, val control: Double, val defense: Double, val keeper: Double)
    private fun strength(squad: Squad, rulesVersion: Int): Strength {
        val fields = squad.lineup.drop(1).mapIndexed { index, id ->
            val p = squad.team.player(id)
            val role = squad.formation.positions[index + 1]
            val factor = freshness(squad.energy.getValue(id), rulesVersion) * if (rulesVersion >= 3) p.adaptation(role) else 1.0
            Triple(p.attack * factor * if (role == Position.ATT) 1.4 else .8,
                p.control * factor * if (role == Position.MID) 1.4 else .8,
                p.defense * factor * if (role == Position.DEF) 1.4 else .8)
        }
        val keeper = squad.team.player(squad.lineup[0])
        fun tacticalFactor(factor: Double) = if (rulesVersion >= 4) 1 + (factor - 1) * .76 else factor
        return Strength(fields.sumOf { it.first } / 5 * tacticalFactor(squad.tactic.attack),
            fields.sumOf { it.second } / 5,
            fields.sumOf { it.third } / 5 * tacticalFactor(squad.tactic.protection),
            keeper.keeping * freshness(squad.energy.getValue(keeper.id), rulesVersion))
    }
    private fun drain(squad: Squad) = squad.copy(energy = squad.energy.mapValues { (id, energy) ->
        if (id !in squad.lineup) energy else
            (energy - if (squad.team.player(id).position == Position.GK) 1 else squad.tactic.drain).coerceAtLeast(0)
    })

    private fun drainMinute(squad: Squad, minute: Int): Squad {
        val outfieldLoss = (squad.tactic.drain - 1) * 12
        val outfieldCost = minute * outfieldLoss / 90 - (minute - 1) * outfieldLoss / 90
        val keeperCost = minute * 12 / 90 - (minute - 1) * 12 / 90
        if (outfieldCost == 0 && keeperCost == 0) return squad
        return squad.copy(energy = squad.energy.toMutableMap().apply {
            squad.lineup.forEachIndexed { slot, id ->
                val cost = if (slot == 0) keeperCost else outfieldCost
                this[id] = (getValue(id) - cost).coerceAtLeast(0)
            }
        })
    }
    private fun opponent(state: MatchState): Squad {
        var squad = state.away
        if (state.tick == 6 || state.tick == 9) {
            squad = squad.copy(tactic = when {
                state.awayStats.goals < state.homeStats.goals -> Tactic.OFFENSIVE
                state.tick >= 9 && state.awayStats.goals > state.homeStats.goals -> Tactic.DEFENSIVE
                else -> Tactic.BALANCED
            })
        }
        if (state.tick in listOf(6, 9, 10) && squad.changes < 3) {
            val slot = (1..5).minBy { squad.energy.getValue(squad.lineup[it]) }
            if (state.rulesVersion >= 4 && squad.energy.getValue(squad.lineup[slot]) > 62) return squad
            val position = squad.formation.positions[slot]
            val available = squad.team.players.filter { it.position != Position.GK && it.id !in squad.lineup && it.id !in squad.retired }
            val incoming = available.maxByOrNull { (if (it.position == position) 100 else 0) + it.rating }
            if (incoming != null) squad = squad.replace(slot, incoming.id, true)
        }
        return squad
    }
    fun exchangeStarters(state: MatchState, first: Int, second: Int): MatchState {
        require(!state.finished && first in state.home.lineup && second in state.home.lineup)
        return state.copy(home = state.home.exchange(first, second))
    }

    fun substitute(state: MatchState, slot: Int, incoming: Int): MatchState {
        require(!state.finished)
        return state.copy(home = state.home.replace(slot, incoming, true), events = state.events +
            MatchEvent(state.elapsedMinute, true, EventKind.SUBSTITUTION, state.home.team.player(incoming).name, state.home.team.player(state.home.lineup[slot]).name))
    }
    fun advanceMinute(state: MatchState): MatchState {
        require(!state.finished)
        if (state.rulesVersion >= 4) return modernMinute(state, automaticAwayCoach = true)
        return if (state.elapsedMinute + 1 == (state.tick + 1) * 90 / 12) advance(state)
        else state.copy(elapsedMinute = state.elapsedMinute + 1)
    }
    fun advance(state: MatchState, automaticAwayCoach: Boolean = true): MatchState {
        require(!state.finished)
        if (state.rulesVersion >= 4) return modernPeriod(state, automaticAwayCoach)
        val away = if (automaticAwayCoach) opponent(state) else state.away
        val a = strength(state.home, state.rulesVersion)
        val b = strength(away, state.rulesVersion)
        val possession = (a.control / (a.control + b.control)).coerceIn(.2, .8)
        val minute = (state.tick + 1) * 90 / 12
        val events = mutableListOf<MatchEvent>()
        if (away.changes > state.away.changes) {
            val id = away.lineup.first { it !in state.away.lineup }
            events += MatchEvent(minute, false, EventKind.SUBSTITUTION, away.team.player(id).name, state.away.team.player(state.away.lineup.first { it !in away.lineup }).name)
        }
        fun opportunity(home: Boolean, squad: Squad, attack: Strength, defense: Strength, share: Double, stats: Stats): Stats {
            val random = Random(state.seed xor (state.tick * 7919) xor if (home) 0 else 104729)
            val chance = (.80 * attack.attack / (attack.attack + defense.defense) + .25 * share).coerceIn(.10, .85)
            if (random.nextDouble() >= chance) return stats
            val weights = squad.lineup.drop(1).mapIndexed { index, id ->
                val roleWeight = when (squad.formation.positions[index + 1]) {
                    Position.ATT -> 2.0
                    Position.MID -> 1.0
                    else -> .65
                }
                val player = squad.team.player(id)
                val adaptation = if (state.rulesVersion >= 3) player.adaptation(squad.formation.positions[index + 1]) else 1.0
                roleWeight * player.attack * (.70 + .30 * squad.energy.getValue(id) / 100.0) * adaptation
            }
            var selection = random.nextDouble() * weights.sum()
            var slot = weights.lastIndex
            for (index in weights.indices) {
                selection -= weights[index]
                if (selection < 0) { slot = index; break }
            }
            val scorer = squad.team.player(squad.lineup[slot + 1])
            val adaptation = if (state.rulesVersion >= 3) scorer.adaptation(squad.formation.positions[slot + 1]) else 1.0
            val finishing = scorer.attack * (.70 + .30 * squad.energy.getValue(scorer.id) / 100.0) * adaptation
            val onTarget = random.nextDouble() < (.62 + (finishing - defense.keeper) / 250).coerceIn(.25, .85)
            val goalRoll = random.nextDouble()
            val goal = onTarget && goalRoll < (.48 + (finishing - defense.keeper) / 180).coerceIn(.08, .85)
            events += MatchEvent(minute, home, if (goal) EventKind.GOAL else if (onTarget) EventKind.SAVE else EventKind.WIDE, scorer.name)
            return Stats(stats.shots + 1, stats.onTarget + if (onTarget) 1 else 0, stats.goals + if (goal) 1 else 0)
        }
        val homeStats = opportunity(true, state.home, a, b, possession, state.homeStats)
        val awayStats = opportunity(false, away, b, a, 1 - possession, state.awayStats)
        if (events.none { it.kind != EventKind.SUBSTITUTION }) events += MatchEvent(minute, true, EventKind.QUIET)
        return state.copy(home = drain(state.home), away = drain(away), tick = state.tick + 1, elapsedMinute = minute,
            homeStats = homeStats, awayStats = awayStats, possessionSum = state.possessionSum + possession,
            events = state.events + events)
    }
    private data class ShootingOption(val player: Player, val weight: Double, val finishing: Double, val creation: Double)
    private data class MatchProfile(
        val strength: Strength,
        val teamQuality: Double,
        val shooters: List<ShootingOption>
    )

    private fun profile(squad: Squad, rulesVersion: Int): MatchProfile {
        val positions = squad.formation.positions
        val shooters = (1..5).map { slot ->
            val player = squad.team.player(squad.lineup[slot])
            val role = positions[slot]
            val readiness = freshness(squad.energy.getValue(player.id), 4) * player.adaptation(role)
            val involvement = when (role) {
                Position.ATT -> 4.8
                Position.MID -> 1.5
                Position.DEF -> .5
                Position.GK -> 0.0
            }
            val experience = when (player.position) {
                Position.ATT -> 1.2
                Position.MID -> 1.0
                Position.DEF -> .75
                Position.GK -> 0.0
            }
            val forwardGap = if (rulesVersion >= 5 && role == Position.ATT)
                (86 - squad.effectiveRating(slot)).coerceIn(0, 32) else 0
            val shootingShare = when {
                rulesVersion < 5 -> 1.0
                role == Position.ATT -> 1 - forwardGap * .014
                role == Position.MID -> 1.30
                else -> 1.25
            }
            val passingRole = when (role) {
                Position.ATT -> .90
                Position.MID -> 1.65
                Position.DEF -> .55
                Position.GK -> 0.0
            }
            ShootingOption(
                player,
                involvement * experience * (.7 * player.attack + .3 * player.control) * readiness * shootingShare,
                (.80 * player.attack + .20 * player.control) * readiness - forwardGap * .23,
                passingRole * (.82 * player.control + .18 * player.attack) * readiness
            )
        }
        val quality = squad.lineup.mapIndexed { slot, id ->
            squad.effectiveRating(slot) * freshness(squad.energy.getValue(id), 4)
        }.average()
        return MatchProfile(strength(squad, 4), quality, shooters)
    }

    private fun probability(logOdds: Double): Double = 1.0 / (1.0 + exp(-logOdds))

    private fun shot(
        offense: MatchProfile,
        defense: MatchProfile,
        possession: Double,
        stats: Stats,
        minute: Int,
        home: Boolean,
        random: Random,
        events: MutableList<MatchEvent>,
        rulesVersion: Int
    ): Stats {
        val a = offense.strength
        val b = defense.strength
        val qualityGap = (offense.teamQuality - defense.teamQuality).coerceIn(-24.0, 24.0)
        val penetration = a.attack - b.defense
        val qualityInfluence = if (rulesVersion >= 5) qualityGap / 29 else qualityGap / 62
        val creation = .12 + penetration / 33 + qualityInfluence + (possession - .5) * 2.4
        if (random.nextDouble() >= probability(creation).coerceIn(.32, .73)) return stats
        var draw = random.nextDouble() * offense.shooters.sumOf { it.weight }
        val shooter = offense.shooters.firstOrNull {
            draw -= it.weight
            draw < 0.0
        } ?: offense.shooters.last()
        val space = (penetration * .35 + (a.control - b.control) * .28).coerceIn(-24.0, 24.0)
        val onTarget = random.nextDouble() < probability(.4 + (shooter.finishing - 65) / 35 + space / 42).coerceIn(.45, .75)
        val conversionGap = if (rulesVersion >= 5) qualityGap / 72 else 0.0
        val goal = onTarget && random.nextDouble() <
            probability(-.35 + (shooter.finishing - b.keeper) / 29 + space / 38 + conversionGap).coerceIn(.30, .59)
        val kind = when {
            goal -> EventKind.GOAL
            onTarget -> EventKind.SAVE
            else -> EventKind.WIDE
        }
        val credit = if (goal && rulesVersion >= 5) {
            val candidates = offense.shooters.filter { it.player.id != shooter.player.id }
            val assisted = random.nextDouble() < .76
            val assistant = if (assisted) {
                var draw = random.nextDouble() * candidates.sumOf { it.creation }
                candidates.firstOrNull {
                    draw -= it.creation
                    draw < 0.0
                }?.player?.id
            } else null
            GoalCredit(shooter.player.id, assistant)
        } else null
        events += MatchEvent(minute, home, kind, shooter.player.name, goalCredit = credit)
        return Stats(stats.shots + 1, stats.onTarget + if (onTarget) 1 else 0, stats.goals + if (goal) 1 else 0)
    }

    private fun periodRandom(seed: Int, tick: Int, channel: Int): Random {
        var mixed = seed xor (tick * 0x9E3779B9.toInt()) xor channel
        mixed = (mixed xor (mixed ushr 16)) * 0x7FEB352D
        mixed = (mixed xor (mixed ushr 15)) * 0x846CA68B.toInt()
        return Random(mixed xor (mixed ushr 16))
    }

    private fun modernMinute(state: MatchState, automaticAwayCoach: Boolean, automaticHomeCoach: Boolean = false): MatchState {
        val minute = state.elapsedMinute + 1
        val periodStart = state.tick * 90 / 12 + 1
        val periodEnd = (state.tick + 1) * 90 / 12
        val events = mutableListOf<MatchEvent>()
        val home = if (minute == periodStart && automaticHomeCoach) {
            opponent(state.copy(home = state.away, away = state.home, homeStats = state.awayStats, awayStats = state.homeStats))
        } else state.home
        val away = if (minute == periodStart && automaticAwayCoach) opponent(state) else state.away

        fun addSubstitution(previous: Squad, updated: Squad, ownSide: Boolean) {
            if (updated.changes == previous.changes) return
            val incoming = updated.lineup.first { it !in previous.lineup }
            val outgoing = previous.lineup.first { it !in updated.lineup }
            events += MatchEvent(minute, ownSide, EventKind.SUBSTITUTION, updated.team.player(incoming).name, previous.team.player(outgoing).name)
        }
        addSubstitution(state.home, home, true)
        addSubstitution(state.away, away, false)

        val timing = periodRandom(state.seed, state.tick, 0x53484F54)
        val homeMinute = timing.nextInt(periodStart, periodEnd + 1)
        val awayDraw = timing.nextInt(periodStart, periodEnd)
        val awayMinute = if (awayDraw >= homeMinute) awayDraw + 1 else awayDraw
        val endOfPeriod = minute == periodEnd
        var homeStats = state.homeStats
        var awayStats = state.awayStats
        var possession = state.possessionSum
        if (minute == homeMinute || minute == awayMinute || endOfPeriod) {
            val a = profile(home, state.rulesVersion)
            val b = profile(away, state.rulesVersion)
            val share = (a.strength.control / (a.strength.control + b.strength.control)).coerceIn(.2, .8)
            if (minute == homeMinute) homeStats = shot(a, b, share, homeStats, minute, true, periodRandom(state.seed, state.tick, 0x484F4D45), events, state.rulesVersion)
            if (minute == awayMinute) awayStats = shot(b, a, 1 - share, awayStats, minute, false, periodRandom(state.seed, state.tick, 0x41574159), events, state.rulesVersion)
            if (endOfPeriod) possession += share
        }
        if (endOfPeriod && events.none { it.kind != EventKind.SUBSTITUTION } &&
            state.events.none { it.minute >= periodStart && it.kind != EventKind.SUBSTITUTION }) {
            events += MatchEvent(minute, true, EventKind.QUIET)
        }
        return state.copy(
            home = when {
                state.rulesVersion >= 6 -> drainMinute(home, minute)
                endOfPeriod -> drain(home)
                else -> home
            },
            away = when {
                state.rulesVersion >= 6 -> drainMinute(away, minute)
                endOfPeriod -> drain(away)
                else -> away
            },
            tick = state.tick + if (endOfPeriod) 1 else 0,
            elapsedMinute = minute, homeStats = homeStats, awayStats = awayStats,
            possessionSum = possession, events = if (events.isEmpty()) state.events else state.events + events
        )
    }

    private fun modernPeriod(state: MatchState, automaticAwayCoach: Boolean, automaticHomeCoach: Boolean = false): MatchState {
        var next = state
        while (next.tick == state.tick) next = modernMinute(next, automaticAwayCoach, automaticHomeCoach)
        return next
    }

    fun finish(state: MatchState, automaticAwayCoach: Boolean = true): MatchState {
        var next = state
        while (!next.finished) next = advance(next, automaticAwayCoach)
        return next
    }

    fun finishAutomatic(state: MatchState): MatchState {
        var next = state
        while (!next.finished) {
            if (next.rulesVersion >= 4) {
                next = modernPeriod(next, automaticAwayCoach = true, automaticHomeCoach = true)
                continue
            }
            val mirrored = next.copy(home = next.away, away = next.home,
                homeStats = next.awayStats, awayStats = next.homeStats)
            val home = opponent(mirrored)
            next = advance(next.copy(home = home))
        }
        return next
    }
}
