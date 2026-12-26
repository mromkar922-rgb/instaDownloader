package com.example.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.URLUtil
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadRepository
import com.example.data.local.DownloadStatus
import com.example.data.local.PreferencesRepository
import com.example.data.local.ThemeMode
import com.example.data.local.TransferMetrics
import com.example.data.local.UserPreferences
import com.example.data.network.MediaMetadataExtractor
import com.example.data.network.MediaResolveResult
import com.example.data.network.ResolvedMedia
import com.example.data.network.UrlParser
import com.example.data.network.VideoDownloadEngine
import com.example.data.network.WebViewStreamResolver
import com.example.ui.navigation.AppTab
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VaultFilter {
  ALL,
  SAVED,
  ACTIVE,
  FAILED
}

data class DownloaderUiState(
  val currentTab: AppTab = AppTab.DOWNLOADER,
  val urlInput: String = "",
  val clipboardSuggestion: String? = null,
  val isInspecting: Boolean = false,
  val inspectingStatusText: String = "Checking…",
  val resolvedMedia: ResolvedMedia? = null,
  val inspectionError: String? = null,
  val webModeHint: MediaResolveResult.RequiresWebMode? = null,
  val searchQuery: String = "",
  val vaultFilter: VaultFilter = VaultFilter.ALL,
  val webInitialUrl: String = UrlParser.REELVAULT_WEB_URL,
  val webLoadTrigger: Int = 0,
  val showSettingsSheet: Boolean = false,
  val playerItem: DownloadEntity? = null,
  val pendingDeleteItem: DownloadEntity? = null,
  val downloads: List<DownloadEntity> = emptyList(),
  val metrics: Map<Long, TransferMetrics> = emptyMap(),
  val preferences: UserPreferences = UserPreferences()
) {
  val activeDownloads: List<DownloadEntity>
    get() =
      downloads.filter {
        it.statusEnum == DownloadStatus.DOWNLOADING || it.statusEnum == DownloadStatus.QUEUED
      }

  val completedDownloads: List<DownloadEntity>
    get() = downloads.filter { it.statusEnum == DownloadStatus.COMPLETED }

  val filteredVaultItems: List<DownloadEntity>
    get() {
      val byStatus =
        when (vaultFilter) {
          VaultFilter.ALL -> downloads
          VaultFilter.SAVED -> downloads.filter { it.statusEnum == DownloadStatus.COMPLETED }
          VaultFilter.ACTIVE ->
            downloads.filter {
              it.statusEnum == DownloadStatus.DOWNLOADING || it.statusEnum == DownloadStatus.QUEUED
            }
          VaultFilter.FAILED ->
            downloads.filter {
              it.statusEnum == DownloadStatus.FAILED || it.statusEnum == DownloadStatus.CANCELLED
            }
        }
      val q = searchQuery.trim()
      if (q.isEmpty()) return byStatus
      return byStatus.filter {
        it.title.contains(q, ignoreCase = true) ||
          it.platform.contains(q, ignoreCase = true) ||
          it.fileName.contains(q, ignoreCase = true)
      }
    }

  val totalSavedBytes: Long
    get() = completedDownloads.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
}

private data class LocalFormState(
  val currentTab: AppTab = AppTab.DOWNLOADER,
  val urlInput: String = "",
  val clipboardSuggestion: String? = null,
  val isInspecting: Boolean = false,
  val inspectingStatusText: String = "Checking…",
  val resolvedMedia: ResolvedMedia? = null,
  val inspectionError: String? = null,
  val webModeHint: MediaResolveResult.RequiresWebMode? = null,
  val searchQuery: String = "",
  val vaultFilter: VaultFilter = VaultFilter.ALL,
  val webInitialUrl: String = UrlParser.REELVAULT_WEB_URL,
  val webLoadTrigger: Int = 0,
  val showSettingsSheet: Boolean = false,
  val playerItem: DownloadEntity? = null,
  val pendingDeleteItem: DownloadEntity? = null
)

