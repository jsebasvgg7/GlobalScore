package me.globalscore.game.career

import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidCareerStore(private val directory: File) : CareerStore {
    private val main get() = File(directory, "careers.json")
    private val backup get() = File(directory, "careers.previous.json")
    private fun read(file: File): CareerBook {
        require(file.length() <= 8_000_000)
        return CareerCodec.decode(file.readText())
    }
    override suspend fun load(): LoadedCareer = withContext(Dispatchers.IO) {
        if (!main.exists() && !backup.exists()) return@withContext LoadedCareer(CareerBook())
        if (main.exists()) {
            try { return@withContext LoadedCareer(read(main)) }
            catch (incompatible: IncompatibleCareer) { throw incompatible }
            catch (_: Exception) { }
        }
        if (backup.exists()) return@withContext LoadedCareer(read(backup), true)
        error("No se pudo recuperar el guardado. Los archivos se conservan.")
    }
    private fun atomicWrite(file: File, text: String) {
        check(directory.isDirectory || directory.mkdirs())
        val temp = File(directory, "${file.name}.pending")
        FileOutputStream(temp).use { stream -> stream.write(text.encodeToByteArray()); stream.fd.sync() }
        check(temp.renameTo(file)) { "No se pudo confirmar el guardado." }
    }
    override suspend fun save(book: CareerBook) = withContext(Dispatchers.IO) {
        val text = CareerCodec.encode(book)
        require(text.encodeToByteArray().size <= 8_000_000)
        CareerCodec.decode(text)
        if (main.exists()) {
            val previous = try { read(main) } catch (incompatible: IncompatibleCareer) { throw incompatible } catch (_: Exception) { null }
            if (previous != null) atomicWrite(backup, CareerCodec.encode(previous))
        }
        atomicWrite(main, text)
    }
}
