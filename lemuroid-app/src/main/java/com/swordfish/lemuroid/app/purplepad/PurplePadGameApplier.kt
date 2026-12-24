package com.swordfish.lemuroid.app.purplepad

import com.swordfish.libretrodroid.LibretroDroid
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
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
    const val RESULT_CHEATS_APPLIED = "purplepad_cheats_applied"

    fun applyAll(
        context: Context,
        game: Game,
        view: GLRetroView,
    ) {
        runCatching { applyScreenMode(context, game, view) }.onFailure { Timber.e(it, "Screen mode") }
        runCatching { applyCheats(context, game, view) }.onFailure { Timber.e(it, "Cheats") }
    }

    /** Applies cheats now and once more after the next frame, then reports the count. */
    fun <T> applyCheatsAfterMenu(
        activity: T,
        game: Game,
        view: GLRetroView,
    ) where T : android.app.Activity, T : androidx.lifecycle.LifecycleOwner {
        val count = runCatching { applyCheats(activity, game, view) }.getOrDefault(0)
        activity.lifecycleScope.launch {
            runCatching {
                view.getGLRetroEvents()
                    .filterIsInstance<GLRetroView.GLRetroEvents.FrameRendered>()
                    .first()
                delay(300)
                applyCheats(activity, game, view)
            }
        }
        val message = if (count > 0) "$count cheat aktif" else "Cheat dimatikan"
        android.widget.Toast.makeText(activity, message, android.widget.Toast.LENGTH_SHORT).show()
    }

    // ------------------------------------------------------------------ cheats

    @Volatile private var cheatsWereApplied = false

    /** Returns how many cheats were switched on. */
    fun applyCheats(
        context: Context,
        game: Game,
        view: GLRetroView,
    ): Int {
        if (!CheatRepository.supports(game)) return 0
        val enabled = PurplePadGamePrefs.enabledCheats(context, game)
        val codes =
            CheatRepository.cachedCheats(context, game)
                .filter { !it.isHeader && it.id in enabled }
                .map { CheatRepository.coreCode(game, it) }
                .filter { it.isNotBlank() }
        if (game.systemId == SystemID.PSP.dbname) {
            view.updateVariables(Variable("ppsspp_cheats", "enabled"))
        }
        // Nothing to switch on and nothing was on before: leave the core alone.
        if (codes.isEmpty() && !cheatsWereApplied) return 0
        cheatsWereApplied = true
        // Clear the core's list, then hand it only the ticked cheats, numbered from 0.
        // Runs on the emulation thread without making the caller wait.
        view.queueEvent {
            runCatching {
                LibretroDroid.resetCheat()
                codes.forEachIndexed { index, code -> LibretroDroid.setCheat(index, true, code) }
                Timber.i("PurplePad cheats applied: ${codes.size}")
            }.onFailure { Timber.e(it, "Cheats") }
        }
        return codes.size
    }

    // ------------------------------------------------------------------ screen mode

    private const val TAG_LISTENER = 0x50504144 // "PPAD"

    /** The DS shows two screens (one for touch): zooming or stretching would cut one off. */
    fun supportsScreenModes(game: Game) = game.systemId != SystemID.NDS.dbname

    fun applyScreenMode(
        context: Context,
        game: Game,
        view: GLRetroView,
    ) {
        if (!supportsScreenModes(game)) return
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
            SystemID.GB.dbname, SystemID.GBC.dbname -> 160f / 144f
            SystemID.GBA.dbname -> 240f / 160f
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
