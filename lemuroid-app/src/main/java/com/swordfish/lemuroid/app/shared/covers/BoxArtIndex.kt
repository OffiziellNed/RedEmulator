package com.swordfish.lemuroid.app.shared.covers

import android.content.Context
import android.net.Uri
import com.swordfish.lemuroid.lib.library.SystemID
import java.util.Locale

/**
 * Red Emulator: list of box art files in the libretro-thumbnails GitHub repos, bundled in the APK
 * (assets/boxarts/psx.txt and psp.txt). Lets us pick the right picture by name without asking a
 * server first, and tolerate small naming differences ("NASCAR Rumble (USA, Canada)" finds
 * "Nascar Rumble (USA)").
 *
 * Each line is a file name without ".png", optionally followed by a tab and the file it links to
 * (the repos use symlinks for duplicates and raw.githubusercontent.com does not follow them).
 */
object BoxArtIndex {
    private const val RAW_BASE = "https://raw.githubusercontent.com/libretro-thumbnails"
    private val THUMB_REPLACE = Regex("[&*/:`<>?\\\\|]")
    private val TAGS = Regex("\\(([^)]*)\\)|\\[([^]]*)]")

    private class Index(
        val repo: String,
        val files: Map<String, String>,
        val byKey: Map<String, List<String>>,
    )

    @Volatile private var indexes: Map<String, Index>? = null

    val isLoaded: Boolean get() = indexes != null

    /** Reads the bundled lists. Call off the main thread; cheap after the first time. */
    fun load(context: Context) {
        if (indexes != null) return
        val loaded = mutableMapOf<String, Index>()
        for ((systemId, asset, repo) in listOf(
            Triple(SystemID.PSX.dbname, "boxarts/psx.txt", "Sony_-_PlayStation"),
            Triple(SystemID.PSP.dbname, "boxarts/psp.txt", "Sony_-_PlayStation_Portable"),
        )) {
            val files = HashMap<String, String>()
            val byKey = HashMap<String, MutableList<String>>()
            runCatching {
                context.assets.open(asset).bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        if (line.isBlank()) return@forEach
                        val name = line.substringBefore('\t')
                        val target = line.substringAfter('\t', name)
                        files[name] = target
                        byKey.getOrPut(key(name)) { mutableListOf() }.add(name)
                    }
                }
            }
            if (files.isNotEmpty()) loaded[systemId] = Index(repo, files, byKey)
        }
        indexes = loaded
    }

    /** Box art URL for this game, or null when nothing in the list resembles it. */
    fun find(
        systemId: String,
        vararg names: String?,
    ): String? {
        val index = indexes?.get(systemId) ?: return null
        val wanted = names.filterNotNull().map { it.replace(THUMB_REPLACE, "_").trim() }.filter { it.isNotEmpty() }

        // 1. Exact file name.
        for (name in wanted) {
            index.files[name]?.let { return url(index, it) }
        }

        // 2. Same title once tags, case and punctuation are ignored; best region/disc match wins.
        for (name in wanted) {
            val matches = index.byKey[key(name)] ?: continue
            val wantedTags = tags(name)
            val best =
                matches.maxWithOrNull(
                    compareBy<String>(
                        { tags(it).intersect(wantedTags).size },
                        { if ("usa" in tags(it)) 1 else 0 },
                        { -it.length },
                    ),
                ) ?: continue
            return url(index, index.files[best] ?: best)
        }
        return null
    }

    private fun url(
        index: Index,
        file: String,
    ) = "$RAW_BASE/${index.repo}/master/Named_Boxarts/${Uri.encode(file)}.png"

    private fun key(name: String): String =
        name.replace(TAGS, " ")
            .lowercase(Locale.ROOT)
            .replace("&", " and ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    private fun tags(name: String): Set<String> =
        TAGS.findAll(name)
            .flatMap { (it.groupValues[1] + it.groupValues[2]).split(',') }
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .toSet()
}
