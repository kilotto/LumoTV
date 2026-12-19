package it.michele.lumo.data.xtream

import android.content.Context
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Come un elenco si scrive e si rilegge dalla copia su disco. */
interface CatalogCodec<T> {
    fun write(out: DataOutputStream, value: T)
    fun read(input: DataInputStream): T
}

/**
 * Cataloghi (canali, film, serie) già decodificati, salvati in forma compatta sul dispositivo, fuori dai backup.
 * Rileggerli costa una frazione di decodificare di nuovo il JSON del server.
 * Nei file non ci sono credenziali: il nome dipende da un'impronta di server e utente.
 * Un file di una versione diversa, o danneggiato, vale come assente.
 */
class CatalogCache(
    private val dir: File,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val maxAgeSeconds: Long = MAX_AGE_SECONDS,
) {
    constructor(context: Context) : this(File(context.noBackupFilesDir, "catalogs"))

    /** Esiste una copia, di qualunque età. */
    fun has(account: XtreamCredentials, name: String): Boolean = file(account, name).isFile

    /** La copia è abbastanza recente da non chiedere nulla al server. */
    fun isFresh(account: XtreamCredentials, name: String): Boolean {
        val file = file(account, name)
        if (!file.isFile) return false
        val age = (nowMillis() - file.lastModified()) / 1000
        return age in 0..maxAgeSeconds
    }

    /** Legge la copia. Una copia illeggibile viene cancellata e vale come assente. */
    fun <T> read(account: XtreamCredentials, name: String, codec: CatalogCodec<T>): T? {
        val file = file(account, name)
        if (!file.isFile) return null
        return try {
            DataInputStream(file.inputStream().buffered(BUFFER)).use { input ->
                if (input.readInt() != MAGIC || input.readInt() != VERSION) {
                    file.delete()
                    return null
                }
                codec.read(input)
            }
        } catch (e: Exception) {
            file.delete()
            null
        }
    }

    /** Salva [value]. Se non riesce (disco pieno) non succede nulla: il catalogo c'è comunque. */
    fun <T> store(account: XtreamCredentials, name: String, value: T, codec: CatalogCodec<T>) {
        val target = file(account, name)
        val temp = File(target.parentFile, target.name + ".tmp")
        try {
            target.parentFile?.mkdirs()
            DataOutputStream(temp.outputStream().buffered(BUFFER)).use { out ->
                out.writeInt(MAGIC)
                out.writeInt(VERSION)
                codec.write(out, value)
            }
            if (!temp.renameTo(target)) temp.delete()
            // Copie di una versione precedente (gz): non servono più.
            dir.listFiles { f -> f.name.endsWith(".gz") }?.forEach { it.delete() }
        } catch (e: IOException) {
            temp.delete()
        }
    }

    /** Dimentica tutto: all'uscita dall'account. */
    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun file(account: XtreamCredentials, name: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${account.server.trim().lowercase()}|${account.username}".toByteArray())
        val id = digest.take(8).joinToString("") { "%02x".format(it) }
        return File(dir, "${id}_$name.bin")
    }

    companion object {
        /** Dopo questo tempo il catalogo si richiede al server. */
        const val MAX_AGE_SECONDS = 6 * 3600L
        private const val MAGIC = 0x4C554D4F // "LUMO"
        /** Da cambiare ogni volta che cambia il formato o i campi dei modelli salvati. */
        private const val VERSION = 1
        private const val BUFFER = 64 * 1024
    }
}

/** Gli elenchi dei cataloghi, nel formato della copia su disco. */
object CatalogCodecs {
    private fun DataOutputStream.text(value: String?) {
        if (value == null) {
            writeInt(-1)
        } else {
            val bytes = value.toByteArray(Charsets.UTF_8)
            writeInt(bytes.size)
            write(bytes)
        }
    }

    private fun DataInputStream.text(): String? {
        val size = readInt()
        if (size < 0) return null
        val bytes = ByteArray(size)
        readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun DataOutputStream.number(value: Int?) {
        writeBoolean(value != null)
        if (value != null) writeInt(value)
    }

    private fun DataInputStream.number(): Int? = if (readBoolean()) readInt() else null

    private fun <T> list(item: CatalogCodec<T>) = object : CatalogCodec<List<T>> {
        override fun write(out: DataOutputStream, value: List<T>) {
            out.writeInt(value.size)
            value.forEach { item.write(out, it) }
        }

        override fun read(input: DataInputStream): List<T> {
            val size = input.readInt()
            if (size < 0) throw IOException()
            val result = ArrayList<T>(size)
            repeat(size) { result += item.read(input) }
            return result
        }
    }

    val categories: CatalogCodec<List<Category>> = list(object : CatalogCodec<Category> {
        override fun write(out: DataOutputStream, value: Category) {
            out.text(value.id)
            out.text(value.name)
        }

        override fun read(input: DataInputStream) = Category(input.text()!!, input.text()!!)
    })

    val channels: CatalogCodec<List<Channel>> = list(object : CatalogCodec<Channel> {
        override fun write(out: DataOutputStream, value: Channel) {
            out.writeInt(value.id)
            out.writeInt(value.number)
            out.text(value.name)
            out.text(value.icon)
            out.text(value.categoryId)
            out.writeInt(value.archiveDays)
        }

        override fun read(input: DataInputStream) = Channel(
            id = input.readInt(),
            number = input.readInt(),
            name = input.text()!!,
            icon = input.text(),
            categoryId = input.text()!!,
            archiveDays = input.readInt(),
        )
    })

    val movies: CatalogCodec<List<Movie>> = list(object : CatalogCodec<Movie> {
        override fun write(out: DataOutputStream, value: Movie) {
            out.writeInt(value.id)
            out.text(value.name)
            out.text(value.icon)
            out.text(value.categoryId)
            out.writeDouble(value.rating)
            out.text(value.ext)
            out.writeLong(value.added)
            out.number(value.tmdbId)
        }

        override fun read(input: DataInputStream) = Movie(
            id = input.readInt(),
            name = input.text()!!,
            icon = input.text(),
            categoryId = input.text()!!,
            rating = input.readDouble(),
            ext = input.text()!!,
            added = input.readLong(),
            tmdbId = input.number(),
        )
    })

    val series: CatalogCodec<List<Series>> = list(object : CatalogCodec<Series> {
        override fun write(out: DataOutputStream, value: Series) {
            out.writeInt(value.id)
            out.text(value.name)
            out.text(value.icon)
            out.text(value.categoryId)
            out.writeDouble(value.rating)
            out.writeLong(value.added)
            out.number(value.tmdbId)
            out.text(value.plot)
            out.text(value.genre)
            out.text(value.releaseDate)
        }

        override fun read(input: DataInputStream) = Series(
            id = input.readInt(),
            name = input.text()!!,
            icon = input.text(),
            categoryId = input.text()!!,
            rating = input.readDouble(),
            added = input.readLong(),
            tmdbId = input.number(),
            plot = input.text(),
            genre = input.text(),
            releaseDate = input.text(),
        )
    })
}
