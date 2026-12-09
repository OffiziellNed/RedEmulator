package com.swordfish.lemuroid.app.purplepad

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray

/**
 * PurplePad: the links waiting to be downloaded, kept on the phone so nothing is lost when the
 * signal drops, the app is closed or the phone restarts. A link leaves the list only when it is
 * fully downloaded, or when the link itself is bad (private, deleted, not recognised).
 */
object DownloadQueue {
    private const val PREFS = "purplepad_downloads"
    private const val KEY = "queue"
    private val lock = Any()
    private val state = MutableStateFlow<List<String>?>(null)

    fun flow(context: Context): StateFlow<List<String>?> {
        if (state.value == null) state.value = read(context)
        return state
    }

    fun all(context: Context): List<String> = synchronized(lock) { read(context) }

    fun first(context: Context): String? = all(context).firstOrNull()

    fun add(
        context: Context,
        links: List<String>,
    ) = synchronized(lock) {
        val current = read(context)
        write(context, current + links.filterNot { it in current })
    }

    fun remove(
        context: Context,
        link: String,
    ) = synchronized(lock) { write(context, read(context) - link) }

    /** Moves a link that keeps failing to the back, so the others get their turn. */
    fun moveToBack(
        context: Context,
        link: String,
    ) = synchronized(lock) {
        val current = read(context)
        if (link in current) write(context, current - link + link)
    }

    fun clear(context: Context) = synchronized(lock) { write(context, emptyList()) }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun read(context: Context): List<String> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { array.getString(it) }
        }.getOrDefault(emptyList())
    }

    private fun write(
        context: Context,
        links: List<String>,
    ) {
        prefs(context).edit().putString(KEY, JSONArray(links).toString()).commit()
        state.value = links
    }
}
