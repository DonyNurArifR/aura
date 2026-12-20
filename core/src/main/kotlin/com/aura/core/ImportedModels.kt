package com.aura.core

import java.io.File
import java.io.IOException
import java.io.InputStream

private const val FOLDER = "imported"
private const val SUFFIX = ".litertlm"
private const val MAGIC = "LITERTLM"
private const val ID_PREFIX = "import:"

/**
 * Model files the user brought themselves, kept under [modelsDir]. Nothing is known about them
 * beyond their name and size, so they are never verified, never offered for tools.
 */
class ImportedModels(private val modelsDir: File) {
    private val dir = File(modelsDir, FOLDER)

    fun entries(): List<CatalogEntry> = dir.listFiles { f -> f.isFile && f.name.endsWith(SUFFIX) }
        .orEmpty().sortedBy { it.name }.map(::entry)

    /** Copies [input] in. Returns the new entry, or throws [IOException] with a message the user can read. */
    fun add(input: InputStream, fileName: String, sizeBytes: Long?): CatalogEntry {
        if (!fileName.endsWith(SUFFIX, ignoreCase = true)) throw IOException("Only $SUFFIX model files work.")
        val name = fileName.dropLast(SUFFIX.length).replace(Regex("[^A-Za-z0-9._ -]"), "_").trim(' ', '.').take(80)
        if (name.isEmpty()) throw IOException("The file has no usable name.")
        dir.mkdirs()
        val target = File(dir, name + SUFFIX)
        if (target.exists()) throw IOException("A model called $name is already imported.")
        // The file, then the engine's cache of about the same size.
        if (sizeBytes != null && dir.usableSpace < sizeBytes * 2) throw IOException("Not enough free storage for this model.")
        val part = File(dir, "$name.part")
        try {
            val head = ByteArray(MAGIC.length)
            var read = 0
            while (read < head.size) {
                val n = input.read(head, read, head.size - read)
                if (n < 0) break
                read += n
            }
            if (String(head, Charsets.US_ASCII) != MAGIC) throw IOException("This is not a LiteRT-LM model file.")
            part.outputStream().use { out ->
                out.write(head)
                input.copyTo(out, 1 shl 20)
            }
            if (!part.renameTo(target)) throw IOException("The model could not be saved.")
        } finally {
            part.delete()
        }
        return entry(target)
    }

    /** Removes copies that were interrupted. */
    fun clearPartial() {
        dir.listFiles { f -> f.name.endsWith(".part") }.orEmpty().forEach { it.delete() }
    }

    private fun entry(file: File) = CatalogEntry(
        ModelInfo(
            ID_PREFIX + file.name.removeSuffix(SUFFIX), file.name.removeSuffix(SUFFIX), "Imported", file.length(), 0, 4_096,
            setOf(Capability.TEXT), "licence unknown", "Imported by you. Not tested or verified.",
        ),
        ModelArtifact("", "", file.length(), "$FOLDER/${file.name}"),
    )
}