class DownloaderViewModel(application: Application) : AndroidViewModel(application) {
  private val db = AppDatabase.getInstance(application)
  private val repository = DownloadRepository(db.downloadDao())
  private val preferencesRepo = PreferencesRepository(application)
  private val extractor = MediaMetadataExtractor()
  private val engine = VideoDownloadEngine(application, repository)

  private val formState = MutableStateFlow(LocalFormState())

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  val uiState: StateFlow<DownloaderUiState> =
    combine(
        formState,
        repository.allDownloads,
        engine.metrics,
        preferencesRepo.preferences
      ) { form, downloads, metrics, prefs ->
        DownloaderUiState(
          currentTab = form.currentTab,
          urlInput = form.urlInput,
          clipboardSuggestion = form.clipboardSuggestion,
          isInspecting = form.isInspecting,
          inspectingStatusText = form.inspectingStatusText,
          resolvedMedia = form.resolvedMedia,
          inspectionError = form.inspectionError,
          webModeHint = form.webModeHint,
          searchQuery = form.searchQuery,
          vaultFilter = form.vaultFilter,
          webInitialUrl = form.webInitialUrl,
          webLoadTrigger = form.webLoadTrigger,
          showSettingsSheet = form.showSettingsSheet,
          playerItem = form.playerItem,
          pendingDeleteItem = form.pendingDeleteItem,
          downloads = downloads,
          metrics = metrics,
          preferences = prefs
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DownloaderUiState()
      )

  fun selectTab(tab: AppTab) {
    formState.update { it.copy(currentTab = tab) }
  }

  fun onUrlInputChanged(newValue: String) {
    formState.update {
      it.copy(
        urlInput = newValue,
        inspectionError = null,
        webModeHint = null,
        resolvedMedia = if (newValue.isBlank()) null else it.resolvedMedia
      )
    }
  }

  fun clearUrlInput() {
    formState.update {
      it.copy(
        urlInput = "",
        resolvedMedia = null,
        inspectionError = null,
        webModeHint = null
      )
    }
  }

  fun checkClipboardForUrl(context: Context) {
    if (!uiState.value.preferences.autoPasteClipboard) {
      formState.update { it.copy(clipboardSuggestion = null) }
      return
    }
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    val clipText =
      runCatching { cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() }.getOrNull()
    val url = UrlParser.normalizeAndValidate(clipText.orEmpty())
    if (url != null && url != formState.value.urlInput) {
      formState.update { it.copy(clipboardSuggestion = url) }
    } else {
      formState.update { it.copy(clipboardSuggestion = null) }
    }
  }

  fun pasteFromClipboard(context: Context) {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    val clipText =
      runCatching { cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() }.getOrNull()
    val url = UrlParser.normalizeAndValidate(clipText.orEmpty())
    if (url == null) {
      emitMessage("No valid video link found on clipboard.")
      return
    }
    formState.update {
      it.copy(
        urlInput = url,
        clipboardSuggestion = null,
        inspectionError = null,
        webModeHint = null
      )
    }
    inspectCurrentUrl()
  }

  fun applyClipboardSuggestion() {
    val suggested = formState.value.clipboardSuggestion ?: return
    formState.update {
      it.copy(
        urlInput = suggested,
        clipboardSuggestion = null,
        inspectionError = null,
        webModeHint = null
      )
    }
    inspectCurrentUrl()
  }

  fun dismissClipboardSuggestion() {
    formState.update { it.copy(clipboardSuggestion = null) }
  }

  fun handleSharedText(sharedText: String?) {
    val extracted = UrlParser.normalizeAndValidate(sharedText.orEmpty()) ?: return
    formState.update {
      it.copy(
        currentTab = AppTab.DOWNLOADER,
        urlInput = extracted,
        clipboardSuggestion = null,
        inspectionError = null,
        webModeHint = null
      )
    }
    inspectCurrentUrl()
  }

  fun inspectCurrentUrl() {
    val raw = formState.value.urlInput.trim()
    if (raw.isEmpty()) {
      formState.update { it.copy(inspectionError = "Paste a video or reel link first.") }
      return
    }

    val preferredQuality = uiState.value.preferences.defaultQuality
    viewModelScope.launch {
      formState.update {
        it.copy(
          isInspecting = true,
          inspectingStatusText = "Checking link…",
          inspectionError = null,
          webModeHint = null,
          resolvedMedia = null
        )
      }
      when (val result = extractor.inspect(raw, preferredQuality)) {
        is MediaResolveResult.Success -> {
          formState.update {
            it.copy(isInspecting = false, resolvedMedia = result.media, inspectionError = null)
          }
        }
        is MediaResolveResult.RequiresWebMode -> {
          // Automatically try resolving JS-rendered streams (e.g. Instagram embeds) before giving up.
          formState.update { it.copy(inspectingStatusText = "Extracting video…") }
          val resolvedViaWeb =
            WebViewStreamResolver.resolve(
              context = getApplication(),
              sourceUrl = result.sourceUrl,
              preferredQuality = preferredQuality
            )
          if (resolvedViaWeb != null) {
            val probedSize =
              kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                extractor.probeContentLength(
                  resolvedViaWeb.mediaUrl,
                  UrlParser.refererForMediaUrl(resolvedViaWeb.mediaUrl, result.sourceUrl)
                )
              }
            formState.update {
              it.copy(
                isInspecting = false,
                resolvedMedia = resolvedViaWeb.copy(contentLength = probedSize),
                webModeHint = null,
                inspectionError = null
              )
            }
          } else {
            formState.update {
              it.copy(isInspecting = false, webModeHint = result, inspectionError = null)
            }
          }
        }
        is MediaResolveResult.Error -> {
          formState.update {
            it.copy(isInspecting = false, inspectionError = result.message)
          }
        }
      }
    }
  }

