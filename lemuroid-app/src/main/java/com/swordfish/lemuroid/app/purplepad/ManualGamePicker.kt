package com.swordfish.lemuroid.app.purplepad

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.widget.Toast
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.lib.library.PurplePadManualGames
import com.swordfish.lemuroid.lib.library.PurplePadSystemGuess
import com.swordfish.lemuroid.lib.library.SystemID
import java.io.File

/**
 * PurplePad: adds a game file the user picked by hand. The file stays where it is; its path is
 * remembered so every scan includes it, and a scan starts right away.
 */
object ManualGamePicker {
    fun onPicked(
        context: Context,
        uri: Uri,
    ) {
        val file = resolveFile(context, uri)
        if (file == null || !file.exists()) {
            toast(context, "File ini tidak bisa dibaca. Pilih dari penyimpanan HP atau kartu SD.")
            return
        }
        val game =
            when (file.extension.lowercase()) {
                // A .bin needs its .cue next to it.
                "bin", "img" ->
                    file.parentFile?.listFiles()?.firstOrNull { it.extension.equals("cue", true) && it.nameWithoutExtension == file.nameWithoutExtension }
                        ?: file.parentFile?.listFiles()?.firstOrNull { it.extension.equals("cue", true) }
                else -> file
            }
        if (game == null) {
            toast(context, "File .bin butuh file .cue di folder yang sama.")
            return
        }
        val system = PurplePadSystemGuess.guess(game)
        if (system == null) {
            toast(context, "Bukan file game PS1/PSP (.cue, .chd, .iso, .cso, .pbp, .m3u).")
            return
        }
        PurplePadManualGames.add(context, game.absolutePath)
        LibraryIndexScheduler.scheduleLibrarySync(context.applicationContext)
        val label = if (system == SystemID.PSP) "PSP" else "PS1"
        toast(context, "${game.nameWithoutExtension} ($label) ditambahkan, sedang dimasukkan ke daftar…")
    }

    /** Turns a picker address into a real file path (internal storage, SD card, Downloads). */
    private fun resolveFile(
        context: Context,
        uri: Uri,
    ): File? {
        if (uri.scheme == "file") return uri.path?.let { File(it) }
        val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
        val type = docId.substringBefore(':')
        val rest = docId.substringAfter(':', "")
        return when {
            type == "raw" -> File(rest)
            type.equals("primary", true) -> File(Environment.getExternalStorageDirectory(), rest)
            uri.authority == "com.android.providers.downloads.documents" -> {
                if (docId.startsWith("/")) return File(docId)
                val name =
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    } ?: return null
                @Suppress("DEPRECATION")
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name)
            }
            uri.authority == "com.android.externalstorage.documents" -> File("/storage/$type", rest)
            else -> null
        }
    }

    private fun toast(
        context: Context,
        message: String,
    ) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}
