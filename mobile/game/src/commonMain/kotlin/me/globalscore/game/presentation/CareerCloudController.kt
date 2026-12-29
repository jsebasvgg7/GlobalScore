package me.globalscore.game.presentation

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.TimeSource
import me.globalscore.game.career.*

enum class CloudStatus(val label: String) {
    LOCAL("Guardado en este teléfono"), GUEST("Invitado · Solo en este teléfono"), PENDING("Sincronización pendiente"),
    SYNCED("Sincronizado"), RESTORED("Revisión pendiente · Sincronización automática pausada"), CONFLICT("Conflicto entre versiones"), ERROR("Sincronización no disponible")
}

class CareerCloudController : ViewModel() {
    var identity by mutableStateOf<CloudIdentity?>(null); private set
    var status by mutableStateOf(CloudStatus.GUEST); private set
    var busy by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null); private set
    var initialized by mutableStateOf(false); private set
    var copies by mutableStateOf<List<CareerCopy>>(emptyList()); private set
    var recoveryPending by mutableStateOf(false); private set
    var preview by mutableStateOf<CareerCopyPreview?>(null); private set
    private var previewBook: CareerBook? = null
    var hasConflict by mutableStateOf(false); private set
    private var remoteConflict: RemoteCareer? = null
    val canUseRemote: Boolean get() = hasConflict && remoteConflict != null
    val remoteCareerCount: Int get() = remoteConflict?.book?.careers?.size ?: 0
    var preferences by mutableStateOf(KopaPreferences()); private set
    var preferencesMessage by mutableStateOf<String?>(null); private set
    val trainerName: String get() = preferences.trainerName.ifBlank { identity?.email?.substringBefore('@').orEmpty() }
    private lateinit var repository: CareerCloudRepository
    private lateinit var workspace: CareerWorkspace
    private lateinit var controller: MatchController
    private var configured = false
    val isConfigured: Boolean get() = configured
    private var polling = false
    private var hostedUploadRunning = false
    private var refreshHosted = false
    private var hostedAttached = false
    private var lastHostedAttempt = TimeSource.Monotonic.markNow()
    private var checkedHostedCloud by mutableStateOf(false)
    val checkingHostedCloud get() = syncEnabled && accountManagedByHost && !checkedHostedCloud
    val accountManagedByHost get() = configured && repository.accountManagedByHost
    val syncEnabled get() = configured && repository.syncEnabled

    fun initialize(repo: CareerCloudRepository, files: CareerWorkspace, matchController: MatchController) {
        if (!configured) {
            repository = repo
            workspace = files
            controller = matchController
            configured = true
            controller.onSaved = { if (syncEnabled && identity != null && !hasConflict) status = if (recoveryPending) CloudStatus.RESTORED else CloudStatus.PENDING }
        }
        if (initialized || busy) return
        busy = true
        viewModelScope.launch {
            try {
                identity = repository.initialize()
                loadPreferences(identity?.id)
                recoveryPending = identity?.id?.let { workspace.recoveryPending(it) } ?: false
                copies = identity?.id?.let { workspace.copyInfo(it) } ?: emptyList()
                controller.initialize(workspace.store(identity?.id))
                initialized = true
                status = if (!syncEnabled) CloudStatus.LOCAL else if (identity == null) CloudStatus.GUEST else if (recoveryPending) CloudStatus.RESTORED else CloudStatus.PENDING
                message = null
                if (syncEnabled && !polling) {
                    polling = true
                    viewModelScope.launch {
                        while (true) {
                            delay(if (accountManagedByHost) 2_000 else 30_000)
                            if (accountManagedByHost) synchronizeHosted()
                            else if (identity != null && controller.scopeAvailable && !controller.settingsOpen && !controller.externalBusy && !busy && !hasConflict && !recoveryPending && preview == null) automaticSync()
                        }
                    }
                }
            } catch (_: TimeoutCancellationException) {
                status = CloudStatus.ERROR
                message = "La sesión tardó demasiado en abrir. Reintenta."
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { status = CloudStatus.ERROR; message = "No se pudo recuperar la sesión. Reintenta." }
            finally { busy = false }
        }
    }
    fun setHostedActive(active: Boolean) {
        hostedAttached = active
        if (active) {
            refreshHosted = true
            synchronizeHosted()
        }
    }

    fun synchronizeHosted() {
        if (!accountManagedByHost || !syncEnabled || !initialized || !controller.ready ||
            !hostedAttached || !controller.foreground || busy || hostedUploadRunning ||
            controller.externalBusy || controller.settingsOpen || hasConflict || recoveryPending || preview != null
        ) return
        val owner = identity?.id ?: return
        val canDownload = controller.scopeAvailable
        val elapsed = lastHostedAttempt.elapsedNow().inWholeSeconds
        val interval = if (status == CloudStatus.PENDING) 5 else 30
        if (controller.busy || (!refreshHosted && checkedHostedCloud && elapsed < interval)) return
        if (!canDownload && status != CloudStatus.PENDING) return

        refreshHosted = false
        lastHostedAttempt = TimeSource.Monotonic.markNow()
        if (canDownload) controller.externalBusy = true
        hostedUploadRunning = true
        viewModelScope.launch {
            try {
                syncNow(owner, allowDownload = canDownload)
            } catch (_: TimeoutCancellationException) {
                status = CloudStatus.PENDING
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                status = CloudStatus.PENDING
            } finally {
                if (canDownload) {
                    checkedHostedCloud = true
                    controller.externalBusy = false
                }
                hostedUploadRunning = false
            }
        }
    }

    fun retryInitialization() { initialize(repository, workspace, controller) }
    private fun operation(failureMessage: String = "No se pudo completar. Guardado local intacto.", block: suspend () -> Unit) {
        if (busy || hostedUploadRunning || !controller.cloudOperationsAvailable || controller.externalBusy) return
        busy = true
        controller.externalBusy = true
        message = null
        viewModelScope.launch {
            try { block() }
            catch (_: TimeoutCancellationException) {
                status = CloudStatus.ERROR
                message = "La conexión tardó demasiado. Reintenta."
            }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                status = CloudStatus.ERROR
                message = failureMessage
            }
            finally { controller.externalBusy = false; busy = false }
        }
    }
    fun signIn(email: String, password: String) = operation {
        val user = repository.signIn(email, password)
        loadPreferences(user.id)
        identity = user
        hasConflict = false
        remoteConflict = null
        copies = emptyList()
        preview = null
        previewBook = null
        recoveryPending = workspace.recoveryPending(user.id)
        controller.switchStorage(workspace.store(user.id))
        status = CloudStatus.PENDING
        syncNow(user.id)
    }
    fun signOut() = operation {
        repository.signOut()
        identity = null
        loadPreferences(null)
        hasConflict = false
        remoteConflict = null
        copies = emptyList()
        preview = null
        previewBook = null
        recoveryPending = false
        controller.switchStorage(workspace.store(null))
        status = CloudStatus.GUEST
    }
    private fun applyPreferences(value: KopaPreferences) {
        preferences = value
        controller.defaultMatchSpeed = value.matchSpeed
    }

    private suspend fun loadPreferences(owner: String?) {
        preferencesMessage = null
        try {
            applyPreferences(owner?.let { workspace.preferences(it) } ?: KopaPreferences())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            applyPreferences(KopaPreferences())
            preferencesMessage = "No se pudieron leer las preferencias guardadas."
        }
    }

    fun updatePreferences(value: KopaPreferences) {
        val owner = identity?.id ?: return
        operation {
            preferencesMessage = null
            try {
                workspace.preferences(owner, value)
                applyPreferences(value)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                preferencesMessage = "No se pudieron guardar los cambios. Vuelve a intentarlo."
            }
        }
    }

    private suspend fun acknowledge(owner: String, remote: RemoteCareer) {
        withCareerSyncDiagnostic("local-checkpoint-write") {
            workspace.checkpoint(owner, SyncCheckpoint(remote.revision, remote.book))
            if (workspace.recoveryPending(owner)) workspace.recoveryPending(owner, false)
        }
        recoveryPending = false
        hasConflict = false
        remoteConflict = null
        status = if (controller.book == remote.book) CloudStatus.SYNCED else CloudStatus.PENDING
    }
    private suspend fun conflict(owner: String, remote: RemoteCareer?) {
        remoteConflict = remote
        hasConflict = true
        status = CloudStatus.CONFLICT
        if (accountManagedByHost) {
            val local = controller.book
            if (local.seasons.isNotEmpty()) workspace.archive(owner, local)
            if (remote != null && remote.book.seasons.isNotEmpty()) workspace.archive(owner, remote.book)
        }
        copies = workspace.copyInfo(owner)
    }
    private suspend fun syncNow(owner: String, explicitReview: Boolean = false, allowDownload: Boolean = true) {
        withCareerSyncDiagnostic("session-identity") { check(repository.identity()?.id == owner) }
        recoveryPending = withCareerSyncDiagnostic("local-recovery-state") { workspace.recoveryPending(owner) }
        if (recoveryPending && !explicitReview) {
            status = CloudStatus.RESTORED
            copies = withCareerSyncDiagnostic("local-backups") { workspace.copyInfo(owner) }
            return
        }
        val local = controller.book
        val baseline = withCareerSyncDiagnostic("local-checkpoint-read") { workspace.checkpoint(owner) }
        val remote = repository.fetch(owner)
        when (CareerSyncRules.decide(local, remote, baseline, recoveryPending)) {
            SyncAction.ACKNOWLEDGE -> acknowledge(owner, requireNotNull(remote))
            SyncAction.DOWNLOAD -> {
                if (!allowDownload) return
                val download = requireNotNull(remote)
                withCareerSyncDiagnostic("local-install") {
                    if (local.seasons.isNotEmpty()) workspace.archive(owner, local)
                    controller.installCloudBook(download.book)
                }
                acknowledge(owner, download)
            }
            SyncAction.UPLOAD -> {
                if (accountManagedByHost && remote == null && local.seasons.isEmpty()) {
                    status = if (controller.book == local) CloudStatus.SYNCED else CloudStatus.PENDING
                    return
                }
                val saved = repository.push(owner, remote?.revision ?: 0, local)
                if (saved == null) conflict(owner, repository.fetch(owner)) else acknowledge(owner, saved)
            }
            SyncAction.CONFLICT -> conflict(owner, remote)
        }
        copies = withCareerSyncDiagnostic("local-backups") { workspace.copyInfo(owner) }
    }
    fun synchronize() = synchronize(explicitReview = true)
    private fun automaticSync() = synchronize(explicitReview = false)

    private fun synchronize(explicitReview: Boolean) = operation("No se pudo sincronizar. Guardado local intacto.") {
        if (syncEnabled) identity?.id?.let { syncNow(it, explicitReview) }
    }
    fun resolve(keepLocal: Boolean) = operation {
        val owner = requireNotNull(identity).id
        check(hasConflict && repository.identity()?.id == owner)
        val remote = remoteConflict
        val latest = repository.fetch(owner)
        if (latest != remote) {
            conflict(owner, latest)
            return@operation
        }
        if (remote?.book == controller.book) {
            acknowledge(owner, remote)
            return@operation
        }
        workspace.archive(owner, controller.book)
        remote?.let { workspace.archive(owner, it.book) }
        if (keepLocal) {
            val saved = repository.push(owner, remote?.revision ?: 0, controller.book)
            if (saved == null) conflict(owner, repository.fetch(owner)) else acknowledge(owner, saved)
        } else {
            requireNotNull(remote)
            controller.installCloudBook(remote.book)
            acknowledge(owner, remote)
        }
        copies = workspace.copyInfo(owner)
    }
    fun importGuest() = operation {
        val owner = requireNotNull(identity).id
        check(!accountManagedByHost)
        val guest = workspace.store(null).load().book
        val local = controller.book
        val unique = guest.seasons.filter { imported -> local.seasons.none { it.id == imported.id } }
        check(unique.size == guest.seasons.size) { "Una carrera ya existe en esta cuenta." }
        if (unique.isEmpty()) {
            message = "No hay carreras nuevas de invitado para vincular."
            return@operation
        }
        workspace.archive(owner, local)
        controller.installCloudBook(local.copy(
            seasons = local.seasons + unique,
            selectedId = local.selectedId ?: guest.selectedId,
            markets = local.markets + guest.markets,
            marketFormat = local.marketFormat || guest.marketFormat,
            calendarMarketFormat = local.calendarMarketFormat || guest.calendarMarketFormat
        ))
        status = CloudStatus.PENDING
        syncNow(owner)
    }
    fun deleteCareer(owner: String, expected: List<Season>) = operation("No se pudo eliminar la carrera. Su guardado se conserva; reintenta.") {
        check(identity?.id == owner)
        if (controller.book.careers[expected.first().careerId] != expected) {
            message = "La carrera cambió. Revisa sus datos antes de eliminarla."
            return@operation
        }
        val result = CareerMaintenance(workspace).deleteCareer(owner, controller.book, expected, controller::installCloudBook)
        recoveryPending = recoveryPending || result
        status = when {
            !syncEnabled -> CloudStatus.LOCAL
            hasConflict -> CloudStatus.CONFLICT
            recoveryPending -> CloudStatus.RESTORED
            else -> CloudStatus.PENDING
        }
        message = if (syncEnabled && recoveryPending) "Carrera eliminada en este teléfono. Revisa la nube para confirmar qué versión conservar." else "Carrera eliminada."
    }
    fun deleteCopies(owner: String, expected: List<CareerCopy>) = operation("No se pudo completar el borrado. Revisa las copias que siguen en la lista antes de reintentar.") {
        check(identity?.id == owner)
        preview = null
        previewBook = null
        try {
            val count = workspace.deleteCopies(owner, expected)
            message = if (count == 1) "Respaldo eliminado de este teléfono." else "$count archivos de respaldo eliminados de este teléfono."
        } finally { copies = workspace.copyInfo(owner) }
    }
    fun previewCopy(copy: CareerCopy) = operation {
        val owner = requireNotNull(identity).id
        val book = workspace.archiveBook(owner, copy.name)
        previewBook = book
        preview = CareerCopyPreview(copy, CareerCopyRules.summary(controller.book), CareerCopyRules.sameContent(controller.book, book), book.seasons.isNotEmpty())
    }
    fun dismissPreview() {
        if (!busy) { preview = null; previewBook = null }
    }
    fun restorePreview() = operation {
        val owner = requireNotNull(identity).id
        val recovered = requireNotNull(previewBook)
        if (CareerCopyRules.sameContent(controller.book, recovered)) {
            message = "Esta versión ya está activa. No se creó ninguna copia."
        } else {
            require(recovered.seasons.isNotEmpty())
            recoveryPending = true
            CareerRecovery(workspace).restore(owner, controller.book, recovered, controller::installCloudBook)
            hasConflict = false
            remoteConflict = null
            status = if (syncEnabled) CloudStatus.RESTORED else CloudStatus.LOCAL
            message = if (syncEnabled) "Versión recuperada solo en este teléfono. Revisa la nube y elige qué conservar antes de sincronizar." else "Versión recuperada en este teléfono."
        }
        preview = null
        previewBook = null
        copies = workspace.copyInfo(owner)
    }
}
