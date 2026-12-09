package com.swordfish.lemuroid.app.purplepad

import android.content.Context
import android.os.Build
import android.view.View
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.Variable
import timber.log.Timber

/** Applies PurplePad's per-game screen mode and cheats to a running game. */
object PurplePadGameApplier {
    fun applyAll(
        context: Context,
        game: Game,
        view: GLRetroView,
    ) {
        runCatching { applyScreenMode(context, game, view) }.onFailure { Timber.e(it, "Screen mode") }
        runCatching { applyCheats(context, game, view) }.onFailure { Timber.e(it, "Cheats") }
    }

    // ------------------------------------------------------------------ cheats

    fun applyCheats(
        context: Context,
        game: Game,
        view: GLRetroView,
    ) {
        if (!CheatRepository.supports(game)) return
        val enabled = PurplePadGamePrefs.enabledCheats(context, game)
        val cheats = CheatRepository.cachedCheats(context, game).filterNot { it.isHeader }
        if (game.systemId == SystemID.PSP.dbname) {
            view.updateVariables(Variable("ppsspp_cheats", "enabled"))
        }
        cheats.forEachIndexed { index, cheat ->
            val on = cheat.id in enabled
            // Every cheat is sent with its state, so ones turned off in the menu switch off here.
            view.setCheat(index, on, CheatRepository.coreCode(game, cheat))
        }
    }

    // ------------------------------------------------------------------ screen mode

    private const val TAG_LISTENER = 0x50504144 // "PPAD"

    fun applyScreenMode(
        context: Context,
        game: Game,
        view: GLRetroView,
    ) {
        val mode = PurplePadGamePrefs.screenMode(context, game)
        val contentAspect = contentAspect(game)
        if (view.getTag(TAG_LISTENER) == null) {
            view.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                val current = v.getTag(TAG_LISTENER) as? Pair<*, *> ?: return@addOnLayoutChangeListener
                scale(v, current.first as ScreenMode, current.second as Float)
            }
        }
        view.setTag(TAG_LISTENER, mode to contentAspect)
        scale(view, mode, contentAspect)
    }

    private fun contentAspect(game: Game): Float =
        when (game.systemId) {
            SystemID.PSP.dbname -> 480f / 272f
            else -> 4f / 3f
        }

    private fun scale(
        view: View,
        mode: ScreenMode,
        contentAspect: Float,
    ) {
        val width = view.width.toFloat()
        val height = view.height.toFloat()
        // Transforms on a SurfaceView follow the view from Android 7.0.
        if (width <= 0f || height <= 0f || Build.VERSION.SDK_INT < Build.VERSION_CODES.N || mode == ScreenMode.ORIGINAL) {
            view.scaleX = 1f
            view.scaleY = 1f
            return
        }
        val viewAspect = width / height
        // The core draws the game letterboxed inside the view; these factors undo the bars.
        val fillX = if (viewAspect > contentAspect) viewAspect / contentAspect else 1f
        val fillY = if (viewAspect < contentAspect) contentAspect / viewAspect else 1f
        when (mode) {
            ScreenMode.FULLSCREEN -> {
                view.scaleX = fillX
                view.scaleY = fillY
            }
            ScreenMode.WIDESCREEN -> {
                val uniform = maxOf(fillX, fillY)
                view.scaleX = uniform
                view.scaleY = uniform
            }
            ScreenMode.ORIGINAL -> Unit
        }
    }
}
