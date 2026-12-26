package com.example.data.network

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Resolves JS-rendered public video streams (such as Instagram Reels embeds or social pages)
 * by inspecting network requests and <video> tags inside a temporary, lifecycle-safe WebView.
 */
object WebViewStreamResolver {
  private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

  suspend fun resolve(
    context: Context,
    sourceUrl: String,
    preferredQuality: String,
    timeoutMs: Long = 12_000L
  ): ResolvedMedia? {
    val candidatePages = buildCandidatePages(sourceUrl)
    for (pageUrl in candidatePages) {
      val media = resolveSinglePage(context.applicationContext, sourceUrl, pageUrl, preferredQuality, timeoutMs)
      if (media != null) return media
    }
    return null
  }

  private fun buildCandidatePages(sourceUrl: String): List<String> {
    if (UrlParser.isInstagramUrl(sourceUrl)) {
      val code = UrlParser.extractInstagramShortcode(sourceUrl)
      if (code != null) {
        return listOf(
          "https://www.instagram.com/reel/$code/embed/",
          "https://www.instagram.com/p/$code/embed/captioned/"
        )
      }
    }
    return listOf(sourceUrl)
  }

  @SuppressLint("SetJavaScriptEnabled")
  private suspend fun resolveSinglePage(
    appContext: Context,
    sourceUrl: String,
    pageUrl: String,
    preferredQuality: String,
    timeoutMs: Long
  ): ResolvedMedia? =
    withContext(Dispatchers.Main.immediate) {
      withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
          val finished = AtomicBoolean(false)
          val handler = Handler(Looper.getMainLooper())
          var webView: WebView? = null
          var pollRunnable: Runnable? = null

          fun cleanup() {
            pollRunnable?.let { handler.removeCallbacks(it) }
            pollRunnable = null
            val wv = webView
            webView = null
            if (wv != null) {
              runCatching {
                wv.stopLoading()
                wv.webViewClient = WebViewClient()
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.removeAllViews()
                wv.destroy()
              }
            }
          }

          fun complete(result: ResolvedMedia?) {
            if (finished.compareAndSet(false, true)) {
              handler.post {
                cleanup()
                if (cont.isActive) cont.resume(result)
              }
            }
          }

          fun acceptCandidateVideo(rawUrl: String, titleHint: String?) {
            val cleaned = UrlParser.stripByteRangeParams(UrlParser.unescapeJsonUrl(rawUrl))
            if (!UrlParser.isProbableVideoStreamUrl(cleaned)) return
            val platform = UrlParser.detectPlatform(sourceUrl)
            val title =
              titleHint
                ?.replace(Regex("\\s+on Instagram.*$", RegexOption.IGNORE_CASE), "")
                ?.trim()
                ?.take(80)
                ?.ifBlank { null }
                ?: "$platform Video"
            complete(
              ResolvedMedia(
                title = title,
                platform = platform,
                sourceUrl = sourceUrl,
                mediaUrl = cleaned,
                fileName = UrlParser.sanitizeFileName(title, "mp4"),
                mimeType = "video/mp4",
                contentLength = -1L,
                qualityLabel = preferredQuality
              )
            )
          }

          cont.invokeOnCancellation {
            if (finished.compareAndSet(false, true)) {
              handler.post { cleanup() }
            }
          }

          try {
            val wv =
              WebView(appContext).apply {
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                  setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_WAIVED, true)
                }
                settings.apply {
                  javaScriptEnabled = true
                  domStorageEnabled = true
                  userAgentString = DESKTOP_UA
                  loadsImagesAutomatically = false
                  blockNetworkImage = true
                  mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                  allowFileAccess = false
                  allowContentAccess = false
                  mediaPlaybackRequiresUserGesture = false
                }
                CookieManager.getInstance().setAcceptCookie(true)
              }
            webView = wv

            val domPollScript =
              "(function(){var v=document.querySelector('video');var s=v?(v.currentSrc||v.src||(v.querySelector('source')?v.querySelector('source').src:'')):'';return JSON.stringify({src:s||'',title:document.title||''});})()"

            val runnable =
              object : Runnable {
                var attempts = 0

                override fun run() {
                  if (finished.get()) return
                  attempts += 1
                  val currentWv = webView ?: return
                  runCatching {
                    currentWv.evaluateJavascript(domPollScript) { rawJson ->
                      if (finished.get()) return@evaluateJavascript
                      if (!rawJson.isNullOrBlank() && rawJson != "null") {
                        val unquoted =
                          runCatching { org.json.JSONTokener(rawJson).nextValue().toString() }
                            .getOrNull()
                        if (!unquoted.isNullOrBlank()) {
                          runCatching {
                            val obj = org.json.JSONObject(unquoted)
                            val src = obj.optString("src")
                            val title = obj.optString("title")
                            if (src.startsWith("https://")) {
                              acceptCandidateVideo(src, title)
                            }
                          }
                        }
                      }
                    }
                  }
                  if (!finished.get() && attempts < 12) {
                    handler.postDelayed(this, 850L)
                  }
                }
              }
            pollRunnable = runnable

            wv.webViewClient =
              object : WebViewClient() {
                override fun shouldInterceptRequest(
                  view: WebView?,
                  request: WebResourceRequest?
                ): WebResourceResponse? {
                  val url = request?.url?.toString().orEmpty()
                  if (!finished.get() && UrlParser.isProbableVideoStreamUrl(url)) {
                    acceptCandidateVideo(url, null)
                  }
                  return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                  if (!finished.get()) {
                    handler.postDelayed(runnable, 500L)
                  }
                }

                override fun onRenderProcessGone(
                  view: WebView?,
                  detail: RenderProcessGoneDetail?
                ): Boolean {
                  complete(null)
                  return true
                }
              }

            wv.loadUrl(pageUrl)
          } catch (_: Throwable) {
            complete(null)
          }
        }
      }
    }
}
