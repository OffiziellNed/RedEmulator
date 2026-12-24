package com.swordfish.lemuroid.lib.storage.local

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import java.io.File

/**
 * Red Emulator: whole-device game scanning.
 *
 * With "All files access" (Android 11+) or storage permission (Android 10 and older)
 * the library is built by walking every storage volume, keeping only PS1/PSP game files.
 */
object AllFilesAccess {
    /** PS1 and PSP game and disc-image extensions. */
    val GAME_EXTENSIONS =
        setOf(
            "cue", "bin", "img", "chd", "pbp", "m3u", "ccd", "sub", "ecm", "mds", "mdf",
            "iso", "cso",
            // Nintendo
            "nes", "smc", "sfc", "gb", "gbc", "gba", "n64", "z64", "v64", "nds",
        )

    private val SKIPPED_PATHS =
        setOf(
            "android/data",
            "android/obb",
            "android/media",
        )

    fun isGranted(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }

    fun isGameFile(file: File): Boolean = file.extension.lowercase() in GAME_EXTENSIONS

    /** Internal storage plus every removable volume (SD card, USB) the app can see. */
    fun storageRoots(context: Context): List<File> {
        val roots = mutableListOf<File>()
        runCatching { Environment.getExternalStorageDirectory() }.getOrNull()?.let { roots.add(it) }
        context.getExternalFilesDirs(null)
            .filterNotNull()
            .mapNotNull { appDir ->
                // /storage/XXXX-XXXX/Android/data/<package>/files -> /storage/XXXX-XXXX
                val path = appDir.absolutePath
                val index = path.indexOf("/Android/data/")
                if (index > 0) File(path.substring(0, index)) else null
            }
            .forEach { if (it !in roots) roots.add(it) }
        return roots.filter { it.exists() && it.canRead() }
    }

    fun shouldSkipDirectory(directory: File): Boolean {
        val path = directory.absolutePath.lowercase()
        return SKIPPED_PATHS.any { path.endsWith("/$it") || path.contains("/$it/") }
    }
}
