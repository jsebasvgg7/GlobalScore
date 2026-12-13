package me.globalscore.app.features.logbook

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.globalscore.app.features.profile.count
import me.globalscore.app.features.profile.text

internal enum class LogbookCounter(val column: String) {
    Wins("gan"), Draws("emp"), Losses("per"), Conceded("gc"), OwnGoals("rival"),
    Goals("g"), Assists("a"), Mvp("mvp"),
}

internal class LogbookTeam(private val row: JsonObject) {
    val id = requireNotNull(row.text("id"))
    val name = row.text("name").orEmpty()
    val game = row.text("game").orEmpty()
    val formation = row.text("formation").orEmpty()
    val playerOrder = logbookPlayerOrder(row.text("player_order_mode"))
    val players = orderedLogbookPlayers(
        (row["libreta_players"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().map(::LogbookPlayer),
        playerOrder,
    )
    fun count(counter: LogbookCounter) = row.count(counter.column)
    val played = count(LogbookCounter.Wins).toLong() + count(LogbookCounter.Draws) + count(LogbookCounter.Losses)
    val goalsFor = players.sumOf { it.count(LogbookCounter.Goals).toLong() } + count(LogbookCounter.OwnGoals) + row.count("archived")
    val difference = goalsFor - count(LogbookCounter.Conceded)
    fun withCounter(playerId: String?, counter: LogbookCounter, value: Int): LogbookTeam {
        val updated = if (playerId == null) {
            row + (counter.column to JsonPrimitive(value))
        } else {
            val players = (row["libreta_players"] as? JsonArray).orEmpty().map { player ->
                if (player is JsonObject && player.text("id") == playerId) {
                    JsonObject(player + (counter.column to JsonPrimitive(value)))
                } else player
            }
            row + ("libreta_players" to JsonArray(players))
        }
        return LogbookTeam(JsonObject(updated))
    }

    val empty = played == 0L && goalsFor == 0L && count(LogbookCounter.Conceded) == 0 &&
        players.all { it.count(LogbookCounter.Assists) == 0 && it.count(LogbookCounter.Mvp) == 0 }
}

internal class LogbookPlayer(private val row: JsonObject) {
    val id = requireNotNull(row.text("id"))
    val name = row.text("name").orEmpty()
    val position = row.text("pos").orEmpty()
    val shirt = row.text("shirt_number")?.toIntOrNull()
    val avatarStyle = row.text("avatar_style") ?: "light"
    val maradona = row.text("maradona_avatar") == "true"
    val captain = row.text("is_captain") == "true"
    val favorite = row.text("is_favorite") == "true"
    val sortOrder = row.count("sort_order")
    val createdAt = row.text("created_at").orEmpty()
    fun count(counter: LogbookCounter) = row.count(counter.column)
}

internal class LogbookRepository(private val client: SupabaseClient, private val userId: String) {
    suspend fun teams(): List<LogbookTeam> = buildList {
        val pageSize = 100
        var start = 0L
        do {
            val page = client.from("libreta_teams").select(
                Columns.raw("*,libreta_players(*)"),
            ) {
                filter { eq("user_id", userId) }
                order("created_at", Order.DESCENDING)
                order("id", Order.ASCENDING)
                range(start, start + pageSize - 1)
            }.decodeList<JsonObject>()
            addAll(page.map(::LogbookTeam))
            start += page.size
        } while (page.size == pageSize)
    }

    suspend fun saveTeam(id: String?, name: String, game: String, formation: String): String {
        val details = buildJsonObject {
            put("name", name)
            put("game", game)
            put("formation", formation)
        }
        val table = client.from("libreta_teams")
        if (id == null) {
            val newTeam = JsonObject(details + buildJsonObject {
                put("user_id", userId)
                put("player_order_mode", "goals")
            })
            return requireNotNull(table.insert(newTeam) { select(Columns.list("id")) }
                .decodeList<JsonObject>().single().text("id"))
        }
        table.update(details) {
            filter { eq("id", id); eq("user_id", userId) }
            select(Columns.list("id"))
        }.decodeList<JsonObject>().single()
        return id
    }

    suspend fun savePlayer(teamId: String, player: LogbookPlayerDraft) {
        client.postgrest.rpc("libreta_save_roster_player", buildJsonObject {
            put("p_team_id", teamId)
            put("p_player_id", player.id?.let(::JsonPrimitive) ?: kotlinx.serialization.json.JsonNull)
            put("p_name", player.name.trim())
            put("p_position", player.position)
            put("p_shirt", player.shirt.toInt())
            put("p_avatar", player.avatar)
            put("p_maradona", player.maradona)
            put("p_captain", player.captain)
            put("p_favorite", player.favorite)
        })
    }

    suspend fun changeCounter(teamId: String, playerId: String?, counter: LogbookCounter, old: Int, delta: Int) {
        val table = client.from(if (playerId == null) "libreta_teams" else "libreta_players")
        table.update(buildJsonObject { put(counter.column, old + delta) }) {
            filter {
                eq("id", playerId ?: teamId)
                if (playerId == null) eq("user_id", userId) else eq("team_id", teamId)
                // A simultaneous edit must not overwrite the value saved by another client.
                eq(counter.column, old)
            }
            select(Columns.list("id"))
        }.decodeList<JsonObject>().single()
    }

    suspend fun reorderPlayers(teamId: String, ids: List<String>) {
        client.postgrest.rpc("libreta_reorder_players", buildJsonObject {
            put("p_team_id", teamId)
            put("p_ids", JsonArray(ids.map { JsonPrimitive(it) }))
        })
    }

    suspend fun deletePlayer(id: String) {
        client.postgrest.rpc("libreta_delete_player", buildJsonObject { put("p_player_id", id) })
    }

    suspend fun deleteTeam(id: String) {
        client.from("libreta_teams").delete {
            filter { eq("id", id); eq("user_id", userId) }
            select(Columns.list("id"))
        }.decodeList<JsonObject>().single()
    }
}
