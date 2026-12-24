package com.swordfish.lemuroid.app.purplepad

import android.content.Context
import android.net.Uri
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/** One entry of a cheat list. Headers are section titles, not switches. */
data class Cheat(
    val description: String,
    val code: String,
    val isHeader: Boolean = false,
    val isCustom: Boolean = false,
) {
    /** Stable id used to remember whether this cheat is on. */
    val id: String get() = "$description|$code"
}

/**
 * PurplePad cheats, found by the game's disc serial:
 *  - PS1: DuckStation's cheat database (downloaded once per game from GitHub).
 *  - PSP: the CWCheat database bundled in the app (assets/cheats/psp_cheat.db, plus psp_extra/).
 * When the serial is unknown or has no entry, the libretro-database list matched by name is used.
 * Everything is cached on the phone in RetroArch .cht form.
 */
object CheatRepository {
    private const val RAW_BASE = "https://raw.githubusercontent.com/libretro/libretro-database/master/cht"
    private const val DUCKSTATION_BASE = "https://raw.githubusercontent.com/duckstation/chtdb/master/cheats"
    private val TAGS = Regex("\\(([^)]*)\\)|\\[([^]]*)]")
    private val CHEAT_DEVICES = setOf("gameshark", "game buster", "action replay", "codebreaker", "xploder", "pro action replay", "cwcheat")

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val indexes = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    /** System -> libretro-database folder. The bundled name list is assets/cheats/<system>.txt. */
    private val FOLDERS =
        mapOf(
            SystemID.PSX.dbname to "Sony - PlayStation",
            SystemID.PSP.dbname to "Sony - PlayStation Portable",
            SystemID.NES.dbname to "Nintendo - Nintendo Entertainment System",
            SystemID.SNES.dbname to "Nintendo - Super Nintendo Entertainment System",
            SystemID.GB.dbname to "Nintendo - Game Boy",
            SystemID.GBC.dbname to "Nintendo - Game Boy Color",
            SystemID.GBA.dbname to "Nintendo - Game Boy Advance",
            SystemID.N64.dbname to "Nintendo - Nintendo 64",
            SystemID.NDS.dbname to "Nintendo - Nintendo DS",
        )

    fun supports(game: Game) = game.systemId in FOLDERS

    private fun systemFolder(game: Game) = FOLDERS[game.systemId]

    private fun cacheFile(
        context: Context,
        game: Game,
    ) = File(File(context.filesDir, "cheats2"), sha1(game.fileName) + ".cht")

    fun isCached(
        context: Context,
        game: Game,
    ) = cacheFile(context, game).exists()

    /** Cheats for this game: the downloaded list (if any) followed by the user's own codes. */
    fun cachedCheats(
        context: Context,
        game: Game,
    ): List<Cheat> {
        val file = cacheFile(context, game)
        val fromFile = if (file.exists()) parse(file.readText()) else emptyList()
        val custom =
            PurplePadGamePrefs.customCheats(context, game)
                .map { Cheat(it.name, it.code, isCustom = true) }
        return fromFile + custom
    }

    /** Finds the cheat list for this game and caches it. Returns false when there is none. */
    suspend fun download(
        context: Context,
        game: Game,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val isSony = game.systemId == SystemID.PSX.dbname || game.systemId == SystemID.PSP.dbname
            val serial = if (isSony) GameSerial.of(context, game) else null
            val cheats =
                when (game.systemId) {
                    SystemID.PSX.dbname -> serial?.let { duckstationCheats(context, it) }
                    SystemID.PSP.dbname -> serial?.let { bundledPspCheats(context, it) }
                    else -> null
                }?.takeIf { list -> list.any { !it.isHeader } }
                    ?: libretroCheats(context, game)
                    ?: return@withContext false
            val file = cacheFile(context, game)
            file.parentFile?.mkdirs()
            file.writeText(toCht(cheats))
            true
        }