  fun startResolvedDownload() {
    val media = formState.value.resolvedMedia ?: return
    val wifiOnly = uiState.value.preferences.wifiOnly
    viewModelScope.launch {
      val result = engine.enqueue(media, wifiOnly)
      result
        .onSuccess {
          formState.update { it.copy(resolvedMedia = null, urlInput = "") }
          emitMessage("Downloading ${media.title}…")
        }
        .onFailure { err -> emitMessage(err.message ?: "Unable to start download.") }
    }
  }

  fun enqueueFromWebDownloadListener(
    url: String,
    contentDisposition: String?,
    mimeType: String?,
    contentLength: Long
  ) {
    if (!UrlParser.isSafeHttpsUrl(url)) {
      emitMessage("Blocked unsafe download URL. Only https:// files are supported.")
      return
    }
    val effectiveMime =
      mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" } ?: "video/mp4"
    val guessedName =
      URLUtil.guessFileName(url, contentDisposition, effectiveMime)
        .let { UrlParser.sanitizeFileName(it) }
    val title = guessedName.substringBeforeLast('.').replace('_', ' ').ifBlank { "ReelVault Video" }
    val media =
      ResolvedMedia(
        title = title.take(80),
        platform = UrlParser.detectPlatform(url),
        sourceUrl = UrlParser.REELVAULT_WEB_URL,
        mediaUrl = url,
        fileName = guessedName,
        mimeType = if (effectiveMime.startsWith("video/")) effectiveMime else "video/mp4",
        contentLength = contentLength,
        qualityLabel = uiState.value.preferences.defaultQuality
      )
    viewModelScope.launch {
      engine
        .enqueue(media, uiState.value.preferences.wifiOnly)
        .onSuccess {
          emitMessage("Saving to Vault: $title")
        }
        .onFailure { err -> emitMessage(err.message ?: "Download could not start.") }
    }
  }

