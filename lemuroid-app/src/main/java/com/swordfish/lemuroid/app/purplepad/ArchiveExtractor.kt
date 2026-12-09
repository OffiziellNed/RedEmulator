package com.swordfish.lemuroid.app.purplepad

import com.github.junrar.Junrar
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.util.zip.ZipInputStream

/** Unpacks zip, 7z and rar archives into a folder. */
object ArchiveExtractor {
    fun isArchive(file: File) = file.extension.lowercase() in setOf("zip", "7z", "rar")

    fun extract(
        archive: File,
        destination: File,
    ) {
        destination.mkdirs()
        when (archive.extension.lowercase()) {
            "zip" -> extractZip(archive, destination)
            "7z" -> extract7z(archive, destination)
            "rar" -> Junrar.extract(archive, destination)
        }
    }

    private fun safeTarget(
        destination: File,
        name: String,
    ): File? {
        val target = File(destination, name)
        // Refuse entries that would land outside the destination folder.
        return if (target.canonicalPath.startsWith(destination.canonicalPath + File.separator)) target else null
    }

    private fun extractZip(
        archive: File,
        destination: File,
    ) {
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val target = safeTarget(destination, entry.name) ?: continue
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zip.copyTo(it) }
                }
            }
        }
    }

    private fun extract7z(
        archive: File,
        destination: File,
    ) {
        SevenZFile.builder().setFile(archive).get().use { sevenZ ->
            while (true) {
                val entry = sevenZ.nextEntry ?: break
                val target = safeTarget(destination, entry.name) ?: continue
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = sevenZ.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                        }
                    }
                }
            }
        }
    }
}
