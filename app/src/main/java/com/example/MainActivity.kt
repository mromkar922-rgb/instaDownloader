package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.SettingsSheet
import com.example.ui.components.TopHeaderBar
import com.example.ui.components.VideoPlayerDialog
import com.example.ui.navigation.AppTab
import com.example.ui.screens.DownloaderScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.screens.WebModeScreen
import com.example.ui.theme.InstaDownloaderTheme
import com.example.viewmodel.DownloaderViewModel
import com.example.viewmodel.VaultFilter

class MainActivity : ComponentActivity() {
  private val viewModel: DownloaderViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    handleIncomingIntent(intent)

    setContent {
      val state by viewModel.uiState.collectAsStateWithLifecycle()
      InstaDownloaderTheme(themeMode = state.preferences.themeMode) {
        InstaDownloaderApp(viewModel = viewModel)
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIncomingIntent(intent)
  }

  private fun handleIncomingIntent(intent: Intent?) {
    if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
      val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
      viewModel.handleSharedText(sharedText)
    }
  }
}

@Composable
private fun InstaDownloaderApp(viewModel: DownloaderViewModel) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(Unit) {
    viewModel.messages.collect { message -> snackbarHostState.showSnackbar(message) }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.checkClipboardForUrl(context)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 600.dp
    val activeCount = state.activeDownloads.size

    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useNavRail) {
          NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets.navigationBars
          ) {
            AppTab.entries.forEach { tab ->
              val selected = state.currentTab == tab
              NavigationBarItem(
                selected = selected,
                onClick = { viewModel.selectTab(tab) },
                icon = {
                  val showBadge = tab == AppTab.VAULT && activeCount > 0
                  BadgedBox(
                    badge = {
                      if (showBadge) {
                        Badge { Text("$activeCount") }
                      }
                    }
                  ) {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = stringResource(tab.labelRes)
                    )
                  }
                },
                label = { Text(stringResource(tab.labelRes)) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                  ),
                modifier = Modifier.testTag(tab.testTag)
              )
            }
          }
        }
      }
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useNavRail) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.navigationBars)
          ) {
            AppTab.entries.forEach { tab ->
              val selected = state.currentTab == tab
              NavigationRailItem(
                selected = selected,
                onClick = { viewModel.selectTab(tab) },
                icon = {
                  BadgedBox(
                    badge = {
                      if (tab == AppTab.VAULT && activeCount > 0) {
                        Badge { Text("$activeCount") }
                      }
                    }
                  ) {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = stringResource(tab.labelRes)
                    )
                  }
                },
                label = { Text(stringResource(tab.labelRes)) },
                modifier = Modifier.testTag(tab.testTag)
              )
            }
          }
        }

        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
          TopHeaderBar(
            activeCount = activeCount,
            onActiveBadgeClick = {
              viewModel.onVaultFilterSelected(VaultFilter.ACTIVE)
              viewModel.selectTab(AppTab.VAULT)
            },
            onSettingsClick = { viewModel.setSettingsSheetVisible(true) }
          )

          Box(modifier = Modifier.weight(1f)) {
            when (state.currentTab) {
              AppTab.DOWNLOADER ->
                DownloaderScreen(
                  state = state,
                  onUrlChange = viewModel::onUrlInputChanged,
                  onClearUrl = viewModel::clearUrlInput,
                  onPasteClick = { viewModel.pasteFromClipboard(context) },
                  onFetchClick = viewModel::inspectCurrentUrl,
                  onApplyClipboardSuggestion = viewModel::applyClipboardSuggestion,
                  onDismissClipboardSuggestion = viewModel::dismissClipboardSuggestion,
                  onStartDownload = viewModel::startResolvedDownload,
                  onOpenWebMode = { url -> viewModel.openInWebMode(url) },
                  onViewAllVault = {
                    viewModel.onVaultFilterSelected(VaultFilter.ALL)
                    viewModel.selectTab(AppTab.VAULT)
                  },
                  onPlay = viewModel::openPlayer,
                  onShare = { item -> viewModel.shareVideo(context, item) },
                  onCopyLink = { url -> viewModel.copyLinkToClipboard(context, url) },
                  onRetry = viewModel::retryDownload,
                  onCancel = viewModel::cancelDownload,
                  onDelete = viewModel::requestDelete
                )

              AppTab.VAULT ->
                VaultScreen(
                  state = state,
                  onBackToDownloader = { viewModel.selectTab(AppTab.DOWNLOADER) },
                  onSearchQueryChanged = viewModel::onSearchQueryChanged,
                  onFilterSelected = viewModel::onVaultFilterSelected,
                  onPlay = viewModel::openPlayer,
                  onShare = { item -> viewModel.shareVideo(context, item) },
                  onCopyLink = { url -> viewModel.copyLinkToClipboard(context, url) },
                  onRetry = viewModel::retryDownload,
                  onCancel = viewModel::cancelDownload,
                  onDelete = viewModel::requestDelete
                )

              AppTab.WEB ->
                WebModeScreen(
                  targetUrl = state.webInitialUrl,
                  loadTrigger = state.webLoadTrigger,
                  onBackToDownloader = { viewModel.selectTab(AppTab.DOWNLOADER) },
                  onDownloadTriggered = viewModel::enqueueFromWebDownloadListener,
                  onOpenInExternalBrowser = { url -> viewModel.openInBrowser(context, url) }
                )
            }
          }
        }
      }
    }
  }

  if (state.showSettingsSheet) {
    SettingsSheet(
      preferences = state.preferences,
      onDismiss = { viewModel.setSettingsSheetVisible(false) },
      onThemeSelected = viewModel::setThemeMode,
      onWifiOnlyChanged = viewModel::setWifiOnly,
      onAutoPasteChanged = viewModel::setAutoPasteClipboard,
      onQualitySelected = viewModel::setDefaultQuality,
      onClearFailed = {
        viewModel.clearFailedItems()
        viewModel.setSettingsSheetVisible(false)
      },
      onClearHistory = {
        viewModel.clearAllHistory()
        viewModel.setSettingsSheetVisible(false)
      },
      onOpenWebApp = {
        viewModel.setSettingsSheetVisible(false)
        viewModel.openInWebMode()
      }
    )
  }

  state.playerItem?.let { item ->
    VideoPlayerDialog(
      item = item,
      onDismiss = viewModel::closePlayer,
      onShare = { viewModel.shareVideo(context, item) },
      onOpenExternal = { viewModel.openExternalPlayer(context, item) }
    )
  }

  state.pendingDeleteItem?.let { item ->
    AlertDialog(
      onDismissRequest = viewModel::dismissDeleteDialog,
      title = { Text(stringResource(R.string.delete_dialog_title)) },
      text = { Text(stringResource(R.string.delete_dialog_message)) },
      dismissButton = {
        TextButton(
          onClick = { viewModel.confirmDelete(item, deleteFileFromDevice = false) },
          modifier = Modifier.testTag("confirm_delete_history_only")
        ) {
          Text(stringResource(R.string.delete_history_only))
        }
      },
      confirmButton = {
        TextButton(
          onClick = { viewModel.confirmDelete(item, deleteFileFromDevice = true) },
          modifier = Modifier.testTag("confirm_delete_with_file")
        ) {
          Text(
            text = stringResource(R.string.delete_with_file),
            color = MaterialTheme.colorScheme.error
          )
        }
      }
    )
  }
}