  fun openInWebMode(url: String = UrlParser.REELVAULT_WEB_URL) {
    val safeUrl = if (UrlParser.isSafeHttpsUrl(url)) url else UrlParser.REELVAULT_WEB_URL
    formState.update {
      it.copy(
        currentTab = AppTab.WEB,
        webInitialUrl = safeUrl,
        webLoadTrigger = it.webLoadTrigger + 1
      )
    }
  }

  fun cancelDownload(id: Long) {
    engine.cancel(id)
    emitMessage("Download cancelled.")
  }

  fun retryDownload(item: DownloadEntity) {
    viewModelScope.launch {
      engine
        .retry(item, uiState.value.preferences.wifiOnly)
        .onSuccess { emitMessage("Retrying ${item.title}…") }
        .onFailure { err -> emitMessage(err.message ?: "Retry failed.") }
    }
  }

  fun onSearchQueryChanged(query: String) {
    formState.update { it.copy(searchQuery = query) }
  }

  fun onVaultFilterSelected(filter: VaultFilter) {
    formState.update { it.copy(vaultFilter = filter) }
  }

  fun openPlayer(item: DownloadEntity) {
    if (item.localUri.isNullOrBlank()) {
      emitMessage("Video file is not ready yet.")
      return
    }
    formState.update { it.copy(playerItem = item) }
  }

  fun closePlayer() {
    formState.update { it.copy(playerItem = null) }
  }

  fun requestDelete(item: DownloadEntity) {
    formState.update { it.copy(pendingDeleteItem = item) }
  }

  fun dismissDeleteDialog() {
    formState.update { it.copy(pendingDeleteItem = null) }
  }

  fun confirmDelete(item: DownloadEntity, deleteFileFromDevice: Boolean) {
    formState.update { it.copy(pendingDeleteItem = null) }
    viewModelScope.launch {
      engine.deleteItem(item, deleteFileFromDevice)
      emitMessage(if (deleteFileFromDevice) "Deleted from device." else "Removed from history.")
    }
  }

  fun copyLinkToClipboard(context: Context, url: String) {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Video link", url))
    emitMessage("Link copied.")
  }

  fun shareVideo(context: Context, item: DownloadEntity) {
    val uriStr = item.localUri ?: return
    val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = item.mimeType.ifBlank { "video/mp4" }
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, item.title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share video"))
      }
      .onFailure { emitMessage("No app available to share this video.") }
  }

  fun openExternalPlayer(context: Context, item: DownloadEntity) {
    val uriStr = item.localUri ?: return
    val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return
    val intent =
      Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, item.mimeType.ifBlank { "video/mp4" })
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    runCatching { context.startActivity(intent) }
      .onFailure { emitMessage("No external video player found.") }
  }

  fun openInBrowser(context: Context, url: String) {
    if (!UrlParser.isSafeHttpsUrl(url)) return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }
      .onFailure { emitMessage("No browser found.") }
  }

  fun setSettingsSheetVisible(visible: Boolean) {
    formState.update { it.copy(showSettingsSheet = visible) }
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { preferencesRepo.setThemeMode(mode) }
  }

  fun setWifiOnly(enabled: Boolean) {
    viewModelScope.launch { preferencesRepo.setWifiOnly(enabled) }
  }

  fun setAutoPasteClipboard(enabled: Boolean) {
    viewModelScope.launch { preferencesRepo.setAutoPasteClipboard(enabled) }
  }

  fun setDefaultQuality(quality: String) {
    viewModelScope.launch { preferencesRepo.setDefaultQuality(quality) }
  }

  fun clearFailedItems() {
    viewModelScope.launch {
      repository.deleteFailedAndCancelled()
      emitMessage("Cleared failed items.")
    }
  }

  fun clearAllHistory() {
    viewModelScope.launch {
      repository.deleteAll()
      emitMessage("History cleared.")
    }
  }

  private fun emitMessage(message: String) {
    _messages.tryEmit(message)
  }
}
