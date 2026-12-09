package com.swordfish.lemuroid.app.purplepad

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import timber.log.Timber
import java.io.File

/**
 * PurplePad: deletes a game's files from the phone and removes it from the library.
 * A .cue/.m3u takes the disc images it lists with it. Save files and save states are kept.
 */
object GameDeleter {
    /** Returns true when the game's files are gone (or were already missing). */
    fun delete(
        context: Context,
        db: RetrogradeDatabase,
        game: Game,
    ): Boolean {
        val dataFiles = db.dataFileDao().selectDataFilesForGame(game.id)
        val uris = listOf(game.fileUri) + dataFiles.map { it.fileUri }

        var ok = true
        val folders = mutableSetOf<File>()
        uris.distinct().forEach { uriString ->
            val uri = Uri.parse(uriString)
            if (uri.scheme == "content") {
                ok = ok && (runCatching { DocumentFile.fromSingleUri(context, uri)?.delete() }.getOrNull() ?: false)
            } else {
                val file = File(uri.path ?: return@forEach)
                (related(file) + file).distinct().forEach { f ->
                    if (f.exists()) {
                        folders += f.parentFile ?: f
                        if (!f.delete()) {
                            Timber.w("Could not delete ${f.path}")
                            ok = false
                        }
                    }
                }
            }
        }

        // Remove folders left empty inside the PurplePad download folder (e.g. an unpacked archive).
        val downloads = runCatching { DownloadWork.downloadFolder().canonicalPath }.getOrNull()
        folders.forEach { folder ->
            var current: File? = folder
            while (current != null && downloads != null &&
                current.canonicalPath.startsWith(downloads + File.separator) &&
                current.list()?.isEmpty() == true
            ) {
                current.delete()
                current = current.parentFile
            }
        }

        if (ok) {
            db.dataFileDao().delete(dataFiles)
            db.gameDao().delete(listOf(game))
        }
        return ok
    }

    /** Files a playlist or cue sheet points at (only those in the same folder or below). */
    private fun related(
        file: File,
        depth: Int = 0,
    ): List<File> {
        if (!file.exists() || depth > 2) return emptyList()
        val dir = file.parentFile ?: return emptyList()
        return when (file.extension.lowercase()) {
            "cue" ->
                Regex("FILE\\s+\"([^\"]+)\"|FILE\\s+(\\S+)", RegexOption.IGNORE_CASE)
                    .findAll(runCatching { file.readText() }.getOrDefault(""))
                    .map { File(dir, it.groupValues[1].ifEmpty { it.groupValues[2] }) }
                    .filter { it.exists() }
                    .toList()
            "m3u" ->
                runCatching { file.readLines() }.getOrDefault(emptyList())
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .map { File(dir, it) }
                    .filter { it.exists() }
                    .flatMap { listOf(it) + related(it, depth + 1) }
            else -> emptyList()
        }
    }
}
