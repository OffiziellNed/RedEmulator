package com.swordfish.lemuroid.lib.library

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/**
 * PurplePad: progress of the phone scan as a percentage (null when no scan runs).
 * 0-40%: walking the folders. 40-100%: adding the games found.
 */
object ScanProgress {
    private val state = MutableStateFlow<Int?>(null)
    val percent: StateFlow<Int?> = state

    @Volatile private var total = 0

    @Volatile private var done = 0

    fun start() {
        total = 0
        done = 0
        state.value = 0
    }

    /** [fraction] of the folder walk done (0..1). */
    fun walking(fraction: Float) {
        set((fraction.coerceIn(0f, 1f) * 40f).roundToInt())
    }

    fun found(count: Int) {
        total = count
        done = 0
        set(40)
    }

    @Synchronized
    fun processed(count: Int) {
        done += count
        val t = total
        if (t > 0) set(40 + (done.toFloat() / t * 60f).roundToInt().coerceAtMost(60))
    }

    fun finish() {
        state.value = null
    }

    private fun set(value: Int) {
        val current = state.value ?: return
        // Never go backwards on screen.
        if (value > current) state.value = value.coerceAtMost(99)
    }
}
