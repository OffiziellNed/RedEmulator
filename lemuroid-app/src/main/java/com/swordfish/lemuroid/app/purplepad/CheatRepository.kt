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
 * PurplePad cheats: the libretro-database cheat files (RetroArch .cht format) for PS1 and PSP,
 * downloaded once per game from GitHub and cached on the phone.
 */
object CheatRepository {
    private const val RAW_BASE = "https://raw.githubusercontent.com/libretro/libretro-database/master/cht"
    private val TAGS = Regex("\\(([^)]*)\\)|\\[([^]]*)]")
    private val CHEAT_DEVICES = setOf("gameshark", "game buster", "action replay", "codebreaker", "xploder", "pro action replay", "cwcheat")

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Volatile private var indexes: Map<String, List<String>>? = null

    fun supports(game: Game) = game.systemId == SystemID.PSX.dbname || game.systemId == SystemID.PSP.dbname

    private fun systemFolder(game: Game) =
        when (game.systemId) {
            SystemID.PSX.dbname -> "Sony - PlayStation"
            SystemID.PSP.dbname -> "Sony - PlayStation Portable"
            else -> null
        }

    private fun cacheFile(
        context: Context,
        game: Game,
    ) = File(File(context.filesDir, "cheats"), sha1(game.fileName) + ".cht")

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

    /** Downloads the cheat list for this game. Returns false when no list matches the game. */
    suspend fun download(
        context: Context,
        game: Game,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val folder = systemFolder(game) ?: return@withContext false
            val name = findFileName(context, game) ?: return@withContext false
            val url = "$RAW_BASE/${Uri.encode(folder)}/${Uri.encode(name)}.cht"
            val text =
                client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
                    response.body?.string() ?: ""
                }
            val file = cacheFile(context, game)
            file.parentFile?.mkdirs()
            file.writeText(text)
            true
        }

    /** Text sent to the core for one cheat. PS1 codes use '+' between lines, PSP codes spaces. */
    fun coreCode(
        game: Game,
        cheat: Cheat,
    ): String {
        val lines = cheat.code.split('\n', '\r').map { it.trim() }.filter { it.isNotEmpty() }
        return if (game.systemId == SystemID.PSX.dbname) {
            lines.joinToString("+") { it.replace(Regex("\\s+"), " ") }
        } else {
            lines.joinToString(" ")
        }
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
        val loaded =
            indexes ?: run {
                val map = mutableMapOf<String, List<String>>()
                for ((systemId, asset) in listOf(SystemID.PSX.dbname to "cheats/psx.txt", SystemID.PSP.dbname to "cheats/psp.txt")) {
                    map[systemId] =
                        runCatching {
                            context.assets.open(asset).bufferedReader().readLines().filter { it.isNotBlank() }
                        }.getOrDefault(emptyList())
                }
                map.also { indexes = it }
            }
        return loaded[game.systemId].orEmpty()
    }

    private fun findFileName(
        context: Context,
        game: Game,
    ): String? {
        val names = index(context, game)
        val wanted =
            listOf(game.title, game.fileName.substringBeforeLast('.'))
                .filter { it.isNotBlank() }
        for (title in wanted) {
            val wantedKey = key(title)
            val wantedTags = regionTags(title)
            val matches = names.filter { key(it) == wantedKey }
            if (matches.isEmpty()) continue
            return matches.maxWithOrNull(
                compareBy<String>(
                    { regionTags(it).intersect(wantedTags).size },
                    { if ("usa" in regionTags(it)) 1 else 0 },
                    { -it.length },
                ),
            )
        }
        return null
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
