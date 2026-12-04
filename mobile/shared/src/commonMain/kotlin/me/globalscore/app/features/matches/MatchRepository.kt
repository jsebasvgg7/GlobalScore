package me.globalscore.app.features.matches

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.json.*
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.Duration.Companion.minutes

internal data class Match(
    val id: String,
    val league: String,
    val home: String,
    val away: String,
    val time: String,
    val date: String,
    val homeLogo: String?,
    val awayLogo: String?,
    val leagueLogo: String?,
    val homeProbability: Int?,
    val drawProbability: Int?,
    val awayProbability: Int?,
    val deadline: String?,
    val knockout: Boolean,
    val kickoff: String? = null,
    val plusUntil: Instant? = null,
) {
    fun deadlineInstant(now: Instant = Clock.System.now()): Instant? {
        val start = kickoff?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        return if (plusUntil?.let { it > now } == true) start else start - 30.minutes
    }

    fun isClosed(now: Instant = Clock.System.now()): Boolean = deadlineInstant(now)?.let { now >= it } ?: true

}

internal data class Prediction(val home: Int, val away: Int, val advancing: String?)
internal data class MatchDashboard(
    val userId: String,
    val name: String,
    val avatar: String?,
    val banner: String?,
    val monthlyPoints: Int,
    val matches: List<Match>,
    val predictions: Map<String, Prediction>,
)

private fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
private fun JsonObject.number(key: String) = (get(key) as? JsonPrimitive)?.doubleOrNull?.toInt()

internal class MatchRepository(private val client: SupabaseClient) {
    suspend fun loadPlusExpiry(): Instant? = client.postgrest.rpc("get_my_plus_access")
        .decodeList<JsonObject>().firstOrNull()?.string("expires_at")?.let(Instant::parse)

    suspend fun loadPlusProbabilities(): Map<String, Triple<Int?, Int?, Int?>> =
        client.postgrest.rpc("get_my_plus_probabilities").decodeList<JsonObject>().associate { row ->
            requireNotNull(row.string("id")) to Triple(row.number("prob_home"), row.number("prob_draw"), row.number("prob_away"))
        }

    suspend fun loadProbabilityPreference(userId: String): Boolean {
        val preference = client.from("user_preferences").select(Columns.list("show_probabilities")) {
            filter { eq("user_id", userId) }
            limit(1)
        }.decodeList<JsonObject>().firstOrNull()
        return (preference?.get("show_probabilities") as? JsonPrimitive)?.booleanOrNull ?: true
    }

    suspend fun saveProbabilityPreference(userId: String, show: Boolean) {
        client.from("user_preferences").upsert(buildJsonObject {
            put("user_id", userId)
            put("show_probabilities", show)
            put("updated_at", Clock.System.now().toString())
        }) {
            onConflict = "user_id"
        }
    }

    suspend fun load(authId: String): MatchDashboard {
        val user = client.from("users").select {
            filter { eq("auth_id", authId) }
            limit(1)
        }.decodeList<JsonObject>().firstOrNull()
            ?: error("Tu cuenta todavía no tiene un perfil de GlobalScore.")
        val userId = requireNotNull(user.string("id"))
        val matches = readPages { start, end ->
            client.from("matches").select(Columns.list("id", "league", "home_team", "away_team", "time", "date", "home_team_logo_url", "away_team_logo_url", "league_logo_url", "deadline", "is_knockout", "kickoff_at")) {
                filter { eq("status", "pending") }
                order("id", Order.ASCENDING)
                range(start, end)
            }.decodeList<JsonObject>()
        }.map { row ->
            Match(
                id = requireNotNull(row.string("id")),
                league = row.string("league").orEmpty(),
                home = row.string("home_team").orEmpty(),
                away = row.string("away_team").orEmpty(),
                time = row.string("time").orEmpty().take(5),
                date = row.string("date").orEmpty(),
                homeLogo = row.string("home_team_logo_url"),
                awayLogo = row.string("away_team_logo_url"),
                leagueLogo = row.string("league_logo_url"),
                homeProbability = null,
                drawProbability = null,
                awayProbability = null,
                deadline = row.string("deadline"),
                kickoff = row.string("kickoff_at"),
                knockout = row.string("is_knockout") == "true",
            )
        }.sortedWith(compareBy(Match::date, Match::time))

        val predictions = matches.map(Match::id).chunked(50).flatMap { ids ->
            client.from("predictions").select {
                filter {
                    eq("user_id", userId)
                    isIn("match_id", ids)
                }
            }.decodeList<JsonObject>()
        }.mapNotNull { row ->
            val matchId = row.string("match_id") ?: return@mapNotNull null
            val home = row.number("home_score") ?: return@mapNotNull null
            val away = row.number("away_score") ?: return@mapNotNull null
            matchId to Prediction(home, away, row.string("predicted_advancing_team"))
        }.toMap()
        return MatchDashboard(
            userId, user.string("name").orEmpty().ifBlank { "GlobalScore" },
            user.string("avatar_url"), user.string("equipped_banner_url"), user.number("monthly_points") ?: 0, matches, predictions,
        )
    }

    suspend fun save(userId: String, match: Match, prediction: Prediction) {
        client.postgrest.rpc("save_match_prediction", buildJsonObject {
            put("p_match_id", match.id)
            put("p_user_id", userId)
            put("p_home_score", prediction.home)
            put("p_away_score", prediction.away)
            put("p_advancing", prediction.advancing?.let(::JsonPrimitive) ?: JsonNull)
        })
    }

    private suspend fun readPages(
        page: suspend (Long, Long) -> List<JsonObject>,
    ): List<JsonObject> {
        val result = mutableListOf<JsonObject>()
        do {
            val start = result.size.toLong()
            val next = page(start, start + 499)
            result.addAll(next)
        } while (next.size == 500)
        return result
    }
}

internal fun teamCode(name: String): String {
    val words = name.split(" ", "-", ".").filter(String::isNotBlank)
    val initials = words.joinToString("") { it.take(1) }
    return (if (initials.length >= 3) initials else words.joinToString("")).take(3).uppercase()
}
