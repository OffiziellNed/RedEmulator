package com.swordfish.lemuroid.app.purplepad

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/**
 * PurplePad: shows a Mediafire page inside the app. When the site's own Download button is pressed,
 * the file is not saved by the browser: its address is handed to PurplePad's downloader, which saves
 * it into the PurplePad folder (with auto-extract and rescan). Several links are opened one by one.
 */
class MediafireBrowserActivity : ComponentActivity() {
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val links = intent.getStringArrayListExtra(EXTRA_LINKS).orEmpty()
        if (links.isEmpty()) {
            finish()
            return
        }

        setContent {
            var index by remember { mutableIntStateOf(0) }
            var loading by remember { mutableIntStateOf(0) }
            var address by remember { mutableStateOf(links[0]) }
            var captured by remember { mutableStateOf<String?>(null) }
            val page = links[index]

            // After a file was handed over, move on to the next page or close.
            LaunchedEffect(captured) {
                if (captured != null) {
                    delay(1500)
                    if (index < links.lastIndex) {
                        index++
                        captured = null
                    } else {
                        finish()
                    }
                }
            }

            Box(modifier = Modifier.fillMaxSize().background(Color(0xFF242424)).windowInsetsPadding(WindowInsets.safeDrawing)) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().background(Color(0xFF2E2C33)).padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { finish() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Tutup", tint = Color.White)
                        }
                        Row(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color(0xFF242424))
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = Color(0xFFB3ADBD), modifier = Modifier.size(14.dp))
                            Text(
                                address.removePrefix("https://").removePrefix("http://").removePrefix("www."),
                                color = Color(0xFFE4DAF1),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (links.size > 1) {
                            Text("${index + 1}/${links.size}", color = Color(0xFFBBA8D3), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 10.dp))
                        }
                    }
                    if (loading in 1..99) {
                        LinearProgressIndicator(
                            progress = { loading / 100f },
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = Color(0xFFBBA8D3),
                            trackColor = Color(0xFF3A3840),
                        )
                    }
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        factory = { context ->
                            WebView(context).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.setSupportMultipleWindows(false)
                                CookieManager.getInstance().setAcceptCookie(true)
                                webChromeClient =
                                    object : WebChromeClient() {
                                        override fun onProgressChanged(
                                            view: WebView,
                                            newProgress: Int,
                                        ) {
                                            loading = newProgress
                                        }
                                    }
                                webViewClient =
                                    object : WebViewClient() {
                                        // Stay on Mediafire: ads trying to open other sites are ignored.
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView,
                                            request: WebResourceRequest,
                                        ): Boolean {
                                            val host = request.url.host.orEmpty().lowercase()
                                            return !(host == "mediafire.com" || host.endsWith(".mediafire.com"))
                                        }

                                        override fun onPageStarted(
                                            view: WebView,
                                            url: String,
                                            favicon: android.graphics.Bitmap?,
                                        ) {
                                            address = url
                                        }
                                    }
                                setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                                    val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
                                    DownloadWork.enqueueDirect(
                                        context,
                                        url = url,
                                        name = name,
                                        userAgent = userAgent,
                                        cookies = CookieManager.getInstance().getCookie(url),
                                        referer = this.url ?: page,
                                    )
                                    captured = name
                                }
                                loadUrl(page)
                            }
                        },
                        update = { view -> if (view.tag != page) { view.tag = page; if (view.url != page) view.loadUrl(page) } },
                    )
                }

                // Hint card at the bottom.
                Column(
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(12.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF2E2C33))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF744CA0)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                        Column(modifier = Modifier.weight(1f)) {
                            val name = captured
                            Text(
                                if (name == null) "Tekan Download di halaman ini" else "Mulai diunduh: $name",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (name == null) {
                                    "File otomatis disimpan ke /PurplePad, bukan ke folder Download HP"
                                } else if (index < links.lastIndex) {
                                    "Membuka link Mediafire berikutnya…"
                                } else {
                                    "Progresnya ada di halaman Download"
                                },
                                color = Color(0xFFB3ADBD),
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_LINKS = "links"

        fun isMediafirePage(link: String): Boolean {
            val host = runCatching { Uri.parse(link).host.orEmpty().lowercase() }.getOrDefault("")
            return (host == "mediafire.com" || host.endsWith(".mediafire.com")) && !host.startsWith("download")
        }

        fun open(
            context: Context,
            links: List<String>,
        ) {
            context.startActivity(
                Intent(context, MediafireBrowserActivity::class.java)
                    .putStringArrayListExtra(EXTRA_LINKS, ArrayList(links))
                    .addFlags(if (context is android.app.Activity) 0 else Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
