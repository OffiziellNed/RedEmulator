package com.swordfish.lemuroid.app.purplepad

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/**
 * PurplePad: last resort for Mediafire. Loads the page in an invisible browser so its scripts run
 * exactly as in Chrome, presses the download button, and catches the real file address
 * (with the browser's cookies and user agent) instead of saving it.
 */
object MediafireWebView {
    data class Direct(val url: String, val userAgent: String, val cookies: String?)

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun resolve(
        context: Context,
        pageUrl: String,
    ): Direct? {
        val result = CompletableDeferred<Direct?>()
        val main = Handler(Looper.getMainLooper())
        var webView: WebView? = null

        main.post {
            runCatching {
                val view = WebView(context.applicationContext)
                webView = view
                CookieManager.getInstance().setAcceptCookie(true)
                view.settings.javaScriptEnabled = true
                view.settings.domStorageEnabled = true
                view.setDownloadListener { url, userAgent, _, _, _ ->
                    result.complete(Direct(url, userAgent, CookieManager.getInstance().getCookie(url)))
                }
                view.webViewClient =
                    object : WebViewClient() {
                        override fun onPageFinished(
                            view: WebView,
                            url: String,
                        ) {
                            // Give the page's scripts a moment, then press the download button.
                            view.postDelayed({
                                view.evaluateJavascript(
                                    """
                                    (function() {
                                      var b = document.getElementById('downloadButton')
                                        || document.querySelector('a[aria-label="Download file"]')
                                        || document.querySelector('a.input.popsok');
                                      if (!b) return '';
                                      var h = b.getAttribute('href') || '';
                                      if (h.indexOf('http') === 0) return h;
                                      b.click();
                                      return '';
                                    })();
                                    """.trimIndent(),
                                ) { value ->
                                    val href = value?.trim('"')?.replace("\\u0026", "&").orEmpty()
                                    if (href.startsWith("http") && href.contains("download", ignoreCase = true)) {
                                        result.complete(Direct(href, view.settings.userAgentString, CookieManager.getInstance().getCookie(href)))
                                    }
                                }
                            }, 1500)
                        }
                    }
                view.loadUrl(pageUrl)
            }.onFailure {
                Timber.e(it, "Mediafire WebView")
                result.complete(null)
            }
        }

        val direct = withTimeoutOrNull(30_000) { result.await() }
        main.post {
            runCatching {
                webView?.stopLoading()
                webView?.destroy()
            }
        }
        return direct
    }
}
