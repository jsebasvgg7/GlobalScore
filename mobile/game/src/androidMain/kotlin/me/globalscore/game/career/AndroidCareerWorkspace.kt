package me.globalscore.game.career

import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

class AndroidCareerWorkspace(private val root: File) : CareerWorkspace {
    private fun account(owner: String): File {
        require(owner.matches(Regex("[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}")))
        return File(root, "accounts/$owner")
    }
    override fun store(owner: String?): CareerStore = AndroidCareerStore(if (owner == null) root else account(owner))
    private fun write(file: File, text: String) {
        require(text.encodeToByteArray().size <= 8_500_000)
        check(file.parentFile!!.isDirectory || file.parentFile!!.mkdirs())
        val temp = File(file.parentFile, "${file.name}.pending")
        FileOutputStream(temp).use { it.write(text.encodeToByteArray()); it.fd.sync() }
        check(temp.renameTo(file))
    }
    override suspend fun preferences(owner: String): KopaPreferences = withContext(Dispatchers.IO) {
        val file = File(account(owner), "preferences.json")
        if (!file.exists()) return@withContext KopaPreferences()
        require(file.length() <= 1024)
        val data = Json.parseToJsonElement(file.readText()).jsonObject
        KopaPreferences(data.getValue("trainerName").jsonPrimitive.content, data.getValue("matchSpeed").jsonPrimitive.int)
    }

    override suspend fun preferences(owner: String, value: KopaPreferences) = withContext(Dispatchers.IO) {
        write(File(account(owner), "preferences.json"), buildJsonObject {
            put("trainerName", value.trainerName)
            put("matchSpeed", value.matchSpeed)
        }.toString())
    }

    override suspend fun checkpoint(owner: String): SyncCheckpoint? = withContext(Dispatchers.IO) {
        val file = File(account(owner), "sync.json")
        if (!file.exists()) return@withContext null
        require(file.length() <= 8_500_000)
        val data = Json.parseToJsonElement(file.readText()).jsonObject
        val revision = data.getValue("revision").jsonPrimitive.long
        require(revision > 0)
        SyncCheckpoint(revision, CareerCodec.decode(data.getValue("baseline").toString()))
    }
    override suspend fun checkpoint(owner: String, value: SyncCheckpoint) = withContext(Dispatchers.IO) {
        require(value.revision > 0)
        write(File(account(owner), "sync.json"), buildJsonObject {
            put("revision", value.revision)
            put("baseline", Json.parseToJsonElement(CareerCodec.encode(value.book)))
        }.toString())
    }
    private fun canonical(value: JsonElement): JsonElement = when (value) {
        is JsonObject -> JsonObject(value.toSortedMap().mapValues { canonical(it.value) })
        is JsonArray -> JsonArray(value.map(::canonical))
        else -> value
    }
    private fun fingerprint(book: CareerBook): String {
        val encoded = canonical(Json.parseToJsonElement(CareerCodec.encode(book.copy(selectedId = null)))).toString()
        return MessageDigest.getInstance("SHA-256").digest(encoded.encodeToByteArray()).joinToString("") { "%02x".format(it) }
    }
    private fun copyFiles(owner: String): List<File> = File(account(owner), "copies").listFiles()
        ?.filter { it.isFile && it.name.matches(Regex("copy-[a-f0-9-]+[.]json")) } ?: emptyList()
    private fun readCopy(file: File): CareerBook {
        require(file.length() <= 8_500_000)
        return CareerCodec.decode(file.readText())
    }
    override suspend fun archive(owner: String, book: CareerBook): String? = withContext(Dispatchers.IO) {
        if (book.seasons.isEmpty()) return@withContext null
        val key = fingerprint(book)
        val existing = copyFiles(owner).sortedWith(compareBy<File> { it.lastModified() }.thenBy { it.name })
            .firstOrNull { file -> runCatching { fingerprint(readCopy(file)) == key }.getOrDefault(false) }
        if (existing != null) return@withContext existing.name
        val name = "copy-$key.json"
        val file = File(account(owner), "copies/$name")
        check(!file.exists()) { "La copia existente no se puede sobrescribir." }
        write(file, CareerCodec.encode(book))
        name
    }
    override suspend fun deleteCopies(owner: String, expected: List<CareerCopy>): Int = withContext(Dispatchers.IO) {
        require(expected.isNotEmpty() && expected.map { it.key }.distinct().size == expected.size)
        val current = copyInfo(owner)
        require(expected.all { it in current }) { "Las copias cambiaron. Revisa la lista antes de borrar." }
        val keys = expected.map { it.key }.toSet()
        val directory = File(account(owner), "copies").canonicalFile
        val targets = copyFiles(owner).filter { file ->
            val key = runCatching { fingerprint(readCopy(file)) }.getOrElse { "unreadable-${file.name}" }
            key in keys
        }
        require(targets.size == expected.sumOf { it.fileCount }) { "Las copias cambiaron. Revisa la lista." }
        require(targets.all { it.canonicalFile.parentFile == directory })
        targets.forEach { check(it.delete()) { "No se pudo borrar una copia. Revisa la lista y reintenta." } }
        targets.size
    }
    override suspend fun archives(owner: String): List<String> = copyInfo(owner).map { it.name }
    override suspend fun copyInfo(owner: String): List<CareerCopy> = withContext(Dispatchers.IO) {
        val date = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
        val records = copyFiles(owner).sortedWith(compareBy<File> { it.lastModified() }.thenBy { it.name }).map { file ->
            val stamp = date.format(Date(file.lastModified()))
            runCatching {
                val book = readCopy(file)
                CareerCopy(file.name, fingerprint(book), stamp, CareerCopyRules.summary(book))
            }.getOrElse { CareerCopy(file.name, "unreadable-${file.name}", stamp, "Copia no legible en esta versión", readable = false) }
        }
        records.groupBy { it.key }.values.map { copies -> copies.first().copy(fileCount = copies.size) }.reversed()
    }
    override suspend fun recoveryPending(owner: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(account(owner), "recovery.json")
        if (!file.exists()) return@withContext false
        require(file.length() <= 128)
        Json.parseToJsonElement(file.readText()).jsonObject.getValue("pending").jsonPrimitive.boolean
    }
    override suspend fun recoveryPending(owner: String, pending: Boolean) = withContext(Dispatchers.IO) {
        write(File(account(owner), "recovery.json"), buildJsonObject { put("pending", pending) }.toString())
    }
    override suspend fun archiveBook(owner: String, name: String): CareerBook = withContext(Dispatchers.IO) {
        require(name.matches(Regex("copy-[a-f0-9-]+[.]json")))
        val file = File(account(owner), "copies/$name")
        require(file.length() <= 8_500_000)
        CareerCodec.decode(file.readText())
    }
}
