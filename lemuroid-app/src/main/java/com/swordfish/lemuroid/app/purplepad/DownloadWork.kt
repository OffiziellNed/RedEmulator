package com.swordfish.lemuroid.app.purplepad

import kotlinx.coroutines.delay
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

    private lateinit var client: OkHttpClient

    /**
     * Works through [DownloadQueue] one link at a time. A link that fails because of the signal or a
     * busy server is tried again a few times here (continuing where it stopped), and if it still fails
     * the whole job asks Android to run it again later, once there is internet. Nothing needs to be
     * typed in again.
     */
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val context = applicationContext
            if (!AllFilesAccess.isGranted(context)) {
                notifyProblem("Izinkan \"akses semua file\" dulu: tekan Scan HP di halaman depan.")
                return@withContext Result.success()
            }
            runCatching { setForeground(foregroundInfo("Menyiapkan download…", 0, 0)) }

            client =
                OkHttpClient.Builder()
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(60, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .retryOnConnectionFailure(true)
                    .build()
            val resolver = LinkResolver(client, applicationContext)
            val root = downloadFolder()
            root.mkdirs()
            var anyDownloaded = false

            try {
                while (true) {
                    if (isStopped) throw Cancelled()
                    val link = DownloadQueue.first(context) ?: break
                    var attempt = 0
                    while (true) {
                        try {
                            process(resolver, link, root)
                            DownloadQueue.remove(context, link)
                            anyDownloaded = true
                            break
                        } catch (e: Cancelled) {
                            throw e
                        } catch (e: LinkResolver.LinkException) {
                            // The link itself is wrong: drop it and say why.
                            DownloadQueue.remove(context, link)
                            notifyProblem(e.message ?: "Link tidak bisa diunduh.")
                            break
                        } catch (e: Exception) {
                            // Signal, timeout, busy server...: wait a bit and continue where it stopped.
                            attempt++
                            Timber.w(e, "Download attempt $attempt failed")
                            if (attempt >= MAX_ATTEMPTS) {
                                DownloadQueue.moveToBack(context, link)
                                if (anyDownloaded) LibraryIndexScheduler.scheduleLibrarySync(context)
                                cancelNotification()
                                return@withContext Result.retry()
                            }
                            setProgress(workDataOf(KEY_NAME to "Koneksi terputus, mencoba lagi ($attempt/${MAX_ATTEMPTS - 1})…"))
                            delay(5_000L * attempt)
                        }
                    }
                }
            } catch (e: Cancelled) {
                // Cancelled by the user: the queue was cleared by cancel().
            }
            if (anyDownloaded) LibraryIndexScheduler.scheduleLibrarySync(context)
            cancelNotification()
            Result.success()
        }

    private suspend fun process(
        resolver: LinkResolver,
        link: String,
        root: File,
    ) {
        // A file address caught from the in-app Mediafire page, with the page's cookies.
        parseDirect(link)?.let { direct ->
            setProgress(workDataOf(KEY_NAME to direct.name))
            val builder =
                okhttp3.Request.Builder()
                    .url(direct.url)
                    .header("User-Agent", direct.userAgent)
            direct.referer?.let { builder.header("Referer", it) }
            direct.cookies?.let { builder.header("Cookie", it) }
            val response = client.newCall(builder.build()).execute()
            if (!response.isSuccessful) {
                response.close()
                if (response.code == 403 || response.code == 404 || response.code == 410) {
                    throw LinkResolver.LinkException("Link Mediafire untuk ${direct.name} sudah kedaluwarsa. Buka lagi link-nya dari halaman Download.")
                }
                throw java.io.IOException("HTTP ${response.code}")
            }
            val file = save(response, root, direct.name, 1, 1, keepName = false)
            extractIfWanted(file)
            return
        }
        val ambiguous = LinkResolver.ambiguousDriveId(link)
        val folderId =
            LinkResolver.driveFolderId(link)
                ?: ambiguous?.takeIf { id -> runCatching { resolver.listDriveFolder(id).files.isNotEmpty() }.getOrDefault(false) }
        if (folderId != null) {
            downloadDriveFolder(resolver, folderId, root)
        } else {
            setProgress(workDataOf(KEY_NAME to "Membaca link…"))
            val response = resolver.open(link)
            val name = LinkResolver.fileName(response)
            val file = save(response, root, name, 1, 1, keepName = false)
            extractIfWanted(file)
        }
    }

    /** Every file of a public Drive folder goes into PurplePad/<folder name>/, sub-folders kept. */
    private suspend fun downloadDriveFolder(
        resolver: LinkResolver,
        folderId: String,
        root: File,
    ) {
        setProgress(workDataOf(KEY_NAME to "Membaca isi folder…"))
        val folder = resolver.listDriveFolder(folderId)
        if (folder.files.isEmpty()) throw LinkResolver.LinkException("Folder \"${folder.name}\" kosong atau tidak bisa dibaca.")

        val base = File(root, folder.name)
        var lastError: Exception? = null
        folder.files.forEachIndexed { index, item ->
            if (isStopped) throw Cancelled()
            val dir = if (item.relativeDir.isEmpty()) base else File(base, item.relativeDir)
            dir.mkdirs()
            if (alreadyDone(dir, item.name)) return@forEachIndexed
            try {
                val response = resolver.openDriveFile(item.id)
                val file = save(response, dir, item.name, index + 1, folder.files.size, keepName = true)
                extractIfWanted(file)
            } catch (e: Cancelled) {
                throw e
            } catch (e: LinkResolver.LinkException) {
                Timber.e(e, "Folder file skipped: ${item.name}")
            } catch (e: Exception) {
                // Keep going with the other files; this one is fetched again on the next try.
                Timber.w(e, "Folder file failed: ${item.name}")
                lastError = e
            }
        }
        lastError?.let { throw it }
    }

    /** True when the file (or what it was unpacked into) is already there from an earlier run. */
    private fun alreadyDone(
        dir: File,
        name: String,
    ): Boolean {
        val file = File(dir, name)
        if (file.exists() && file.length() > 0) return true
        val unpacked = File(dir, file.nameWithoutExtension)
        return ArchiveExtractor.isArchive(file) && unpacked.isDirectory && (unpacked.list()?.isNotEmpty() == true)
    }

    /**
     * Streams [response] into [dir]/[name] with progress. A half-finished ".part" file from an earlier
     * try is continued from where it stopped when the server allows it.
     */
    private suspend fun save(
        response: okhttp3.Response,
        dir: File,
        name: String,
        index: Int,
        count: Int,
        keepName: Boolean,
    ): File {
        val part = File(dir, "$name.part")
        var active = response
        var offset = 0L
        if (part.exists() && part.length() > 0) {
            val url = response.request.url
            response.close()
            active =
                client.newCall(
                    okhttp3.Request.Builder()
                        .url(url)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) PurplePad")
                        .header("Range", "bytes=${part.length()}-")
                        .build(),
                ).execute()
            if (active.code == 206) {
                offset = part.length()
            } else if (!active.isSuccessful) {
                active.close()
                part.delete()
                throw java.io.IOException("Lanjutan download ditolak (HTTP ${active.code})")
            }
        }

        val total = active.body?.contentLength()?.takeIf { it > 0 }?.plus(offset) ?: -1L
        active.use {
            val body = it.body ?: throw java.io.IOException("File kosong.")
            body.byteStream().use { input ->
                java.io.FileOutputStream(part, offset > 0).use { output ->
                    val buffer = ByteArray(256 * 1024)
                    var done = offset
                    var lastUpdate = 0L
                    var lastBytes = done
                    while (true) {
                        if (isStopped) throw Cancelled()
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
                                    KEY_NAME to name,
                                    KEY_DONE to done,
                                    KEY_TOTAL to total,
                                    KEY_SPEED to speed,
                                    KEY_INDEX to index,
                                    KEY_COUNT to count,
                                ),
                            )
                            updateNotification(if (count > 1) "($index/$count) $name" else name, done, total)
                        }
                    }
                    if (total > 0 && done < total) throw java.io.IOException("Download terputus di tengah")
                }
            }
        }
        val target = if (keepName) File(dir, name).also { if (it.exists()) it.delete() } else uniqueFile(dir, name)
        part.renameTo(target)
        return target
    }

    /** Unpacks zip/7z/rar next to the archive when the setting is on. */
    private suspend fun extractIfWanted(file: File): File {
        val autoExtract =
            SharedPreferencesHelper.getSharedPreferences(applicationContext)
                .getBoolean(PREF_AUTO_EXTRACT, true)
        if (!autoExtract || !ArchiveExtractor.isArchive(file)) return file
        setProgress(workDataOf(KEY_NAME to file.name, KEY_EXTRACTING to true))
        updateNotification("Mengekstrak ${file.name}…", 0, 0)
        val destination = File(file.parentFile, file.nameWithoutExtension)
        return try {
            ArchiveExtractor.extract(file, destination)
            file.delete()
            destination
        } catch (e: Throwable) {
            Timber.e(e, "Extraction failed")
            notifyProblem("Arsip ${file.name} gagal diekstrak (${e.javaClass.simpleName}). File arsipnya tetap disimpan.")
            file
        }
    }

    private fun cancelNotification() {
        NotificationManagerCompat.from(applicationContext).cancel(NOTIFICATION_ID)
    }

    /** One short message for a link that cannot be downloaded (no list of past downloads is kept). */
    @android.annotation.SuppressLint("MissingPermission")
    private fun notifyProblem(message: String) {
        ensureChannel()
        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(
                PROBLEM_NOTIFICATION_ID,
                NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_lemuroid_tiny)
                    .setContentTitle("Download tidak bisa dilanjutkan")
                    .setContentText(message)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                    .setAutoCancel(true)
                    .build(),
            )
        }
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(applicationContext, message, android.widget.Toast.LENGTH_LONG).show()
        }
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
        private const val PROBLEM_NOTIFICATION_ID = 7302
        private const val MAX_ATTEMPTS = 4

        @Suppress("DEPRECATION")
        fun downloadFolder(): File = File(Environment.getExternalStorageDirectory(), "PurplePad")

        /** Adds links to the end of the queue and makes sure the downloader runs. */
        fun enqueue(
            context: Context,
            urls: List<String>,
        ) {
            DownloadQueue.add(context, urls)
            ensureRunning(context)
        }

        /** Starts the downloader if links are waiting and it is not already running or scheduled. */
        fun ensureRunning(context: Context) {
            if (DownloadQueue.all(context).isEmpty()) return
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    UNIQUE_NAME,
                    ExistingWorkPolicy.KEEP,
                    OneTimeWorkRequestBuilder<DownloadWork>()
                        .setConstraints(
                            androidx.work.Constraints.Builder()
                                .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                                .build(),
                        )
                        .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                        .build(),
                )
        }

        private const val DIRECT_PREFIX = "direct:"

        class Direct(val url: String, val name: String, val userAgent: String, val cookies: String?, val referer: String?)

        /** Queues a file address caught from the in-app Mediafire page. */
        fun enqueueDirect(
            context: Context,
            url: String,
            name: String,
            userAgent: String,
            cookies: String?,
            referer: String?,
        ) {
            val json =
                org.json.JSONObject()
                    .put("url", url)
                    .put("name", LinkResolver.safeName(name))
                    .put("ua", userAgent)
                    .put("cookies", cookies ?: "")
                    .put("referer", referer ?: "")
            enqueue(context, listOf(DIRECT_PREFIX + json.toString()))
        }

        fun parseDirect(item: String): Direct? {
            if (!item.startsWith(DIRECT_PREFIX)) return null
            return runCatching {
                val o = org.json.JSONObject(item.removePrefix(DIRECT_PREFIX))
                Direct(
                    o.getString("url"),
                    o.getString("name"),
                    o.getString("ua"),
                    o.optString("cookies").ifEmpty { null },
                    o.optString("referer").ifEmpty { null },
                )
            }.getOrNull()
        }

        /** Short label for a queued item, shown on the Download page. */
        fun displayName(item: String?): String {
            if (item == null) return "Download"
            parseDirect(item)?.let { return it.name }
            if (LinkResolver.driveFolderId(item) != null) return "Folder Google Drive"
            if (item.contains("drive.google.com") || item.contains("drive.usercontent.google.com")) return "File Google Drive"
            return runCatching { android.net.Uri.parse(item).host?.removePrefix("www.") }.getOrNull() ?: item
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
            DownloadQueue.clear(context)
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
