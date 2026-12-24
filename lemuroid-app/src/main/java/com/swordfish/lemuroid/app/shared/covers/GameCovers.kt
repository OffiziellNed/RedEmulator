package com.swordfish.lemuroid.app.shared.covers

import android.content.Context
import android.net.Uri
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Red Emulator: where a game's picture can come from, best first.
 *
 * 1. The box art URL the libretro database matched while scanning.
 * 2. The icon stored inside the game file itself (PSP ISO/CSO/PBP, PS1 PBP), cached on disk.
 * 3. A libretro box art URL guessed from the file name (helps PS1 images the scan did not identify).
 */
object GameCovers {
    private const val THUMBNAILS = "https://thumbnails.libretro.com"
    private val TRACK_SUFFIX = Regex("\\s*\\(Track \\d+\\)", RegexOption.IGNORE_CASE)
    private val NO_ICON_MARKER = ByteArray(0)

    private val iconsVersionState = MutableStateFlow(0)

    /** Bumped every time a new icon lands in the cache, so images can try it. */
    val iconsVersion: StateFlow<Int> = iconsVersionState

    fun candidates(
        context: Context,
        game: Game,
    ): List<Any> {
        val list = mutableListOf<Any>()
        val fileBase = game.fileName.substringBeforeLast('.').replace(TRACK_SUFFIX, "").trim()
        // Best: libretro box art on GitHub, picked from the bundled list by title or file name.
        BoxArtIndex.find(game.systemId, game.title, fileBase)?.let { list.add(it) }
        // Then the icon stored inside the game file (PSP ISO/CSO/PBP, PS1 PBP).
        iconFile(context, game).takeIf { it.length() > 0 }?.let { list.add(it) }
        // Last: the URL the scan stored (thumbnails.libretro.com, often refused by the server).
        game.coverFrontUrl
            ?.replace("http://thumbnails.libretro.com", THUMBNAILS)
            ?.takeIf { it !in list }
            ?.let { list.add(it) }
        return list
    }

    /** Loads the bundled box art lists of these systems in the background, then lets images refresh. */
    suspend fun warmUp(
        context: Context,
        systemIds: Set<String>,
    ) {
        val changed = withContext(Dispatchers.IO) { BoxArtIndex.load(context.applicationContext, systemIds) }
        if (changed) iconsVersionState.value = iconsVersionState.value + 1
    }

    /** True when the game file may carry an icon we have not cached yet. */
    fun needsIconExtraction(
        context: Context,
        game: Game,
    ): Boolean = GameIconExtractor.supports(game.fileName.substringAfterLast('.', "")) && !iconFile(context, game).exists()

    /** Reads the icon out of the game file and caches it. Safe to call off the main thread only. */
    suspend fun extractIcon(
        context: Context,
        game: Game,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val target = iconFile(context, game)
            val extension = game.fileName.substringAfterLast('.', "")
            val bytes =
                runCatching {
                    context.contentResolver.openFileDescriptor(Uri.parse(game.fileUri), "r")?.use { pfd ->
                        FileInputStream(pfd.fileDescriptor).channel.use { channel ->
                            GameIconExtractor.extract(channel, extension)
                        }
                    }
                }.onFailure { Timber.w(it, "Icon extraction failed for ${game.fileName}") }
                    .getOrNull()

            target.parentFile?.mkdirs()
            // An empty file remembers "no icon here" so the file is not read again on every launch.
            target.writeBytes(bytes ?: NO_ICON_MARKER)
            if (bytes != null) iconsVersionState.value = iconsVersionState.value + 1
            bytes != null
        }

    private fun iconFile(
        context: Context,
        game: Game,
    ): File = File(File(context.filesDir, "covers"), sha1(game.fileUri) + ".png")

    private fun sha1(value: String): String =
        MessageDigest.getInstance("SHA-1")
            .digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }
}
