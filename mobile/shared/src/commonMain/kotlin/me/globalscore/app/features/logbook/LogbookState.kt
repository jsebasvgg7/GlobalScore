package me.globalscore.app.features.logbook

import kotlinx.serialization.json.JsonObject
import me.globalscore.app.features.profile.text

internal enum class LogbookSection { Record, Players, Rooms }
internal enum class LogbookRoomSection { Data, Goals, Stats }
internal enum class LogbookRoomSide { Mine, Rival }
internal enum class LogbookRoomDestination { List, Favorite }
internal enum class LogbookPlayerOrder { Manual, Goals }
internal enum class LogbookRoomAction { Finish, Cancel }

internal data class LogbookRoomView(
    val section: LogbookRoomSection = LogbookRoomSection.Data,
    val side: LogbookRoomSide = LogbookRoomSide.Mine,
) {
    fun flip() = copy(side = if (side == LogbookRoomSide.Mine) LogbookRoomSide.Rival else LogbookRoomSide.Mine)
}

internal fun logbookRoomMember(room: LogbookRoom, userId: String, side: LogbookRoomSide): RoomMember? {
    if (room.members.none { it.id == userId }) return null
    return room.members.firstOrNull { (it.id == userId) == (side == LogbookRoomSide.Mine) }
}

internal fun logbookRoomAllows(status: String, action: LogbookRoomAction): Boolean = when (action) {
    LogbookRoomAction.Finish -> status == "active"
    LogbookRoomAction.Cancel -> logbookRoomIsOngoing(status)
}

internal fun logbookPlayerOrder(value: String?) =
    if (value == "goals") LogbookPlayerOrder.Goals else LogbookPlayerOrder.Manual

internal fun orderedLogbookPlayers(players: List<LogbookPlayer>, order: LogbookPlayerOrder): List<LogbookPlayer> {
    val savedOrder = compareBy<LogbookPlayer> { it.sortOrder }.thenBy { it.createdAt }.thenBy { it.id }
    val comparator = if (order == LogbookPlayerOrder.Goals) {
        compareByDescending<LogbookPlayer> { it.count(LogbookCounter.Goals) }.then(savedOrder)
    } else savedOrder
    return players.sortedWith(comparator)
}

internal fun logbookTopScorer(team: LogbookTeam): LogbookPlayer? =
    team.players.maxByOrNull { it.count(LogbookCounter.Goals) }?.takeIf { it.count(LogbookCounter.Goals) > 0 }

internal fun logbookPlayerToFocus(team: LogbookTeam, playerId: String?): LogbookPlayer? =
    team.players.firstOrNull { it.id == playerId }

internal data class LogbookProgress(val start: Long, val end: Long, val fraction: Float)

internal fun logbookProgress(value: Long): LogbookProgress {
    val count = value.coerceAtLeast(0)
    val start = count / 100 * 100
    val end = if (start > Long.MAX_VALUE - 100) Long.MAX_VALUE else start + 100
    return LogbookProgress(start, end, (count - start) / 100f)
}

internal fun logbookCounterValue(value: Int, delta: Int): Int =
    (value.toLong() + delta).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()

internal fun logbookRoomIsOngoing(status: String) = status == "waiting" || status == "active"

internal data class LogbookPinnedRoom(
    val id: String,
    val code: String,
    val teamName: String,
    val rivalName: String?,
    val status: String,
)

internal fun logbookPinnedRoom(rooms: List<JsonObject>): LogbookPinnedRoom? {
    val row = rooms.firstOrNull {
        it.text("id") != null && it.text("pinned") == "true" && logbookRoomIsOngoing(it.text("status").orEmpty())
    } ?: return null
    return LogbookPinnedRoom(
        id = requireNotNull(row.text("id")), code = row.text("code").orEmpty(),
        teamName = row.text("my_team_name").orEmpty(), rivalName = row.text("rival_name"),
        status = row.text("status").orEmpty(),
    )
}

internal class LogbookRoomStats(val member: RoomMember) {
    val team = requireNotNull(member.team)
    val wins = team.count(LogbookCounter.Wins)
    val draws = team.count(LogbookCounter.Draws)
    val losses = team.count(LogbookCounter.Losses)
    val against = team.count(LogbookCounter.Conceded)
    val winRate = if (team.played > 0) (wins * 100L + team.played / 2) / team.played else 0L
    private fun best(by: LogbookCounter, tie: LogbookCounter) = team.players.sortedWith(
        compareByDescending<LogbookPlayer> { it.count(by) }.thenByDescending { it.count(tie) }
            .thenBy { it.name }.thenBy { it.id },
    ).firstOrNull()
    val scorer = best(LogbookCounter.Goals, LogbookCounter.Assists)
    val assister = best(LogbookCounter.Assists, LogbookCounter.Goals)
    val mvp = best(LogbookCounter.Mvp, LogbookCounter.Goals)

    fun comparison() = listOf(
        wins.toLong(), -losses.toLong(), winRate, team.goalsFor, -against.toLong(), team.difference,
        (scorer?.count(LogbookCounter.Goals) ?: 0).toLong(),
        (assister?.count(LogbookCounter.Assists) ?: 0).toLong(),
        (mvp?.count(LogbookCounter.Mvp) ?: 0).toLong(),
    )
}

internal data class LogbookRoomStanding(val stats: LogbookRoomStats, val points: Int?, val position: String, val awarded: Set<Int> = emptySet())

internal fun logbookRoomStandings(room: LogbookRoom): List<LogbookRoomStanding> {
    if (room.status !in listOf("active", "finished") || room.members.size != 2 || room.members.any { it.team == null }) {
        return emptyList()
    }
    val sides = room.members.map(::LogbookRoomStats)
    val values = sides[0].comparison().zip(sides[1].comparison())
    val scores = sides.mapIndexed { index, side ->
        val points = if (room.status == "finished") room.finalPoints(side.member.id) else {
            (if (index == 0) values.count { it.first > it.second } else values.count { it.second > it.first }) +
                if (room.ballot.winnerUserId == side.member.id) 1 else 0
        }
        side to points
    }.sortedByDescending { it.second }
    val complete = scores.all { it.second != null }
    val tied = complete && scores[0].second == scores[1].second
    return scores.mapIndexed { index, (side, points) ->
        val other = sides.first { it.member.id != side.member.id }
        val awarded = if (room.status == "active") side.comparison().zip(other.comparison()).mapIndexedNotNull { criterion, (mine, rival) -> criterion.takeIf { mine > rival } }.toSet() else emptySet()
        LogbookRoomStanding(side, points, when { !complete -> "—"; tied -> "="; else -> (index + 1).toString() }, awarded)
    }
}
