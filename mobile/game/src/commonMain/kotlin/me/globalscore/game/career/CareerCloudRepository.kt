package me.globalscore.game.career

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*

data class CloudIdentity(val id: String, val email: String)
data class RemoteCareer(val revision: Long, val book: CareerBook)
data class SyncCheckpoint(val revision: Long, val book: CareerBook)
data class CareerCopy(val name: String, val key: String, val date: String, val summary: String,
                      val fileCount: Int = 1, val readable: Boolean = true)
data class CareerCopyPreview(val copy: CareerCopy, val currentSummary: String, val sameAsCurrent: Boolean, val hasCareers: Boolean)
interface CareerCloudGateway {
    suspend fun fetch(owner: String): RemoteCareer?
    suspend fun push(owner: String, expectedRevision: Long, book: CareerBook): RemoteCareer?
}
data class KopaPreferences(val trainerName: String = "", val matchSpeed: Int = 1) {
    init {
        require(trainerName.length <= 40 && trainerName.none { it.isISOControl() })
        require(matchSpeed in 1..2)
    }
}

interface CareerWorkspace {
    suspend fun preferences(owner: String): KopaPreferences
    suspend fun preferences(owner: String, value: KopaPreferences)
    fun store(owner: String?): CareerStore
    suspend fun checkpoint(owner: String): SyncCheckpoint?
    suspend fun checkpoint(owner: String, value: SyncCheckpoint)
    suspend fun archive(owner: String, book: CareerBook): String?
    suspend fun deleteCopies(owner: String, expected: List<CareerCopy>): Int
    suspend fun archives(owner: String): List<String>
    suspend fun copyInfo(owner: String): List<CareerCopy>
    suspend fun archiveBook(owner: String, name: String): CareerBook
    suspend fun recoveryPending(owner: String): Boolean
    suspend fun recoveryPending(owner: String, pending: Boolean)
}
enum class SyncAction { ACKNOWLEDGE, UPLOAD, DOWNLOAD, CONFLICT }
object CareerSyncRules {
    fun decide(local: CareerBook, remote: RemoteCareer?, baseline: SyncCheckpoint?, recoveryPending: Boolean = false): SyncAction {
        if (remote?.book == local) return SyncAction.ACKNOWLEDGE
        if (recoveryPending) return SyncAction.CONFLICT
        if (remote == null) return if (baseline == null) SyncAction.UPLOAD else SyncAction.CONFLICT
        if (baseline == null) return if (local.seasons.isEmpty()) SyncAction.DOWNLOAD else SyncAction.CONFLICT
        if (local == baseline.book) return SyncAction.DOWNLOAD
        if (remote.book == baseline.book) return SyncAction.UPLOAD
        return SyncAction.CONFLICT
    }
}
internal inline fun <T> withCareerSyncDiagnostic(stage: String, block: () -> T): T {
    try {
        return block()
    } catch (timeout: TimeoutCancellationException) {
        println("KOPA sync [$stage]: timeout")
        throw timeout
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        println("KOPA sync [$stage]: ${failure::class.simpleName}")
        throw failure
    }
}

private val hostedCareerCloudUrls = setOf(
    "https://gagshqbqyrxdobfmmuog.supabase.co",
    "https://auquyjigjceqzwpjbbff.supabase.co",
)

class CareerCloudRepository(
    private val client: SupabaseClient,
    private val hostedOwner: String? = null,
) : CareerCloudGateway {
    val accountManagedByHost: Boolean get() = hostedOwner != null
    val syncEnabled: Boolean get() = !accountManagedByHost ||
        client.supabaseUrl.trimEnd('/') in hostedCareerCloudUrls
    fun identity(): CloudIdentity? = client.auth.currentUserOrNull()?.let { CloudIdentity(it.id, it.email.orEmpty()) }
    suspend fun initialize(): CloudIdentity? = withTimeout(15_000) {
        hostedOwner?.let { owner -> return@withTimeout requireNotNull(identity()).also { check(it.id == owner) } }
        if (!client.auth.loadFromStorage(autoRefresh = false)) client.auth.clearSession()
        identity()
    }
    suspend fun signIn(email: String, password: String): CloudIdentity = withTimeout(20_000) {
        check(!accountManagedByHost)
        client.auth.signInWith(Email) { this.email = email.trim(); this.password = password }
        requireNotNull(identity())
    }
    suspend fun signOut() {
        check(!accountManagedByHost)
        client.auth.clearSession()
    }
    private fun requireOwner(owner: String) { check(identity()?.id == owner) { "La sesión cambió." } }
    private suspend fun refreshSession(owner: String) = withCareerSyncDiagnostic("session-refresh") {
        check(syncEnabled && (hostedOwner == null || owner == hostedOwner))
        requireOwner(owner)
        if (!accountManagedByHost) client.auth.refreshCurrentSession()
        requireOwner(owner)
    }

    override suspend fun fetch(owner: String): RemoteCareer? = withTimeout(15_000) {
        refreshSession(owner)
        val rows = withCareerSyncDiagnostic("remote-read") {
            client.from("game_career_saves").select { filter { eq("owner_id", owner) } }.decodeList<JsonObject>()
        }
        withCareerSyncDiagnostic("remote-decode") {
            requireOwner(owner)
            rows.singleOrNull()?.let { row -> RemoteCareer(row.getValue("revision").jsonPrimitive.long,
                CareerCodec.decode(row.getValue("payload").toString())) }
        }
    }

    override suspend fun push(owner: String, expectedRevision: Long, book: CareerBook): RemoteCareer? = withTimeout(15_000) {
        refreshSession(owner)
        val snapshot = withCareerSyncDiagnostic("local-encode") {
            Json.parseToJsonElement(CareerCodec.encode(book))
        }
        withCareerSyncDiagnostic("remote-write") {
            val function = if (accountManagedByHost) "save_hosted_game_careers" else "save_game_careers"
            val result = client.postgrest.rpc(function, buildJsonObject {
                if (accountManagedByHost) put("expected_owner", owner)
                put("expected_revision", expectedRevision)
                put("snapshot", snapshot)
            }).decodeAs<JsonObject>()
            requireOwner(owner)
            if (result.getValue("status").jsonPrimitive.content == "conflict") null
            else RemoteCareer(result.getValue("revision").jsonPrimitive.long, book)
        }
    }
}
