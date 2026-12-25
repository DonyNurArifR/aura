package com.aura.app.live

import com.aura.core.VectorEntry
import com.aura.core.VectorMatch
import com.aura.core.VectorStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import uniffi.charms_mobile.Database
import uniffi.charms_mobile.MetaEntry
import uniffi.charms_mobile.MetaValue
import uniffi.charms_mobile.Record
import uniffi.charms_mobile.openDatabase
import java.io.File
import java.security.MessageDigest
import uniffi.charms_mobile.Collection as CharmsCollection

private const val COLLECTION = "passages"
private const val BIT_WIDTH = 4uL

/**
 * A [VectorStore] on Charms, the embedded vector database (v1.6.1, needs Android 13). Everything stays in [dir] on the device.
 *
 * What goes in: Charms wants an integer id, a vector and some text per record. The id is the first 60 bits of a hash of the
 * key, the text is left empty (the rule is that the index never holds passage text), and the key and the text hash ride along
 * as metadata `k` and `h`. Charms has no "list everything" call, so [hashes] searches with `topK = count`, which it returns in full.
 *
 * Scores are Charms' quantised inner products: close to cosine for unit vectors, not exact.
 *
 * [put] replaces an entry by deleting it and adding it again as two steps. A crash between them loses that entry from the index,
 * and the next sync embeds it again, so nothing is wrong afterwards.
 */
class CharmsVectorStore(private val dir: File) : VectorStore, AutoCloseable {
    private val lock = Mutex()
    private var db: Database? = null
    private val versionFile get() = File(dir, "aura-version.txt")

    private fun database(): Database = db ?: run {
        dir.mkdirs()
        openDatabase(File(dir, "db").absolutePath, durable = true).also { db = it }
    }

    private fun collection(): CharmsCollection? {
        val d = database()
        return if (COLLECTION in d.listCollections()) d.getCollection(COLLECTION) else null
    }

    /** The collection for vectors of this size. Its size is fixed when it is made, so a different size starts it again. */
    private fun collectionFor(size: Int): CharmsCollection {
        val existing = collection()
        if (existing != null) {
            if (existing.size() == size) return existing
            database().dropCollection(COLLECTION)
        }
        return database().createCollection(COLLECTION, size.toULong(), BIT_WIDTH)
    }

    private fun CharmsCollection.size(): Int = dimension()?.toInt() ?: -1

    private fun idOf(key: String): ULong =
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).take(8)
            .fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xff) }.ushr(4).toULong()

    private fun List<MetaEntry>.text(name: String) = (firstOrNull { it.key == name }?.value as? MetaValue.Text)?.value

    override suspend fun hashes(): Map<String, String> = io {
        val c = collection() ?: return@io emptyMap()
        val n = c.count().toLong()
        if (n == 0L) return@io emptyMap()
        val probe = List(maxOf(c.size(), 1)) { if (it == 0) 1f else 0f }
        c.search(probe, n.toULong(), null).mapNotNull { hit ->
            val key = hit.metadata.text("k") ?: return@mapNotNull null
            key to (hit.metadata.text("h") ?: "")
        }.toMap()
    }

    override suspend fun put(entries: List<VectorEntry>) = io {
        if (entries.isEmpty()) return@io
        val c = collectionFor(entries.first().vector.size)
        val ids = entries.map { idOf(it.key) }
        val present = c.getMany(ids).map { it.id }.toSet()
        if (present.isNotEmpty()) c.deleteMany(present.toList())
        c.addMany(entries.mapIndexed { i, e ->
            Record(ids[i], e.vector.toList(), "", listOf(MetaEntry("k", MetaValue.Text(e.key)), MetaEntry("h", MetaValue.Text(e.hash))))
        })
        Unit
    }

    override suspend fun remove(keys: Collection<String>) = io {
        val c = collection() ?: return@io
        val present = c.getMany(keys.map { idOf(it) }).map { it.id }
        if (present.isNotEmpty()) c.deleteMany(present)
        Unit
    }

    override suspend fun nearest(vector: FloatArray, limit: Int): List<VectorMatch> = io {
        val c = collection() ?: return@io emptyList()
        if (c.size() != vector.size) return@io emptyList()
        val n = c.count().toLong()
        if (n == 0L || limit <= 0) return@io emptyList()
        c.search(vector.toList(), minOf(n, limit.toLong()).toULong(), null).mapNotNull { hit ->
            hit.metadata.text("k")?.let { VectorMatch(it, hit.score) }
        }
    }

    override suspend fun clear() = io { if (collection() != null) database().dropCollection(COLLECTION) }

    override suspend fun version(): String = io { if (versionFile.isFile) versionFile.readText() else "" }

    override suspend fun setVersion(version: String) = io {
        dir.mkdirs()
        val temp = File(dir, "aura-version.tmp")
        temp.writeText(version)
        check(temp.renameTo(versionFile) || (versionFile.delete() && temp.renameTo(versionFile))) { "Could not save the index version" }
    }

    /** Releases Charms' lock on the folder. A later call opens it again. */
    override fun close() {
        runCatching { db?.closeDatabase() }
        db = null
    }

    private suspend fun <T> io(block: () -> T): T = lock.withLock { withContext(Dispatchers.IO) { block() } }
}