    private fun fetch(url: String): String? =
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (response.code == 404) return null
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            response.body?.string()
        }

    private fun libretroCheats(
        context: Context,
        game: Game,
    ): List<Cheat>? {
        val folder = systemFolder(game) ?: return null
        // Some lists only hold codes the emulator cannot take (RetroArch's own format): try the next one.
        for (name in findFileNames(context, game).take(4)) {
            val text = fetch("$RAW_BASE/${Uri.encode(folder)}/${Uri.encode(name)}.cht") ?: continue
            // "(1-8)" and the like stand for a value to fill in by hand.
            val cheats = parse(text).filterNot { it.code.contains('(') }
            if (cheats.any { !it.isHeader }) return cheats
        }
        return null
    }

    // ---- PS1: DuckStation

    @Volatile private var duckstationNames: List<String>? = null

    private fun duckstationCheats(
        context: Context,
        serial: String,
    ): List<Cheat>? {
        val names =
            duckstationNames ?: context.assets.open("cheats/duckstation_psx.txt").bufferedReader()
                .readLines().filter { it.isNotBlank() }.also { duckstationNames = it }
        val upper = serial.uppercase(Locale.ROOT)
        val name = names.firstOrNull { it.equals(upper, true) } ?: names.firstOrNull { it.startsWith("$upper-", true) } ?: return null
        val text = fetch("$DUCKSTATION_BASE/${Uri.encode(name)}.cht") ?: return null
        return parseDuckstation(text)
    }

    /** DuckStation format: "[Group\\Name]", "Key = value" lines, then "AAAAAAAA VVVV" code lines. */
    fun parseDuckstation(text: String): List<Cheat> {
        val result = mutableListOf<Cheat>()
        var name: String? = null
        var codes = mutableListOf<String>()
        var hasOption = false
        var group: String? = null

        fun flush() {
            val n = name ?: return
            if (!hasOption && codes.isNotEmpty()) {
                val parts = n.split('\\')
                val (g, title) = if (parts.size > 1) parts.dropLast(1).joinToString(" / ") to parts.last() else null to n
                if (g != null && g != group) result += Cheat(g, "", isHeader = true)
                group = g
                result += Cheat(title.trim(), codes.joinToString("+"))
            }
            name = null
            codes = mutableListOf()
            hasOption = false
        }

        text.lineSequence().map { it.trim() }.forEach { line ->
            when {
                line.isEmpty() || line.startsWith(";") || line.startsWith("#") -> Unit
                line.startsWith("[") && line.endsWith("]") -> {
                    flush()
                    name = line.substring(1, line.length - 1)
                }
                line.contains('=') -> if (line.startsWith("Option", ignoreCase = true)) hasOption = true
                name != null -> {
                    if (line.contains('?')) hasOption = true
                    val tokens = line.split(Regex("\\s+"))
                    if (tokens.size >= 2) codes += "${tokens[0]} ${tokens[1]}"
                }
            }
        }
        flush()
        return result
    }

    // ---- PSP: bundled CWCheat database

    private fun bundledPspCheats(
        context: Context,
        serial: String,
    ): List<Cheat>? {
        val wanted = serial.uppercase(Locale.ROOT).replace("-", "")
        val extra =
            runCatching {
                context.assets.list("cheats/psp_extra")?.firstOrNull { it.substringBefore('.').replace("-", "").equals(wanted, true) }
                    ?.let { context.assets.open("cheats/psp_extra/$it").bufferedReader().readText() }
            }.getOrNull()?.let { parseCwCheat(it, wanted) }.orEmpty()

        val fromDb = mutableListOf<String>()
        var inGame = false
        context.assets.open("cheats/psp_cheat.db").bufferedReader(Charsets.ISO_8859_1).useLines { lines ->
            for (line in lines) {
                if (line.startsWith("_S")) {
                    if (inGame) break
                    inGame = line.removePrefix("_S").trim().replace("-", "").equals(wanted, true)
                }
                if (inGame) fromDb += line
            }
        }
        val db = parseCwCheat(fromDb.joinToString("\n"), wanted)
        val all = extra + db.filterNot { d -> extra.any { it.code == d.code } }
        return all.ifEmpty { null }
    }

    /** CWCheat format: "_C0 Name" followed by "_L 0xAAAAAAAA 0xVVVVVVVV" lines. */
    fun parseCwCheat(
        text: String,
        serialNoDash: String? = null,
    ): List<Cheat> {
        val result = mutableListOf<Cheat>()
        var name: String? = null
        val codes = mutableListOf<String>()
        fun flush() {
            val n = name
            if (n != null) {
                if (codes.isEmpty()) result += Cheat(n, "", isHeader = true) else result += Cheat(n, codes.joinToString(" "))
            }
            name = null
            codes.clear()
        }
        text.lineSequence().map { it.trim() }.forEach { line ->
            when {
                line.startsWith("_C") -> {
                    flush()
                    name = line.drop(2).trimStart('0', '1', ' ').trim().ifEmpty { line.drop(3).trim() }
                }
                (line.startsWith("_L") || line.startsWith("_M")) && name != null -> codes += "_L " + line.drop(2).trim()
                line.startsWith("_S") && serialNoDash != null &&
                    !line.removePrefix("_S").trim().replace("-", "").equals(serialNoDash, true) -> flush()
            }
        }
        flush()
        return result.filterNot { !it.isHeader && it.code.contains('?') }
    }

    /** Writes cheats in the RetroArch .cht form [parse] reads back. */
    private fun toCht(cheats: List<Cheat>): String =
        buildString {
            append("cheats = ${cheats.size}\n\n")
            cheats.forEachIndexed { i, c ->
                val desc = c.description.replace("\"", "'")
                append("cheat${i}_desc = \"$desc\"\n")
                append("cheat${i}_code = \"${c.code.replace("\"", "")}\"\n\n")
            }
        }

    /**
     * Text sent to the core for one cheat.
     * PS1: "AAAAAAAA VVVV" pairs joined by '+'; 32-bit writes (type 90, which PCSX does not know)
     * become two 16-bit writes (type 80). PSP: CWCheat lines joined by spaces.
     * Nintendo: passed on as written, the way RetroArch does.
     */
    fun coreCode(
        game: Game,
        cheat: Cheat,
    ): String {
        if (game.systemId != SystemID.PSX.dbname) {
            return cheat.code.split('\n', '\r').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
        }
        val tokens = Regex("[0-9A-Fa-f]+").findAll(cheat.code).map { it.value }.toList()
        val pairs = mutableListOf<String>()
        var i = 0
        while (i + 1 < tokens.size) {
            val address = tokens[i].uppercase(Locale.ROOT)
            val value = tokens[i + 1].uppercase(Locale.ROOT)
            i += 2
            if (address.length != 8) continue
            if (address.startsWith("90") && value.length == 8) {
                val base = address.substring(2).toLong(16)
                pairs += "80${address.substring(2)} ${value.substring(4)}"
                pairs += "80${String.format(Locale.ROOT, "%06X", base + 2)} ${value.substring(0, 4)}"
            } else {
                pairs += "$address ${value.takeLast(4).padStart(4, '0')}"
            }
        }
        return pairs.joinToString("+")
    }

    // ------------------------------------------------------------------ parsing

    fun parse(text: String): List<Cheat> {
        val descriptions = mutableMapOf<Int, String>()
        val codes = mutableMapOf<Int, String>()
        val line = Regex("^\\s*cheat(\\d+)_(desc|code)\\s*=\\s*\"(.*)\"\\s*$")
        text.lineSequence().forEach { raw ->
            val match = line.find(raw) ?: return@forEach
            val index = match.groupValues[1].toInt()
            val value = match.groupValues[3]
            if (match.groupValues[2] == "desc") descriptions[index] = value else codes[index] = value
        }
        return descriptions.keys.sorted().mapNotNull { index ->
            val description = descriptions[index]?.trim().orEmpty()
            val code = codes[index]?.trim().orEmpty()
            val emptyCode = code.isEmpty() || code.replace(Regex("[_L0x\\s+]"), "").isEmpty()
            when {
                description.isEmpty() -> null
                emptyCode -> Cheat(description.trim('_', ' ', '[', ']', '>', '<'), "", isHeader = true)
                // Codes with '?' must be filled in by hand: hide them.
                code.contains('?') -> null
                else -> Cheat(description, code)
            }
        }
    }

    // ------------------------------------------------------------------ matching

    private fun index(
        context: Context,
        game: Game,
    ): List<String> {
        return indexes.getOrPut(game.systemId) {
            runCatching {
                context.assets.open("cheats/${game.systemId}.txt").bufferedReader().readLines().filter { it.isNotBlank() }
            }.getOrDefault(emptyList())
        }
    }

    /** Cheat lists for this game, best match first. */
    private fun findFileNames(
        context: Context,
        game: Game,
    ): List<String> {
        val names = index(context, game)
        val wanted =
            listOf(game.title, game.fileName.substringBeforeLast('.'))
                .filter { it.isNotBlank() }
        for (title in wanted) {
            val wantedKey = key(title)
            val wantedTags = regionTags(title)
            val matches = names.filter { key(it) == wantedKey }
            if (matches.isEmpty()) continue
            return matches.sortedWith(
                compareBy<String>(
                    { regionTags(it).intersect(wantedTags).size },
                    { if ("usa" in regionTags(it)) 1 else 0 },
                    { -it.length },
                ).reversed(),
            )
        }
        return emptyList()
    }

    private fun key(name: String): String =
        name.replace(TAGS, " ")
            .lowercase(Locale.ROOT)
            .replace("&", " and ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    /** Region tags, with PSP short codes mapped to the No-Intro names used in game titles. */
    private fun regionTags(name: String): Set<String> =
        TAGS.findAll(name)
            .flatMap { (it.groupValues[1] + it.groupValues[2]).split(',') }
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() && it !in CHEAT_DEVICES }
            .map {
                when (it) {
                    "us" -> "usa"
                    "eu" -> "europe"
                    "jp" -> "japan"
                    "as" -> "asia"
                    "kr" -> "korea"
                    else -> it
                }
            }
            .toSet()

    private fun sha1(value: String): String =
        MessageDigest.getInstance("SHA-1")
            .digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }
}
