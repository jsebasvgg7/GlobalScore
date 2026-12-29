package me.globalscore.game

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.postgrest.Postgrest
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import kotlinx.coroutines.withTimeout

class GameEnvironment(private val url: String, private val publicKey: String) {
    fun careerCloud() = me.globalscore.game.career.CareerCloudRepository(client)
    init {
        require(url == "https://gagshqbqyrxdobfmmuog.supabase.co") {
            "El juego solo puede conectarse a globalscore-test."
        }
        require(publicKey.isNotBlank())
    }

    private val client by lazy {
        createSupabaseClient(url, publicKey) {
            install(Auth) {
                autoLoadFromStorage = false
                alwaysAutoRefresh = false
            }
            install(Postgrest)
        }
    }

    suspend fun checkConnection() {
        val http = HttpClient()
        try {
            val response = withTimeout(15_000) {
                http.get("$url/auth/v1/settings") {
                    header("apikey", publicKey)
                }
            }
            check(response.status.value == 200) { "No se pudo verificar el entorno de test." }
        } finally {
            http.close()
        }
    }
}
