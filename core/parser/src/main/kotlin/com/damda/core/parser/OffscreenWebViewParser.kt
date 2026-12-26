package com.damda.core.parser

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import kotlin.coroutines.resume

data class RenderedPage(
    val finalUrl: String,
    val html: String,
)

interface WebViewHtmlFetcher {
    suspend fun fetchRenderedHtml(url: String, timeoutMs: Long = 14_000L): RenderedPage?
}

/**
 * 2nd-stage on-device parser fallback using an offscreen Android WebView.
 * Blocks images for speed/battery efficiency, polls briefly for SPA JS hydration
 * until a KRW price pattern appears in the rendered DOM, then returns the HTML
 * and destroys the WebView cleanly.
 */
class AndroidWebViewHtmlFetcher(
    private val context: Context,
) : WebViewHtmlFetcher {

    private val mainScope = MainScope()

    @SuppressLint("SetJavaScriptEnabled")
    override suspend fun fetchRenderedHtml(url: String, timeoutMs: Long): RenderedPage? {
        return withTimeoutOrNull(timeoutMs) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    val webView = WebView(context.applicationContext)
                    var finished = false
                    var pollJob: Job? = null

                    fun complete(result: RenderedPage?) {
                        if (!finished) {
                            finished = true
                            pollJob?.cancel()
                            runCatching {
                                webView.stopLoading()
                                webView.destroy()
                            }
                            if (cont.isActive) cont.resume(result)
                        }
                    }

                    cont.invokeOnCancellation {
                        mainScope.launch { complete(null) }
                    }

                    webView.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadsImagesAutomatically = false
                        blockNetworkImage = true
                        userAgentString =
                            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                    }

                    webView.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                            if (finished || view == null) return
                            val currentUrl = loadedUrl ?: url
                            Log.d("DamdaParser", "WebView onPageFinished: $currentUrl")
                            // Cancel any earlier redirect's poll job and start polling on the latest page
                            pollJob?.cancel()
                            pollJob = mainScope.launch {
                                repeat(10) { attempt ->
                                    delay(if (attempt == 0) 900L else 600L)
                                    if (finished) return@launch
                                    val snapshot = evaluateHtml(view)
                                    if (!snapshot.isNullOrBlank()) {
                                        val hasPriceHint = priceHintRegex.containsMatchIn(snapshot)
                                        Log.d("DamdaParser", "WebView poll #$attempt len=${snapshot.length} hasPrice=$hasPriceHint")
                                        if (hasPriceHint || attempt == 9) {
                                            complete(RenderedPage(finalUrl = currentUrl, html = snapshot))
                                            return@launch
                                        }
                                    }
                                }
                                complete(null)
                            }
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            if (request?.isForMainFrame == true) {
                                Log.w("DamdaParser", "WebView main frame error: ${error?.errorCode} ${error?.description}")
                                complete(null)
                            }
                        }
                    }

                    Log.d("DamdaParser", "WebView loading: $url")
                    webView.loadUrl(url)
                }
            }
        }
    }

    private suspend fun evaluateHtml(webView: WebView): String? =
        suspendCancellableCoroutine { cont ->
            webView.evaluateJavascript("document.documentElement.outerHTML") { rawJson ->
                if (cont.isActive) cont.resume(decodeJsString(rawJson))
            }
        }

    private fun decodeJsString(rawJson: String?): String? {
        if (rawJson.isNullOrBlank() || rawJson == "null") return null
        return runCatching {
            JSONTokener(rawJson).nextValue() as? String
        }.getOrNull()
    }

    companion object {
        private val priceHintRegex = Regex("""(?:\d{1,3}(?:,\d{3})+\s*원|(?:\$|US\$|€|£|¥)\s*\d+(?:,\d{3})*(?:\.\d{1,2})?)""")
    }
}
