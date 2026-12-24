package com.swordfish.lemuroid.lib.library

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.RandomAccessFile

/**
 * PurplePad: decides whether a game file is PS1 or PSP when the game database does not know it
 * (translated or patched games, .chd files, files outside a "psx"/"psp" folder...).
 */
object PurplePadSystemGuess {
    /** Returns the system, or null when the file is not a game we can start. */
    fun guess(file: File): SystemID? {
        return when (file.extension.lowercase()) {
            "cue", "chd", "m3u" -> SystemID.PSX
            // A loose .bin/.img (no .cue): played directly if it is a PS1 data disc. Audio tracks
            // ("Track 02.bin"...) have no data header and are left out so they don't show up as games.
            "bin", "img" -> if (isPs1DataImage(file)) SystemID.PSX else null
            "cso" -> SystemID.PSP
            "nes" -> SystemID.NES
            "smc", "sfc" -> SystemID.SNES
            "gb" -> SystemID.GB
            "gbc" -> SystemID.GBC
            "gba" -> SystemID.GBA
            "n64", "z64", "v64" -> SystemID.N64
            "nds" -> SystemID.NDS
            "iso" -> isoSystem(file)
            "pbp" -> if (containsAny(file, 512 * 1024, "PSISOIMG", "PSTITLEIMG")) SystemID.PSX else SystemID.PSP
            else -> null
        }
    }

    fun guess(uri: Uri): SystemID? {
        if (uri.scheme != null && uri.scheme != "file") return null
        val path = uri.path ?: return null
        return guess(File(path))
    }

    private val CD_SYNC = byteArrayOf(0, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, 0)

    /** Raw CD image (2352-byte sectors, starts with the sync pattern) or plain 2048-byte ISO data. */
    fun isPs1DataImage(file: File): Boolean =
        runCatching {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 0x9000) return@use false
                val head = ByteArray(12)
                raf.readFully(head)
                if (head.contentEquals(CD_SYNC)) return@use true
                val iso = ByteArray(5)
                raf.seek(0x8001)
                raf.readFully(iso)
                String(iso, Charsets.US_ASCII) == "CD001"
            }
        }.getOrDefault(false)

    /** ISO 9660: the system identifier at byte 0x8008 says "PSP GAME" on UMDs and "PLAYSTATION" on PS1 discs. */
    private fun isoSystem(file: File): SystemID {
        val id =
            runCatching {
                RandomAccessFile(file, "r").use { raf ->
                    val buffer = ByteArray(32)
                    raf.seek(0x8008)
                    raf.readFully(buffer)
                    String(buffer, Charsets.US_ASCII).trim()
                }
            }.getOrDefault("")
        return when {
            id.startsWith("PSP GAME") -> SystemID.PSP
            id.startsWith("PLAYSTATION") -> SystemID.PSX
            file.length() > 900L * 1024 * 1024 -> SystemID.PSP
            else -> SystemID.PSX
        }
    }

    private fun containsAny(
        file: File,
        limit: Int,
        vararg needles: String,
    ): Boolean =
        runCatching {
            val bytes = ByteArray(minOf(limit.toLong(), file.length()).toInt())
            RandomAccessFile(file, "r").use { it.readFully(bytes) }
            val text = String(bytes, Charsets.ISO_8859_1)
            needles.any { text.contains(it) }
        }.getOrDefault(false)
}

/** PurplePad: game files the user picked by hand; the scan always includes them. */
object PurplePadManualGames {
    private const val PREFS = "purplepad_manual_games"
    private const val KEY = "paths"

    fun all(context: Context): Set<String> =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY, emptySet()).orEmpty().toSet()

    fun add(
        context: Context,
        path: String,
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putStringSet(KEY, all(context) + path).commit()
    }
}
