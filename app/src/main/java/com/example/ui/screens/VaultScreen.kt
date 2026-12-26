package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.network.UrlParser
import com.example.ui.components.DownloadCard
import com.example.viewmodel.DownloaderUiState
import com.example.viewmodel.VaultFilter

@Composable
fun VaultScreen(
  state: DownloaderUiState,
  onBackToDownloader: () -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onFilterSelected: (VaultFilter) -> Unit,
  onPlay: (DownloadEntity) -> Unit,
  onShare: (DownloadEntity) -> Unit,
  onCopyLink: (String) -> Unit,
  onRetry: (DownloadEntity) -> Unit,
  onCancel: (Long) -> Unit,
  onDelete: (DownloadEntity) -> Unit,
  modifier: Modifier = Modifier
) {
  BackHandler(onBack = onBackToDownloader)

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
      modifier = Modifier.fillMaxSize().widthIn(max = 680.dp)
    ) {
      // Search & Metrics Header
      Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        OutlinedTextField(
          value = state.searchQuery,
          onValueChange = onSearchQueryChanged,
          placeholder = { Text(stringResource(R.string.vault_search_placeholder)) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Outlined.Search,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
          },
          trailingIcon = {
            if (state.searchQuery.isNotEmpty()) {
              IconButton(
                onClick = { onSearchQueryChanged("") },
                modifier = Modifier.testTag("vault_search_clear")
              ) {
                Icon(
                  imageVector = Icons.Outlined.Close,
                  contentDescription = stringResource(R.string.action_clear),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = MaterialTheme.colorScheme.primary,
              unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
              focusedContainerColor = MaterialTheme.colorScheme.surface,
              unfocusedContainerColor = MaterialTheme.colorScheme.surface
            ),
          modifier = Modifier.fillMaxWidth().testTag("vault_search_input")
        )

        Spacer(Modifier.height(10.dp))

        val filters =
          listOf(
            VaultFilter.ALL to stringResource(R.string.filter_all),
            VaultFilter.SAVED to stringResource(R.string.filter_saved),
            VaultFilter.ACTIVE to stringResource(R.string.filter_active),
            VaultFilter.FAILED to stringResource(R.string.filter_failed)
          )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(filters) { (filter, label) ->
            FilterChip(
              selected = state.vaultFilter == filter,
              onClick = { onFilterSelected(filter) },
              label = { Text(label) },
              modifier = Modifier.testTag("vault_filter_${filter.name.lowercase()}")
            )
          }
        }

        if (state.completedDownloads.isNotEmpty()) {
          Spacer(Modifier.height(8.dp))
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = "${state.completedDownloads.size} videos saved locally",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              Text(
                text = UrlParser.formatBytes(state.totalSavedBytes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
              )
            }
          }
        }
      }

      Spacer(Modifier.height(10.dp))

      val items = state.filteredVaultItems
      if (items.isEmpty()) {
        VaultEmptyState(onGoDownload = onBackToDownloader)
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          items(items = items, key = { it.id }) { item ->
            DownloadCard(
              item = item,
              metrics = state.metrics[item.id],
              onPlay = { onPlay(item) },
              onShare = { onShare(item) },
              onCopyLink = { onCopyLink(item.sourceUrl) },
              onRetry = { onRetry(item) },
              onCancel = { onCancel(item.id) },
              onDelete = { onDelete(item) }
            )
          }
          item { Spacer(Modifier.height(16.dp)) }
        }
      }
    }
  }
}

@Composable
private fun VaultEmptyState(onGoDownload: () -> Unit) {
  val previewPainter =
    if (LocalInspectionMode.current) painterResource(R.drawable.img_empty_vault_1798259341322)
    else null

  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    AsyncImage(
      model = R.drawable.img_empty_vault_1798259341322,
      contentDescription = stringResource(R.string.cd_empty_vault),
      placeholder = previewPainter,
      error = previewPainter,
      contentScale = ContentScale.Crop,
      modifier =
        Modifier.fillMaxWidth(0.78f)
          .aspectRatio(4f / 3f)
          .clip(RoundedCornerShape(24.dp))
    )
    Spacer(Modifier.height(20.dp))
    Text(
      text = stringResource(R.string.vault_empty_title),
      style = MaterialTheme.typography.headlineSmall,
      color = MaterialTheme.colorScheme.onBackground,
      textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(6.dp))
    Text(
      text = stringResource(R.string.vault_empty_subtitle),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(20.dp))
    Button(
      onClick = onGoDownload,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.height(48.dp).testTag("empty_vault_cta")
    ) {
      Text(stringResource(R.string.vault_go_download))
    }
  }
}
