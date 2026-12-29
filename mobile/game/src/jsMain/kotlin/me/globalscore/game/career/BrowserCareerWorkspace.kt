package me.globalscore.game.career

import kotlinx.browser.window
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.js.Date

class BrowserCareerWorkspace : CareerWorkspace {
    private val openLock = Mutex()
    private var database: dynamic = null

    private data class SavedCopy(val snapshot: String, val date: String)

    private data class Account(
        val current: String? = null,
        val previous: String? = null,
        val trainerName: String = "",
        val matchSpeed: Int = 1,
        val revision: Long = 0,
        val baseline: String? = null,
        val recovery: Boolean = false,
        val copies: Map<String, SavedCopy> = emptyMap(),
    )

    private fun decodeAccount(value: String): Account {
        val json = Json.parseToJsonElement(value).jsonObject
        fun string(key: String) = json[key]?.jsonPrimitive?.contentOrNull
        return Account(
            current = string("current"),
            previous = string("previous"),
            trainerName = json.getValue("trainerName").jsonPrimitive.content,
            matchSpeed = json.getValue("matchSpeed").jsonPrimitive.int,
            revision = json.getValue("revision").jsonPrimitive.long,
            baseline = string("baseline"),
            recovery = json.getValue("recovery").jsonPrimitive.boolean,
            copies = json.getValue("copies").jsonObject.mapValues { (_, value) ->
                val copy = value.jsonObject
                SavedCopy(copy.getValue("snapshot").jsonPrimitive.content, copy.getValue("date").jsonPrimitive.content)
            },
        )
    }

    private fun encodeAccount(value: Account): String = buildJsonObject {
        put("current", value.current)
        put("previous", value.previous)
        put("trainerName", value.trainerName)
        put("matchSpeed", value.matchSpeed)
        put("revision", value.revision)
        put("baseline", value.baseline)
        put("recovery", value.recovery)
        putJsonObject("copies") {
            value.copies.forEach { (name, copy) ->
                putJsonObject(name) {
                    put("snapshot", copy.snapshot)
                    put("date", copy.date)
                }
            }
        }
    }.toString()

