package com.swordfish.lemuroid.app.purplepad

import android.util.Base64
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Turns a Google Drive or Mediafire share link into the request that returns the file itself.
 * Both sites put a web page in front of the file; this reads that page the way a browser would.
 * If they change their pages, this is the part that needs updating.
 */
class LinkResolver(
    private val client: OkHttpClient,
    private val context: android.content.Context? = null,
) {
    /** The link itself is wrong (private, deleted, not recognised): retrying will not help. */
    class LinkException(message: String) : Exception(message)

    /** A temporary problem on the server side (busy, quota, 5xx): worth trying again later. */
    class RetryLater(message: String) : java.io.IOException(message)

    /** Opens the file stream. The caller must close the response. */
    fun open(link: String): Response {
        val url = link.trim()
        val host = url.toHttpUrlOrNull()?.host?.lowercase() ?: throw LinkException("Link tidak valid.")
        return when {
            host.contains("drive.google.com") || host.contains("drive.usercontent.google.com") || host.contains("docs.google.com") ->
                openGoogleDrive(url)
            host.contains("mediafire.com") && !host.startsWith("download") -> openMediafire(url)
            else -> openDirect(url)
        }
    }

    private fun request(url: String): Response =
        client.newCall(
            Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build(),
        ).execute()

    private fun openDirect(url: String): Response {
        val response = request(url)
        return response.ensureOk()
    }

    // ------------------------------------------------------------------ Google Drive

    private fun openGoogleDrive(url: String): Response {
        val id =
            Regex("/d/([A-Za-z0-9_-]{10,})").find(url)?.groupValues?.get(1)
                ?: Regex("[?&]id=([A-Za-z0-9_-]{10,})").find(url)?.groupValues?.get(1)
                ?: throw LinkException("Link Google Drive ini tidak dikenali. Pakai link \"Bagikan\" dari file atau folder-nya: $url")

        val first = request("https://drive.usercontent.google.com/download?id=$id&export=download&confirm=t")
        if (!first.isHtml()) return first.ensureOk()

        // Big files: Google shows a "can't scan for viruses" page with a form that leads to the file.
        val html = first.use { it.body?.string().orEmpty() }
        val form =
            Regex("<form[^>]*id=\"download-form\"[^>]*action=\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(html)
                ?.groupValues?.get(1)
        if (form == null) {
            if (html.contains("ServiceLogin", ignoreCase = true) || html.contains("accounts.google.com")) {
                throw LinkException("File Google Drive ini privat. Bagikan sebagai \"Siapa saja yang memiliki link\".")
            }
            throw LinkException("Halaman Google Drive tidak dikenali.")
        }
        val params =
            Regex("<input[^>]*type=\"hidden\"[^>]*name=\"([^\"]+)\"[^>]*value=\"([^\"]*)\"", RegexOption.IGNORE_CASE)
                .findAll(html)
                .joinToString("&") { "${it.groupValues[1]}=${it.groupValues[2]}" }
        val action = form.replace("&amp;", "&").let { if (it.startsWith("/")) "https://drive.usercontent.google.com$it" else it }
        val target = action + (if (action.contains('?')) "&" else "?") + params
        val second = request(target)
        if (second.isHtml()) {
            second.close()
            throw RetryLater("Google Drive tidak memberikan file (bisa kena batas unduhan).")
        }
        return second.ensureOk()
    }

    // ------------------------------------------------------------------ Google Drive folders

    data class DriveFile(
        val id: String,
        val name: String,
        /** Sub-folders inside the shared folder, e.g. "Disc 2", or "" for the top level. */
        val relativeDir: String,
    )

    data class DriveFolder(val name: String, val files: List<DriveFile>)

    /** Lists every file of a public Drive folder, going into sub-folders (a few levels deep). */
    fun listDriveFolder(folderId: String): DriveFolder {
        val top = readFolderPage(folderId)
        val files = mutableListOf<DriveFile>()
        fun walk(
            page: FolderPage,
            dir: String,
            depth: Int,
        ) {
            page.files.forEach { (id, name) -> files += DriveFile(id, safeName(name), dir) }
            if (depth >= 4) return
            page.folders.forEach { (id, name) ->
                val sub = runCatching { readFolderPage(id) }.getOrNull() ?: return@forEach
                walk(sub, if (dir.isEmpty()) safeName(name) else "$dir/${safeName(name)}", depth + 1)
            }
        }
        walk(top, "", 0)
        return DriveFolder(safeName(top.title.ifBlank { folderId }), files)
    }

    private class FolderPage(
        val title: String,
        val files: List<Pair<String, String>>,
        val folders: List<Pair<String, String>>,
    )

    private fun readFolderPage(folderId: String): FolderPage {
        val html =
            request("https://drive.google.com/embeddedfolderview?id=$folderId").use { response ->
                if (response.code == 404) throw LinkException("Folder Google Drive tidak ditemukan.")
                response.body?.string().orEmpty()
            }
        val entry =
            Regex(
                "<div class=\"flip-entry\" id=\"entry-([A-Za-z0-9_-]+)\"[\\s\\S]*?<a href=\"([^\"]+)\"[\\s\\S]*?<div class=\"flip-entry-title\">([\\s\\S]*?)</div>",
            )
        val files = mutableListOf<Pair<String, String>>()
        val folders = mutableListOf<Pair<String, String>>()
        entry.findAll(html).forEach { m ->
            val id = m.groupValues[1]
            val name = unescape(m.groupValues[3]).trim()
            if (m.groupValues[2].contains("/folders/")) folders += id to name else files += id to name
        }
        if (files.isEmpty() && folders.isEmpty() &&
            (html.contains("ServiceLogin") || html.contains("accounts.google.com"))
        ) {
            throw LinkException("Folder Google Drive ini privat. Bagikan sebagai \"Siapa saja yang memiliki link\".")
        }
        val title = Regex("<title>([\\s\\S]*?)</title>").find(html)?.groupValues?.get(1)?.let { unescape(it).trim() }.orEmpty()
        return FolderPage(title.removeSuffix(" - Google Drive").trim(), files, folders)
    }

    private fun unescape(text: String): String =
        androidx.core.text.HtmlCompat.fromHtml(text, androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY).toString()

    /** Opens one Drive file by its id. */
    fun openDriveFile(id: String): Response = openGoogleDrive("https://drive.google.com/file/d/$id/view")

    // ------------------------------------------------------------------ Mediafire

    private fun openMediafire(url: String): Response {
        val html = request(url).use { it.body?.string().orEmpty() }
        // The page has the real file address in several places; take the first one that is a full https link.
        val candidates = mutableListOf<String>()
        Regex("href=\"((?:https?:)?//download[0-9]*\\.mediafire\\.com/[^\"]+)\"").findAll(html).forEach { candidates += it.groupValues[1] }
        Regex("data-scrambled-url=\"([^\"]+)\"").findAll(html).forEach { m ->
            runCatching { String(Base64.decode(m.groupValues[1], Base64.DEFAULT)).trim() }.getOrNull()?.let { candidates += it }
        }
        Regex("aria-label=\"Download file\"[^>]*href=\"([^\"]+)\"").findAll(html).forEach { candidates += it.groupValues[1] }
        Regex("id=\"downloadButton\"[^>]*href=\"([^\"]+)\"").findAll(html).forEach { candidates += it.groupValues[1] }
        Regex("href=\"([^\"]+)\"[^>]*id=\"downloadButton\"").findAll(html).forEach { candidates += it.groupValues[1] }
        Regex("(https?://download[0-9]*\\.mediafire\\.com/[^\"'\\s<>]+)").findAll(html).forEach { candidates += it.groupValues[1] }

        val clean =
            candidates
                .map { it.replace("&amp;", "&").trim() }
                .map { if (it.startsWith("//")) "https:$it" else it }
                .filter { it.startsWith("http://") || it.startsWith("https://") }
                .filterNot { it.contains("www.mediafire.com/file/") || it.contains("www.mediafire.com/?") }
                .distinct()

        // 1) Try every address found on the page, as if clicked from that page.
        for (candidate in clean) {
            val response =
                runCatching {
                    client.newCall(
                        Request.Builder()
                            .url(candidate)
                            .header("User-Agent", USER_AGENT)
                            .header("Referer", url)
                            .build(),
                    ).execute()
                }.getOrNull() ?: continue
            if (response.isSuccessful && !response.isHtml()) return response
            response.close()
        }

        // 2) Let the page run in an invisible browser and catch the real download.
        val ctx = context
        if (ctx != null) {
            val direct = kotlinx.coroutines.runBlocking { MediafireWebView.resolve(ctx, url) }
            if (direct != null) {
                val builder =
                    Request.Builder()
                        .url(direct.url)
                        .header("User-Agent", direct.userAgent)
                        .header("Referer", url)
                direct.cookies?.let { builder.header("Cookie", it) }
                val response = client.newCall(builder.build()).execute()
                if (response.isSuccessful && !response.isHtml()) return response
                response.close()
            }
        }

        when {
            html.contains("File Removed", true) || html.contains("has been removed", true) ->
                throw LinkException("File Mediafire ini sudah dihapus atau tidak tersedia.")
            html.contains("password", true) && html.contains("protected", true) ->
                throw LinkException("File Mediafire ini dikunci password.")
            else -> throw RetryLater("Mediafire tidak memberikan file. Dicoba lagi otomatis.")
        }
    }

    private fun Response.isHtml() = header("Content-Type").orEmpty().contains("text/html", ignoreCase = true)

    private fun Response.ensureOk(): Response {
        if (!isSuccessful) {
            close()
            if (code == 429 || code >= 500) throw RetryLater("Server sibuk (HTTP $code).")
            throw LinkException("Server menolak (HTTP $code).")
        }
        return this
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

        /** Id of a Google Drive folder link, or null when [link] is not one. */
        fun driveFolderId(link: String): String? {
            val url = link.trim()
            if (!url.contains("drive.google.com")) return null
            return Regex("/folders/([A-Za-z0-9_-]{10,})").find(url)?.groupValues?.get(1)
                ?: if (url.contains("embeddedfolderview") || url.contains("folderview")) {
                    Regex("[?&]id=([A-Za-z0-9_-]{10,})").find(url)?.groupValues?.get(1)
                } else {
                    null
                }
        }

        /** Old "drive.google.com/open?id=" links can be a file or a folder. */
        fun ambiguousDriveId(link: String): String? {
            val url = link.trim()
            if (!url.contains("drive.google.com/open")) return null
            return Regex("[?&]id=([A-Za-z0-9_-]{10,})").find(url)?.groupValues?.get(1)
        }

        fun safeName(name: String): String = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().trimEnd('.').ifEmpty { "download" }

        /** File name from Content-Disposition, else from the URL. */
        fun fileName(response: Response): String {
            val disposition = response.header("Content-Disposition").orEmpty()
            val star =
                Regex("filename\\*=(?:UTF-8'')?([^;]+)", RegexOption.IGNORE_CASE).find(disposition)?.groupValues?.get(1)
                    ?.let { java.net.URLDecoder.decode(it.trim('"'), "UTF-8") }
            val plain = Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(disposition)?.groupValues?.get(1)
            val fromUrl =
                response.request.url.pathSegments.lastOrNull { it.isNotBlank() }
                    ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
            val raw = star ?: plain ?: fromUrl ?: "download"
            return raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "download" }
        }
    }
}
