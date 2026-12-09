package com.swordfish.lemuroid.app.purplepad

import android.content.Context
import com.swordfish.lemuroid.lib.library.db.entity.Game
import org.json.JSONArray
import org.json.JSONObject

/** How the game picture fills the screen. */
enum class ScreenMode(val key: String) {
    /** The game's own shape, with empty space at the sides. */
    ORIGINAL("original"),

    /** Zoomed to fill the screen without distortion; a little of the top and bottom is cut. */
    WIDESCREEN("widescreen"),

    /** Stretched to fill the whole screen; the picture may look wider. */
    FULLSCREEN("fullscreen"),
    ;

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: ORIGINAL
    }
}

/** A cheat the user typed in. */
data class CustomCheat(val name: String, val code: String)

/** PurplePad settings kept per game: screen mode, enabled cheats and custom cheat codes. */
object PurplePadGamePrefs {
    private const val PREFS = "purplepad_game"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(
        game: Game,
        what: String,
    ) = "${game.fileName}|$what"

    fun screenMode(
        context: Context,
        game: Game,
    ): ScreenMode = ScreenMode.fromKey(prefs(context).getString(key(game, "screen"), null))

    fun setScreenMode(
        context: Context,
        game: Game,
        mode: ScreenMode,
    ) {
        prefs(context).edit().putString(key(game, "screen"), mode.key).apply()
    }

    /** Enabled cheats, by description and code, so they survive a refreshed cheat list. */
    fun enabledCheats(
        context: Context,
        game: Game,
    ): Set<String> = prefs(context).getStringSet(key(game, "cheats"), emptySet()) ?: emptySet()

    fun setCheatEnabled(
        context: Context,
        game: Game,
        cheatId: String,
        enabled: Boolean,
    ) {
        val updated = enabledCheats(context, game).toMutableSet()
        if (enabled) updated.add(cheatId) else updated.remove(cheatId)
        prefs(context).edit().putStringSet(key(game, "cheats"), updated).apply()
    }

    fun customCheats(
        context: Context,
        game: Game,
    ): List<CustomCheat> {
        val raw = prefs(context).getString(key(game, "custom"), null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map {
                val item = array.getJSONObject(it)
                CustomCheat(item.getString("name"), item.getString("code"))
            }
        }.getOrDefault(emptyList())
    }

    fun setCustomCheats(
        context: Context,
        game: Game,
        cheats: List<CustomCheat>,
    ) {
        val array = JSONArray()
        cheats.forEach { array.put(JSONObject().put("name", it.name).put("code", it.code)) }
        prefs(context).edit().putString(key(game, "custom"), array.toString()).apply()
    }
}
