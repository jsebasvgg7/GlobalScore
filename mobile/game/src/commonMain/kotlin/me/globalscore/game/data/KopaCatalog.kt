package me.globalscore.game.data

import kotlinx.serialization.json.*
import globalscore.game.generated.resources.Res
import me.globalscore.game.domain.*

data class KopaLeague(val id: String, val name: String, val country: String, val mapAsset: String)
data class KopaTeam(val id: String, val leagueId: String, val name: String, val description: String,
                    val primary: Int, val secondary: Int, val crestPattern: String)

data class KopaCatalog(val leagues: List<KopaLeague>, val teams: List<KopaTeam>, val players: List<KopaPlayer> = emptyList()) {
    init {
        require(leagues.size == 5 && leagues.map { it.id }.toSet() == setOf("spain", "anglo", "germa", "calcio", "jogo"))
        require(leagues.map { it.mapAsset }.distinct().size == 5)
        require(teams.size == 70 && teams.map { it.id }.distinct().size == 70)
        require(teams.all { team -> leagues.any { it.id == team.leagueId } && team.id.isNotBlank() && team.name.isNotBlank() && team.description.isNotBlank() && ((team.crestPattern == "solid" && team.primary == team.secondary) || (team.crestPattern == "split_vertical" && team.primary != team.secondary)) })
        require(leagues.all { league -> teams.count { it.leagueId == league.id } == 14 })
        if (players.isNotEmpty()) {
            require(players.map { it.id }.distinct().size == players.size && players.map { it.runtimeId }.distinct().size == players.size)
            require(players.all { player -> teams.any { it.id == player.teamId } })
            val teamLeagues = teams.associate { it.id to it.leagueId }
            players.groupBy { teamLeagues.getValue(it.teamId) }.forEach { (leagueId, members) ->
                require(members.size == 210)
                teams.filter { it.leagueId == leagueId }.forEach { team ->
                    val roster = members.filter { it.teamId == team.id }
                    require(roster.size == 15 && roster.map { it.number }.distinct().size == 15)
                    require(roster.groupingBy { it.position }.eachCount() == mapOf(Position.GK to 2, Position.DEF to 4, Position.MID to 5, Position.ATT to 4))
                }
            }
        }
    }
    private val birthDates by lazy { players.mapNotNull { player -> player.birthDate?.let { player.id to it } }.toMap() }

    fun birthDateFor(player: Player): String? = player.catalogId?.let(birthDates::get) ?: player.birthDate

    fun league(id: String) = leagues.first { it.id == id }
    fun team(id: String) = teams.first { it.id == id }
    fun teamsIn(leagueId: String) = teams.filter { it.leagueId == leagueId }

    fun squad(teamId: String, offset: Int): Squad {
        val team = team(teamId)
        val roster = players.filter { it.teamId == teamId }
        if (roster.isEmpty()) return PrototypeTeams.team(team.name, 68, offset)
        val members = roster.map { it.player() }
        val formation = Formation.F221
        val selected = mutableListOf<Int>()
        formation.positions.forEach { position ->
            selected += members.filter { it.position == position && it.id !in selected }
                .sortedWith(compareByDescending<Player> { it.rating }.thenBy { it.number }).first().id
        }
        return Squad(Team(team.name, members), selected, formation)
    }

    companion object {
        private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
        private fun color(hex: String): Int {
            require(hex.matches(Regex("#[0-9A-Fa-f]{6}")))
            return (0xFF000000L or hex.drop(1).toLong(16)).toInt()
        }
        fun decode(leaguesText: String, teamsText: String, playersText: String? = null): KopaCatalog =
            decode(leaguesText, teamsText, listOfNotNull(playersText))

        fun decode(leaguesText: String, teamsText: String, playerDocuments: List<String>): KopaCatalog {
            val leagues = Json.parseToJsonElement(leaguesText).jsonObject
            val teams = Json.parseToJsonElement(teamsText).jsonObject
            require(leagues.getValue("version").jsonPrimitive.int == 1 && teams.getValue("version").jsonPrimitive.int == 1)
            val documents = playerDocuments.map { Json.parseToJsonElement(it).jsonObject }
            val documentedLeagues = documents.map { it.text("leagueId") }
            require(documentedLeagues.distinct().size == documentedLeagues.size)
            require(documentedLeagues.all { id -> leagues.getValue("leagues").jsonArray.any { it.jsonObject.text("id") == id } })
            return KopaCatalog(
                leagues.getValue("leagues").jsonArray.map { element -> element.jsonObject.let { KopaLeague(it.text("id"), it.text("name"), it.text("country"), it.text("mapAsset")) } },
                teams.getValue("teams").jsonArray.map { element -> element.jsonObject.let {
                    val colors = it.getValue("colors").jsonArray
                    require(colors.size in 1..2)
                    KopaTeam(it.text("id"), it.text("leagueId"), it.text("name"), it.text("description"), color(colors[0].jsonPrimitive.content), color(colors.last().jsonPrimitive.content), it.text("crestPattern"))
                } },
                documents.flatMap { document ->
                    require(document.getValue("version").jsonPrimitive.int == 1)
                    document.getValue("players").jsonArray.also { require(it.size == 210) }.map { value -> value.jsonObject.let {
                        val player = KopaPlayer(it.text("id"), it.getValue("runtimeId").jsonPrimitive.int, it.text("teamId"), it.getValue("number").jsonPrimitive.int,
                            it.text("name"), Position.valueOf(it.text("position")), it.getValue("baseRating").jsonPrimitive.int, it.getValue("projection").jsonPrimitive.int,
                            it["birthDate"]?.jsonPrimitive?.contentOrNull)
                        require(teams.getValue("teams").jsonArray.any { team -> team.jsonObject.let { entry ->
                            entry.text("id") == player.teamId && entry.text("leagueId") == document.text("leagueId")
                        } })
                        player
                    } }
                }
            )
        }
        suspend fun load() = decode(
            Res.readBytes("files/kopa/leagues.json").decodeToString(), Res.readBytes("files/kopa/teams.json").decodeToString(),
            listOf(Res.readBytes("files/kopa/players/spain.json").decodeToString(), Res.readBytes("files/kopa/players/anglo.json").decodeToString(),
                Res.readBytes("files/kopa/players/calcio.json").decodeToString(), Res.readBytes("files/kopa/players/germa.json").decodeToString(),
                Res.readBytes("files/kopa/players/jogo.json").decodeToString()))
    }
}
