package com.swordfish.lemuroid.app.purplepad

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.utils.android.createSyncForegroundInfo
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.local.AllFilesAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * PurplePad: downloads a game from a Google Drive or Mediafire link into the "PurplePad" folder,
 * unpacks zip/7z/rar if asked, then rescans the library.
 */
class DownloadWork(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    /** Thrown when the user cancels: stops the whole job. */
    private class Cancelled : Exception()

    // Each link in the queue always ends "successfully" (with an error message when it went wrong),
    // so one bad link does not cancel the links queued after it.
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val link = inputData.getString(KEY_URL) ?: return@withContext Result.success()
            if (!AllFilesAccess.isGranted(applicationContext)) {
                return@withContext done(error = "Izinkan \"akses semua file\" dulu: tekan Scan HP di halaman depan.")
            }

            runCatching { setForeground(foregroundInfo("Menyiapkan download…", 0, 0)) }

            val client =
                OkHttpClient.Builder()
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(60, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .build()
            val resolver = LinkResolver(client)
            val root = downloadFolder()
            root.mkdirs()

            try {
                val ambiguous = LinkResolver.ambiguousDriveId(link)
                val folderId =
                    LinkResolver.driveFolderId(link)
                        ?: ambiguous?.takeIf { id -> runCatching { resolver.listDriveFolder(id).files.isNotEmpty() }.getOrDefault(false) }
                if (folderId != null) {
                    downloadDriveFolder(resolver, folderId, root)
                } else {
                    val response = resolver.open(link)
                    val name = LinkResolver.fileName(response)
                    val file = save(response, root, name, 1, 1)
                    val result = extractIfWanted(file)
                    LibraryIndexScheduler.scheduleLibrarySync(applicationContext)
                    done(name = result.name)
                }
            } catch (e: Cancelled) {
                done(error = "Download dibatalkan.")
            } catch (e: LinkResolver.LinkException) {
                done(error = e.message ?: "Link tidak bisa diunduh.")
            } catch (e: Exception) {
                Timber.e(e, "Download failed")
                done(error = "Download gagal: ${e.message ?: e.javaClass.simpleName}")
            }
        }

    /** Every file of a public Drive folder goes into PurplePad/<folder name>/, sub-folders kept. */
    private suspend fun downloadDriveFolder(
        resolver: LinkResolver,
        folderId: String,
        root: File,
    ): Result {
        setProgress(workDataOf(KEY_NAME to "Membaca isi folder…"))
        val folder = resolver.listDriveFolder(folderId)
        if (folder.files.isEmpty()) throw LinkResolver.LinkException("Folder \"${folder.name}\" kosong atau tidak bisa dibaca.")

        val base = File(root, folder.name)
        val failed = mutableListOf<String>()
        folder.files.forEachIndexed { index, item ->
            if (isStopped) throw Cancelled()
            val dir = if (item.relativeDir.isEmpty()) base else File(base, item.relativeDir)
            dir.mkdirs()
            val existing = File(dir, item.name)
            if (existing.exists() && existing.length() > 0) return@forEachIndexed // already downloaded earlier
            try {
                val response = resolver.openDriveFile(item.id)
                val file = save(response, dir, item.name, index + 1, folder.files.size, replaceExisting = true)
                extractIfWanted(file)
            } catch (e: Cancelled) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Folder file failed: ${item.name}")
                failed += item.name
            }
        }
        LibraryIndexScheduler.scheduleLibrarySync(applicationContext)
        val ok = folder.files.size - failed.size
        return done(
            name = "${folder.name} ($ok/${folder.files.size} file)",
            error = if (failed.isEmpty()) null else "Gagal: ${failed.take(3).joinToString()}${if (failed.size > 3) " +${failed.size - 3} lagi" else ""}",
        )
    }

    /** Streams [response] into [dir]/[name] with progress. */
    private suspend fun save(
        response: okhttp3.Response,
        dir: File,
        name: String,
        index: Int,
        count: Int,
        replaceExisting: Boolean = false,
    ): File {
        val target = if (replaceExisting) File(dir, name) else uniqueFile(dir, name)
        val part = File(dir, target.name + ".part")
        val total = response.body?.contentLength() ?: -1L
        response.use {
            val body = it.body ?: throw LinkResolver.LinkException("File kosong.")
            body.byteStream().use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(256 * 1024)
                    var done = 0L
                    var lastUpdate = 0L
                    var lastBytes = 0L
                    while (true) {
                        if (isStopped) {
                            part.delete()
                            throw Cancelled()
                        }
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        val now = System.currentTimeMillis()
                        if (now - lastUpdate > 700) {
                            val speed = if (lastUpdate == 0L) 0L else (done - lastBytes) * 1000 / (now - lastUpdate)
                            lastUpdate = now
                            lastBytes = done
                            setProgress(
                                workDataOf(
                                    KEY_NAME to target.name,
                                    KEY_DONE to done,
                                    KEY_TOTAL to total,
                                    KEY_SPEED to speed,
                                    KEY_INDEX to index,
                                    KEY_COUNT to count,
                                ),
                            )
                            val title = if (count > 1) "($index/$count) ${target.name}" else target.name
                            updateNotification(title, done, total)
                        }
                    }
                }
            }
        }
        if (target.exists()) target.delete()
        part.renameTo(target)
        return target
    }

    /** Unpacks zip/7z/rar next to the archive when the setting is on. Returns what to report. */
    private suspend fun extractIfWanted(file: File): File {
        val autoExtract =
            SharedPreferencesHelper.getSharedPreferences(applicationContext)
                .getBoolean(PREF_AUTO_EXTRACT, true)
        if (!autoExtract || !ArchiveExtractor.isArchive(file)) return file
        setProgress(workDataOf(KEY_NAME to file.name, KEY_EXTRACTING to true))
        updateNotification("Mengekstrak ${file.name}…", 0, 0)
        val destination = uniqueFile(file.parentFile!!, file.nameWithoutExtension)
        return try {
            ArchiveExtractor.extract(file, destination)
            file.delete()
            destination
        } catch (e: Throwable) {
            Timber.e(e, "Extraction failed")
            destination.deleteRecursively()
            throw LinkResolver.LinkException("Arsip ${file.name} gagal diekstrak (${e.javaClass.simpleName}). File arsip tetap disimpan.")
        }
    }

    private fun done(
        name: String? = null,
        error: String? = null,
    ): Result {
        NotificationManagerCompat.from(applicationContext).cancel(NOTIFICATION_ID)
        val data = mutableListOf<Pair<String, Any?>>(KEY_URL to inputData.getString(KEY_URL))
        if (name != null) data += KEY_NAME to name
        if (error != null) data += KEY_ERROR to error
        return Result.success(workDataOf(*data.toTypedArray()))
    }

    private fun uniqueFile(
        folder: File,
        name: String,
    ): File {
        var candidate = File(folder, name)
        var counter = 1
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty() || it == name) "" else ".$it" }
        while (candidate.exists()) {
            candidate = File(folder, "$base ($counter)$ext")
            counter++
        }
        return candidate
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Download game", NotificationManager.IMPORTANCE_LOW),
                )
            }
        }
    }

    private fun buildNotification(
        title: String,
        done: Long,
        total: Long,
    ) = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_lemuroid_tiny)
        .setContentTitle(title)
        .setContentText(if (total > 0) "${formatBytes(done)} / ${formatBytes(total)}" else formatBytes(done))
        .setProgress(100, if (total > 0) (done * 100 / total).toInt() else 0, total <= 0)
        .setOngoing(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .build()

    private fun foregroundInfo(
        title: String,
        done: Long,
        total: Long,
    ): androidx.work.ForegroundInfo {
        ensureChannel()
        return createSyncForegroundInfo(NOTIFICATION_ID, buildNotification(title, done, total))
    }

    private fun updateNotification(
        title: String,
        done: Long,
        total: Long,
    ) {
        runCatching { setForegroundAsync(foregroundInfo(title, done, total)) }
    }

    companion object {
        const val UNIQUE_NAME = "purplepad_download"
        const val KEY_URL = "url"
        const val KEY_NAME = "name"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_SPEED = "speed"
        const val KEY_ERROR = "error"
        const val KEY_EXTRACTING = "extracting"
        const val KEY_INDEX = "index"
        const val KEY_COUNT = "count"
        const val PREF_AUTO_EXTRACT = "purplepad_auto_extract"
        private const val CHANNEL_ID = "purplepad_downloads"
        private const val NOTIFICATION_ID = 7301

        @Suppress("DEPRECATION")
        fun downloadFolder(): File = File(Environment.getExternalStorageDirectory(), "PurplePad")

        /** Adds a link to the end of the queue; links are downloaded one after another. */
        fun enqueue(
            context: Context,
            url: String,
        ) {
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    UNIQUE_NAME,
                    ExistingWorkPolicy.APPEND_OR_REPLACE,
                    OneTimeWorkRequestBuilder<DownloadWork>()
                        .setInputData(workDataOf(KEY_URL to url))
                        .addTag(UNIQUE_NAME)
                        .build(),
                )
        }

        /** Splits pasted text into links (one per line or separated by spaces). */
        fun links(text: String): List<String> =
            Regex(
                "https?://\\S+|(?:[A-Za-z0-9-]+\\.)*(?:google\\.com|mediafire\\.com)/\\S+",
                RegexOption.IGNORE_CASE,
            ).findAll(text)
                .map { it.value.trimEnd(',', ';', ')', '.', '"', '\'') }
                .map { if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "https://$it" }
                .distinct()
                .toList()

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_NAME)
        }

        fun formatBytes(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024) return String.format("%.0f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024) return String.format("%.1f MB", mb)
            return String.format("%.2f GB", mb / 1024.0)
        }
    }
}