    private fun ownerKey(owner: String?): String {
        if (owner == null) return "guest"
        require(owner.matches(Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")))
        return owner
    }

    private suspend fun database(): dynamic = openLock.withLock {
        if (database == null) {
            database = suspendCoroutine<Any> { continuation ->
                val request = window.asDynamic().indexedDB.open("globalscore-kopa", 1)
                request.onupgradeneeded = { _: dynamic -> request.result.createObjectStore("accounts") }
                request.onsuccess = { _: dynamic -> continuation.resume(request.result.unsafeCast<Any>()) }
                request.onerror = { _: dynamic -> continuation.resumeWithException(storageError()) }
            }
        }
        database
    }

    private fun storageError() = IllegalStateException("No se pudo acceder al guardado de KOPA del navegador.")

    private suspend fun access(owner: String?, update: ((Account) -> Account)? = null): Account {
        val key = ownerKey(owner)
        val db = database()
        return suspendCoroutine { continuation ->
            val transaction = db.transaction("accounts", if (update == null) "readonly" else "readwrite")
            val bucket = transaction.objectStore("accounts")
            val request = bucket.get(key)
            var account = Account()
            var failure: Exception? = null
            transaction.oncomplete = { _: dynamic -> continuation.resume(account) }
            transaction.onabort = { _: dynamic -> continuation.resumeWithException(failure ?: storageError()) }
            request.onsuccess = { _: dynamic ->
                try {
                    val stored = request.result as? String
                    account = stored?.let { decodeAccount(it) } ?: Account()
                    if (update != null) bucket.put(encodeAccount(update(account)), key)
                } catch (error: Exception) {
                    failure = error
                    transaction.abort()
                }
            }
        }
    }

    override fun store(owner: String?): CareerStore = object : CareerStore {
        private var loaded = false
        private var expected: String? = null

        override suspend fun load(): LoadedCareer {
            val account = access(owner)
            val current = account.current
            val result = if (current == null) {
                account.previous?.let { LoadedCareer(CareerCodec.decode(it), true) } ?: LoadedCareer(CareerBook())
            } else {
                try {
                    LoadedCareer(CareerCodec.decode(current))
                } catch (error: IncompatibleCareer) {
                    throw error
                } catch (error: Exception) {
                    val previous = account.previous ?: throw error
                    LoadedCareer(CareerCodec.decode(previous), true)
                }
            }
            expected = current
            loaded = true
            return result
        }

        override suspend fun save(book: CareerBook) {
            val snapshot = CareerCodec.encode(book)
            require(snapshot.encodeToByteArray().size <= 8_000_000)
            CareerCodec.decode(snapshot)
            access(owner) { account ->
                check(loaded && account.current == expected) { "La carrera cambió en otra pestaña. Vuelve a abrir KOPA." }
                val previous = account.current?.takeIf { runCatching { CareerCodec.decode(it) }.isSuccess }
                account.copy(current = snapshot, previous = previous ?: account.previous)
            }
            expected = snapshot
        }
    }

    override suspend fun preferences(owner: String): KopaPreferences =
        access(owner).let { KopaPreferences(it.trainerName, it.matchSpeed) }

    override suspend fun preferences(owner: String, value: KopaPreferences) {
        access(owner) { it.copy(trainerName = value.trainerName, matchSpeed = value.matchSpeed) }
    }

    override suspend fun checkpoint(owner: String): SyncCheckpoint? =
        access(owner).let { account -> account.baseline?.let { SyncCheckpoint(account.revision, CareerCodec.decode(it)) } }

    override suspend fun checkpoint(owner: String, value: SyncCheckpoint) {
        require(value.revision > 0)
        access(owner) { it.copy(revision = value.revision, baseline = CareerCodec.encode(value.book)) }
    }

    override suspend fun recoveryPending(owner: String): Boolean = access(owner).recovery

    override suspend fun recoveryPending(owner: String, pending: Boolean) {
        access(owner) { it.copy(recovery = pending) }
    }

    override suspend fun archive(owner: String, book: CareerBook): String? {
        if (book.seasons.isEmpty()) return null
        var name = ""
        access(owner) { account ->
            val existing = account.copies.entries.firstOrNull { entry ->
                runCatching { CareerCopyRules.sameContent(CareerCodec.decode(entry.value.snapshot), book) }.getOrDefault(false)
            }
            name = existing?.key ?: "copy-${Date.now()}-${account.copies.size}"
            if (existing != null) account else account.copy(
                copies = account.copies + (name to SavedCopy(CareerCodec.encode(book), Date().toISOString())),
            )
        }
        return name
    }

    override suspend fun archives(owner: String): List<String> = copyInfo(owner).map { it.name }

    private fun copies(account: Account): List<CareerCopy> = account.copies.map { (name, data) ->
        runCatching {
            CareerCopy(name, name, data.date, CareerCopyRules.summary(CareerCodec.decode(data.snapshot)))
        }.getOrElse { CareerCopy(name, name, data.date, "Copia no legible en esta versión", readable = false) }
    }.reversed()

    override suspend fun copyInfo(owner: String): List<CareerCopy> = copies(access(owner))

    override suspend fun deleteCopies(owner: String, expected: List<CareerCopy>): Int {
        require(expected.isNotEmpty() && expected.map { it.key }.distinct().size == expected.size)
        access(owner) { account ->
            require(expected.all { it in copies(account) }) { "Las copias cambiaron. Revisa la lista antes de borrar." }
            account.copy(copies = account.copies - expected.map { it.key }.toSet())
        }
        return expected.size
    }

    override suspend fun archiveBook(owner: String, name: String): CareerBook =
        CareerCodec.decode(requireNotNull(access(owner).copies[name]).snapshot)
}
