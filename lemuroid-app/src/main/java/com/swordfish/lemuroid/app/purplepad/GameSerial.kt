package com.swordfish.lemuroid.app.purplepad

import android.content.Context
import android.net.Uri
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.scanner.SerialScanner
import timber.log.Timber
import java.io.File

/**
 * PurplePad: the disc serial of a PS1/PSP game (e.g. SLUS-01115, ULUS-10582), read from the game file.
 * Cheat databases are keyed by it, which is far more reliable than matching names.
 */
object GameSerial {
    private const val PREFS = "purplepad_serials"

    fun of(
        context: Context,
        game: Game,
    ): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = game.fileUri
        if (prefs.contains(key)) return prefs.getString(key, null)?.ifEmpty { null }
        val serial = runCatching { read(context, game) }.onFailure { Timber.e(it, "Serial") }.getOrNull()
        prefs.edit().putString(key, serial.orEmpty()).apply()
        return serial
    }

    private fun read(
        context: Context,
        game: Game,
    ): String? {
        val uri = Uri.parse(game.fileUri)
        if (uri.scheme == "content") {
            val name = game.fileName.lowercase()
            if (!(name.endsWith(".iso") || name.endsWith(".bin") || name.endsWith(".pbp"))) return null
            return context.contentResolver.openInputStream(uri)?.use {
                SerialScanner.extractInfo(game.fileName, it).serial
            }
        }
        val file = dataFile(File(uri.path ?: return null)) ?: return null
        return file.inputStream().use { SerialScanner.extractInfo(file.name, it).serial }
    }

    /** Follows .m3u and .cue files to the disc image they point at. */
    private fun dataFile(
        file: File,
        depth: Int = 0,
    ): File? {
        if (!file.exists() || depth > 2) return null
        return when (file.extension.lowercase()) {
            "iso", "bin", "pbp", "img" -> file
            "cue" -> {
                val name =
                    Regex("FILE\\s+\"([^\"]+)\"|FILE\\s+(\\S+)", RegexOption.IGNORE_CASE)
                        .find(file.readText())
                        ?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
                        ?: return null
                File(file.parentFile, name).takeIf { it.exists() }?.let { renamed(it) }
            }
            "m3u" -> {
                val first =
                    file.readLines().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                        ?: return null
                dataFile(File(file.parentFile, first), depth + 1)
            }
            else -> null
        }
    }

    // SerialScanner picks its reader from the extension; .img is read like .bin.
    private fun renamed(file: File) = file
}
