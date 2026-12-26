package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.network.UrlParser

private fun destroyWebViewSafely(webView: WebView?) {
  if (webView == null) return
  runCatching {
    webView.stopLoading()
    webView.setDownloadListener(null)
    webView.webChromeClient = null
    webView.webViewClient = WebViewClient()
    (webView.parent as? ViewGroup)?.removeView(webView)
    webView.removeAllViews()
    webView.destroy()
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebModeScreen(
  targetUrl: String,
  loadTrigger: Int,
  onBackToDownloader: () -> Unit,
  onDownloadTriggered: (url: String, contentDisposition: String?, mimeType: String?, contentLength: Long) -> Unit,
  onOpenInExternalBrowser: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val lifecycleOwner = LocalLifecycleOwner.current
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var pageProgress by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(true) }
  var hasError by remember { mutableStateOf(false) }
  var rendererCrashed by remember { mutableStateOf(false) }
  var useSoftwareLayer by remember { mutableStateOf(false) }
  var webViewEpoch by remember { mutableIntStateOf(0) }
  var canGoBack by remember { mutableStateOf(false) }
  var canGoForward by remember { mutableStateOf(false) }
  var currentUrl by remember { mutableStateOf(targetUrl) }

  fun reloadOrRecreate(url: String) {
    hasError = false
    if (rendererCrashed || webViewRef == null) {
      rendererCrashed = false
      currentUrl = url
      isLoading = true
      webViewEpoch += 1
    } else {
      webViewRef?.loadUrl(url)
    }
  }

  BackHandler {
    val wv = webViewRef
    if (!rendererCrashed && wv != null && wv.canGoBack()) {
      wv.goBack()
    } else {
      onBackToDownloader()
    }
  }

  LaunchedEffect(loadTrigger) {
    if (loadTrigger > 0 && UrlParser.isSafeHttpsUrl(targetUrl)) {
      reloadOrRecreate(targetUrl)
    }
  }

  DisposableEffect(lifecycleOwner, webViewRef) {
    val observer = LifecycleEventObserver { _, event ->
      val wv = webViewRef ?: return@LifecycleEventObserver
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          runCatching {
            wv.onResume()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
              wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
          }
        }
        Lifecycle.Event.ON_PAUSE -> {
          runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
              wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_WAIVED, true)
            }
            wv.onPause()
          }
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  Column(modifier = modifier.fillMaxSize()) {
    // Minimal clean browser control strip
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
      shape = RoundedCornerShape(14.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        IconButton(
          onClick = { webViewRef?.goBack() },
          enabled = canGoBack && !rendererCrashed,
          modifier = Modifier.testTag("web_back_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.cd_navigate_back),
            modifier = Modifier.size(19.dp)
          )
        }
        IconButton(
          onClick = { webViewRef?.goForward() },
          enabled = canGoForward && !rendererCrashed,
          modifier = Modifier.testTag("web_forward_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
            contentDescription = stringResource(R.string.cd_navigate_forward),
            modifier = Modifier.size(19.dp)
          )
        }
        Text(
          text = runCatching { Uri.parse(currentUrl).host }.getOrNull() ?: "reelvault",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center,
          modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
        )
        IconButton(
          onClick = { reloadOrRecreate(UrlParser.REELVAULT_WEB_URL) },
          modifier = Modifier.testTag("web_home_button")
        ) {
          Icon(
            imageVector = Icons.Outlined.Home,
            contentDescription = stringResource(R.string.cd_home_page),
            modifier = Modifier.size(19.dp)
          )
        }
        IconButton(
          onClick = {
            if (rendererCrashed || webViewRef == null) {
              reloadOrRecreate(currentUrl)
            } else {
              hasError = false
              webViewRef?.reload()
            }
          },
          modifier = Modifier.testTag("web_reload_button")
        ) {
          Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = stringResource(R.string.cd_reload_page),
            modifier = Modifier.size(19.dp)
          )
        }
        IconButton(
          onClick = { onOpenInExternalBrowser(currentUrl) },
          modifier = Modifier.testTag("web_external_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
            contentDescription = stringResource(R.string.cd_open_in_browser),
            modifier = Modifier.size(18.dp)
          )
        }
      }
    }

    if (isLoading && !rendererCrashed && pageProgress in 1..99) {
      LinearProgressIndicator(
        progress = { pageProgress / 100f },
        modifier = Modifier.fillMaxWidth().height(2.5.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
      )
    }

    Box(modifier = Modifier.fillMaxSize().weight(1f)) {
      if (!rendererCrashed) {
        key(webViewEpoch) {
          AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
              val initialUrl = currentUrl
              WebView(ctx).apply {
                if (useSoftwareLayer) {
                  setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                  setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                }
                settings.apply {
                  javaScriptEnabled = true
                  domStorageEnabled = true
                  loadWithOverviewMode = true
                  useWideViewPort = true
                  cacheMode = WebSettings.LOAD_DEFAULT
                  mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                  allowFileAccess = false
                  allowContentAccess = false
                  setSupportMultipleWindows(false)
                  mediaPlaybackRequiresUserGesture = true
                }
                CookieManager.getInstance().setAcceptCookie(true)
                setDownloadListener { url, _, contentDisposition, mimeType, contentLength ->
                  onDownloadTriggered(url, contentDisposition, mimeType, contentLength)
                }
                webChromeClient =
                  object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                      pageProgress = newProgress
                      isLoading = newProgress < 100
                    }
                  }
                webViewClient =
                  object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                      view: WebView?,
                      request: WebResourceRequest?
                    ): Boolean {
                      val url = request?.url?.toString().orEmpty()
                      return !UrlParser.isSafeHttpsUrl(url)
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                      isLoading = true
                      hasError = false
                      if (!url.isNullOrBlank()) currentUrl = url
                      canGoBack = view?.canGoBack() ?: false
                      canGoForward = view?.canGoForward() ?: false
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                      isLoading = false
                      if (!url.isNullOrBlank()) currentUrl = url
                      canGoBack = view?.canGoBack() ?: false
                      canGoForward = view?.canGoForward() ?: false
                    }

                    override fun onReceivedError(
                      view: WebView?,
                      request: WebResourceRequest?,
                      error: WebResourceError?
                    ) {
                      if (request?.isForMainFrame == true) {
                        isLoading = false
                        hasError = true
                      }
                    }

                    override fun onRenderProcessGone(
                      view: WebView?,
                      detail: RenderProcessGoneDetail?
                    ): Boolean {
                      // Prevent the host app process from terminating on Chromium renderer crash.
                      destroyWebViewSafely(view)
                      webViewRef = null
                      isLoading = false
                      hasError = true
                      rendererCrashed = true
                      useSoftwareLayer = true
                      canGoBack = false
                      canGoForward = false
                      return true
                    }
                  }
                loadUrl(initialUrl)
                webViewRef = this
              }
            },
            onRelease = { view ->
              if (webViewRef === view) {
                webViewRef = null
              }
              destroyWebViewSafely(view)
            }
          )
        }
      }

      if (hasError || rendererCrashed) {
        Surface(
          color = MaterialTheme.colorScheme.background,
          modifier = Modifier.fillMaxSize()
        ) {
          Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
          ) {
            Icon(
              imageVector = Icons.Outlined.CloudOff,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(14.dp))
            Text(
              text = stringResource(R.string.web_error_title),
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onBackground,
              textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
              text = stringResource(R.string.web_error_subtitle),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Button(
                onClick = { reloadOrRecreate(currentUrl) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp).testTag("web_retry_button")
              ) {
                Icon(
                  imageVector = Icons.Outlined.Refresh,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_retry))
              }
              OutlinedButton(
                onClick = { onOpenInExternalBrowser(currentUrl) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp).testTag("web_open_browser_fallback")
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.cd_open_in_browser))
              }
            }
          }
        }
      }
    }
  }
}
