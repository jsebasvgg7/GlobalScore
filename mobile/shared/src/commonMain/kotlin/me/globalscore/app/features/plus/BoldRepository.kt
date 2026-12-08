package me.globalscore.app.features.plus

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.*
import me.globalscore.app.core.supabase.SUPABASE_PUBLIC_KEY
import me.globalscore.app.core.supabase.SUPABASE_URL

internal class BoldRepository(private val database: SupabaseClient, private val authId: String) {
    private val http = HttpClient {
        install(HttpTimeout) { requestTimeoutMillis = 15000 }
    }

    suspend fun request(action: String, plan: String? = null, reference: String? = null): JsonObject {
        val session = database.auth.currentSessionOrNull()
            ?: error("Inicia sesión para continuar.")
        check(session.user?.id == authId) { "Tu sesión cambió. Vuelve a consultar el pago." }
        val token = session.accessToken
        val response = http.post("${SUPABASE_URL.trimEnd('/')}/functions/v1/bold-checkout") {
            bearerAuth(token)
            header("apikey", SUPABASE_PUBLIC_KEY)
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject {
                put("action", action)
                put("checkout_client", "native")
                plan?.let { put("plan", it) }
                reference?.let { put("reference", it) }
            }.toString())
        }
        val result = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        check(database.auth.currentSessionOrNull()?.user?.id == authId) { "Tu sesión cambió. Vuelve a consultar el pago." }
        if (!response.status.isSuccess()) error(result["error"]?.jsonPrimitive?.contentOrNull
            ?: "No pudimos consultar el pago. Inténtalo de nuevo.")
        return result
    }

    fun close() = http.close()
}
