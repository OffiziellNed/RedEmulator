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
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val link = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
            if (!AllFilesAccess.isGranted(applicationContext)) {
                return@withContext fail("Izinkan \"akses semua file\" dulu: tekan Scan HP di halaman depan.")
            }

            runCatching { setForeground(foregroundInfo("Menyiapkan download…", 0, 0)) }

            val client =
                OkHttpClient.Builder()
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(60, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .build()

            val folder = downloadFolder()
            folder.mkdirs()

            try {
                val response = LinkResolver(client).open(link)
                val name = LinkResolver.fileName(response)
                val target = uniqueFile(folder, name)
                val part = File(folder, target.name + ".part")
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
                                    return@withContext Result.failure(workDataOf(KEY_ERROR to "Download dibatalkan."))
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
                                        ),
                                    )
                                    updateNotification(target.name, done, total)
                                }
                            }
                        }
                    }
                }
                part.renameTo(target)

                var resultName = target.name
                val autoExtract =
                    SharedPreferencesHelper.getSharedPreferences(applicationContext)
                        .getBoolean(PREF_AUTO_EXTRACT, true)
                if (autoExtract && ArchiveExtractor.isArchive(target)) {
                    setProgress(workDataOf(KEY_NAME to target.name, KEY_EXTRACTING to true))
                    updateNotification("Mengekstrak ${target.name}…", 0, 0)
                    val destination = uniqueFile(folder, target.nameWithoutExtension)
                    try {
                        ArchiveExtractor.extract(target, destination)
                        target.delete()
                        resultName = destination.name
                    } catch (e: Throwable) {
                        Timber.e(e, "Extraction failed")
                        destination.deleteRecursively()
                        return@withContext fail("Download selesai, tapi arsip gagal diekstrak (${e.javaClass.simpleName}). File arsip tetap disimpan.")
                    }
                }

                LibraryIndexScheduler.scheduleLibrarySync(applicationContext)
                NotificationManagerCompat.from(applicationContext).cancel(NOTIFICATION_ID)
                Result.success(workDataOf(KEY_NAME to resultName))
            } catch (e: LinkResolver.LinkException) {
                fail(e.message ?: "Link tidak bisa diunduh.")
            } catch (e: Exception) {
                Timber.e(e, "Download failed")
                fail("Download gagal: ${e.message ?: e.javaClass.simpleName}")
            }
        }

    private fun fail(message: String): Result {
        NotificationManagerCompat.from(applicationContext).cancel(NOTIFICATION_ID)
        return Result.failure(workDataOf(KEY_ERROR to message))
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
        const val PREF_AUTO_EXTRACT = "purplepad_auto_extract"
        private const val CHANNEL_ID = "purplepad_downloads"
        private const val NOTIFICATION_ID = 7301

        @Suppress("DEPRECATION")
        fun downloadFolder(): File = File(Environment.getExternalStorageDirectory(), "PurplePad")

        fun enqueue(
            context: Context,
            url: String,
        ) {
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    UNIQUE_NAME,
                    ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<DownloadWork>()
                        .setInputData(workDataOf(KEY_URL to url))
                        .build(),
                )
        }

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
