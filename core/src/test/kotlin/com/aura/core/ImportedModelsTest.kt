package com.aura.core

import java.io.IOException
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ImportedModelsTest {
    private val root = Files.createTempDirectory("imports").toFile()

    @AfterTest fun cleanUp() { root.deleteRecursively() }

    private val good = "LITERTLM rest of the model".toByteArray()

    @Test fun anImportedFileBecomesAnInstalledModel() {
        val imports = ImportedModels(root)
        val entry = imports.add(good.inputStream(), "My Model.litertlm", good.size.toLong())

        assertEquals("import:My Model", entry.info.id)
        assertEquals(listOf(entry.info.id), imports.entries().map { it.info.id })
        assertTrue(ModelStore(root).isInstalled(entry.artifact))
        ModelStore(root).remove(entry.artifact)
        assertTrue(imports.entries().isEmpty())
    }

    @Test fun otherFilesAreRefusedAndLeaveNothingBehind() {
        val imports = ImportedModels(root)
        assertFailsWith<IOException> { imports.add(good.inputStream(), "model.gguf", null) }
        assertFailsWith<IOException> { imports.add("GGUF....".byteInputStream(), "fake.litertlm", null) }
        assertFailsWith<IOException> { imports.add("LIT".byteInputStream(), "short.litertlm", null) }
        assertFailsWith<IOException> { imports.add(good.inputStream(), "huge.litertlm", Long.MAX_VALUE / 4) }
        assertTrue(imports.entries().isEmpty())
        assertTrue(root.walk().none { it.isFile })
    }

    @Test fun namesCannotLeaveTheFolderOrReplaceAnother() {
        val imports = ImportedModels(root)
        val entry = imports.add(good.inputStream(), "../../escape.litertlm", null)
        assertTrue(entry.artifact.fileName.startsWith("imported/"))
        assertEquals(1, imports.entries().size)
        assertFailsWith<IOException> { imports.add(good.inputStream(), "../../escape.litertlm", null) }
    }
}
