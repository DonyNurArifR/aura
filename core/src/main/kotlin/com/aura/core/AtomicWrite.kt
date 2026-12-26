package com.aura.core

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Writes [text] to this file so a crash leaves the old content or the new, never half: a temporary file next to it, then a move over the
 * target. A plain `File.renameTo` fails on Windows when the target exists, so this uses `Files.move`.
 */
fun File.writeTextAtomically(text: String) {
    val temp = File(path + ".tmp")
    temp.writeText(text)
    try {
        try {
            Files.move(temp.toPath(), toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    } catch (e: IOException) {
        temp.delete()
        throw e
    }
}
