package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.network.MediaResolveResult
import com.example.data.network.ResolvedMedia
import com.example.data.network.UrlParser
import com.example.ui.components.DownloadCard
import com.example.ui.theme.HeroAmber
import com.example.ui.theme.HeroCoral
import com.example.viewmodel.DownloaderUiState

@Composable
fun DownloaderScreen(
  state: DownloaderUiState,
  onUrlChange: (String) -> Unit,
  onClearUrl: () -> Unit,
  onPasteClick: () -> Unit,
  onFetchClick: () -> Unit,
  onApplyClipboardSuggestion: () -> Unit,
  onDismissClipboardSuggestion: () -> Unit,
  onStartDownload: () -> Unit,
  onOpenWebMode: (String) -> Unit,
  onViewAllVault: () -> Unit,
  onPlay: (DownloadEntity) -> Unit,
  onShare: (DownloadEntity) -> Unit,
  onCopyLink: (String) -> Unit,
  onRetry: (DownloadEntity) -> Unit,
  onCancel: (Long) -> Unit,
  onDelete: (DownloadEntity) -> Unit,
  modifier: Modifier = Modifier
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // Hero Banner Card
      item(key = "hero_banner") {
        HeroBannerCard()
      }

      // Main URL Input Card
      item(key = "url_input_card") {
        UrlInputCard(
          urlInput = state.urlInput,
          isInspecting = state.isInspecting,
          inspectingStatusText = state.inspectingStatusText,
          errorMessage = state.inspectionError,
          onUrlChange = onUrlChange,
          onClearUrl = onClearUrl,
          onPasteClick = onPasteClick,
          onFetchClick = onFetchClick
        )
      }

      // Clipboard Suggestion Pill
      item(key = "clipboard_suggestion") {
        AnimatedVisibility(
          visible = state.clipboardSuggestion != null && state.urlInput.isBlank(),
          enter = fadeIn() + expandVertically(),
          exit = fadeOut() + shrinkVertically()
        ) {
          state.clipboardSuggestion?.let { clipUrl ->
            ClipboardSuggestionCard(
              url = clipUrl,
              onUseLink = onApplyClipboardSuggestion,
              onDismiss = onDismissClipboardSuggestion
            )
          }
        }
      }

      // Live Resolved Video Preview Card
      item(key = "resolved_preview") {
        AnimatedVisibility(
          visible = state.resolvedMedia != null,
          enter = fadeIn() + expandVertically(),
          exit = fadeOut() + shrinkVertically()
        ) {
          state.resolvedMedia?.let { media ->
            ResolvedMediaCard(
              media = media,
              onDownloadClick = onStartDownload
            )
          }
        }
      }

      // Web Mode Fallback Hint (when a page needs ReelVault web resolver)
      item(key = "web_mode_hint") {
        AnimatedVisibility(
          visible = state.webModeHint != null,
          enter = fadeIn() + expandVertically(),
          exit = fadeOut() + shrinkVertically()
        ) {
          state.webModeHint?.let { hint ->
            WebModeFallbackCard(
              hint = hint,
              onRetry = onFetchClick,
              onOpenWebMode = { onOpenWebMode(UrlParser.REELVAULT_WEB_URL) }
            )
          }
        }
      }

      // Active Downloads Section
      if (state.activeDownloads.isNotEmpty()) {
        item(key = "active_header") {
          Text(
            text = stringResource(R.string.section_active_downloads),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 4.dp)
          )
        }
        items(items = state.activeDownloads, key = { "active_${it.id}" }) { item ->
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
      }

      // Recent Saves Preview
      if (state.completedDownloads.isNotEmpty()) {
        item(key = "recent_header") {
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = stringResource(R.string.section_recent_saves),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(
              onClick = onViewAllVault,
              modifier = Modifier.testTag("view_all_vault_button")
            ) {
              Text(stringResource(R.string.action_view_all))
            }
          }
        }
        items(items = state.completedDownloads.take(3), key = { "recent_${it.id}" }) { item ->
          DownloadCard(
            item = item,
            metrics = null,
            onPlay = { onPlay(item) },
            onShare = { onShare(item) },
            onCopyLink = { onCopyLink(item.sourceUrl) },
            onRetry = { onRetry(item) },
            onCancel = { onCancel(item.id) },
            onDelete = { onDelete(item) }
          )
        }
      } else if (state.activeDownloads.isEmpty()) {
        // Minimal 3-step guide shown when clean first launch
        item(key = "how_it_works") {
          HowItWorksSection(onOpenWebMode = { onOpenWebMode(UrlParser.REELVAULT_WEB_URL) })
        }
      }

      item(key = "bottom_spacer") { Spacer(Modifier.height(16.dp)) }
    }
  }
}

@Composable
private fun HeroBannerCard() {
  val surfaceColor = MaterialTheme.colorScheme.surface
  val borderColor = MaterialTheme.colorScheme.outlineVariant
  val primaryColor = MaterialTheme.colorScheme.primary
  val secondaryColor = MaterialTheme.colorScheme.secondary

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = surfaceColor,
    border = BorderStroke(1.dp, borderColor),
    modifier = Modifier.fillMaxWidth().height(148.dp)
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      // Soft ambient coral-amber glow & minimal concentric rings matching app theme
      Canvas(modifier = Modifier.fillMaxSize()) {
        val glowCenter = Offset(size.width * 0.9f, size.height * 0.25f)
        drawRect(
          brush =
            Brush.radialGradient(
              colors = listOf(primaryColor.copy(alpha = 0.16f), Color.Transparent),
              center = glowCenter,
              radius = size.width * 0.58f
            )
        )
        drawRect(
          brush =
            Brush.radialGradient(
              colors = listOf(secondaryColor.copy(alpha = 0.10f), Color.Transparent),
              center = Offset(size.width * 0.78f, size.height * 0.92f),
              radius = size.width * 0.45f
            )
        )
        val ringCenter = Offset(size.width - 56.dp.toPx(), size.height * 0.5f)
        drawCircle(
          color = primaryColor.copy(alpha = 0.10f),
          radius = 52.dp.toPx(),
          center = ringCenter,
          style = Stroke(width = 1.dp.toPx())
        )
        drawCircle(
          color = secondaryColor.copy(alpha = 0.08f),
          radius = 78.dp.toPx(),
          center = ringCenter,
          style = Stroke(width = 1.dp.toPx())
        )
      }

      Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.Center
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
          ) {
            Text(
              text = stringResource(R.string.hero_badge),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
          }
          Spacer(Modifier.height(10.dp))
          Text(
            text = stringResource(R.string.hero_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = stringResource(R.string.hero_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2
          )
        }

        Spacer(Modifier.width(12.dp))

        // Clean matching emblem mirroring the app icon
        Box(
          modifier =
            Modifier.size(56.dp)
              .clip(RoundedCornerShape(16.dp))
              .background(Brush.linearGradient(listOf(HeroCoral, HeroAmber))),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Rounded.ArrowDownward,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(26.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun UrlInputCard(
  urlInput: String,
  isInspecting: Boolean,
  inspectingStatusText: String,
  errorMessage: String?,
  onUrlChange: (String) -> Unit,
  onClearUrl: () -> Unit,
  onPasteClick: () -> Unit,
  onFetchClick: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      OutlinedTextField(
        value = urlInput,
        onValueChange = onUrlChange,
        placeholder = {
          Text(
            text = stringResource(R.string.url_input_placeholder),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
          )
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Outlined.Link,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
          )
        },
        trailingIcon = {
          if (urlInput.isNotEmpty()) {
            IconButton(
              onClick = onClearUrl,
              modifier = Modifier.testTag("url_clear_button")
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
        keyboardOptions =
          KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onFetchClick() }),
        shape = RoundedCornerShape(14.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
          ),
        modifier = Modifier.fillMaxWidth().testTag("url_input_field")
      )

      if (!errorMessage.isNullOrBlank()) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(16.dp)
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
          )
        }
      }

      Spacer(Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        OutlinedButton(
          onClick = onPasteClick,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.height(48.dp).testTag("paste_url_button")
        ) {
          Icon(
            imageVector = Icons.Outlined.ContentPaste,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
          Spacer(Modifier.width(6.dp))
          Text(stringResource(R.string.action_paste))
        }

        Button(
          onClick = onFetchClick,
          enabled = !isInspecting,
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary
            ),
          modifier = Modifier.weight(1f).height(48.dp).testTag("fetch_video_button")
        ) {
          if (isInspecting) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.dp
            )
            Spacer(Modifier.width(8.dp))
            Text(inspectingStatusText, maxLines = 1)
          } else {
            Icon(
              imageVector = Icons.Outlined.Download,
              contentDescription = null,
              modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_fetch))
          }
        }
      }
    }
  }
}

@Composable
private fun ClipboardSuggestionCard(
  url: String,
  onUseLink: () -> Unit,
  onDismiss: () -> Unit
) {
  Surface(
    onClick = onUseLink,
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
    modifier = Modifier.fillMaxWidth().testTag("clipboard_suggestion_card")
  ) {
    Row(
      modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Icon(
        imageVector = Icons.Rounded.AutoAwesome,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp)
      )
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${stringResource(R.string.clipboard_chip_label)} · ${UrlParser.detectPlatform(url)}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Text(
          text = url,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      IconButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("dismiss_clipboard_button")
      ) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = stringResource(R.string.action_close),
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(18.dp)
        )
      }
    }
  }
}

@Composable
private fun ResolvedMediaCard(
  media: ResolvedMedia,
  onDownloadClick: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth().testTag("resolved_media_card")
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier =
            Modifier.size(width = 72.dp, height = 84.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.colorScheme.surfaceContainerHigh),
          contentAlignment = Alignment.Center
        ) {
          if (!media.thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
              model = media.thumbnailUrl,
              contentDescription = stringResource(R.string.cd_video_thumbnail),
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.Movie,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(28.dp)
            )
          }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.primaryContainer
            ) {
              Text(
                text = media.platform,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
              Text(
                text = media.qualityLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
          }
          Spacer(Modifier.height(6.dp))
          Text(
            text = media.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = "${media.mimeType.substringAfter('/').uppercase()} · ${UrlParser.formatBytes(media.contentLength)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      Spacer(Modifier.height(14.dp))

      Button(
        onClick = onDownloadClick,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("confirm_download_button")
      ) {
        Icon(
          imageVector = Icons.Outlined.Download,
          contentDescription = null,
          modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.action_download_video))
      }
    }
  }
}

@Composable
private fun WebModeFallbackCard(
  hint: MediaResolveResult.RequiresWebMode,
  onRetry: () -> Unit,
  onOpenWebMode: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth().testTag("web_mode_fallback_card")
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Outlined.ErrorOutline,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
          text = "Couldn't grab direct video",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface
        )
      }
      Spacer(Modifier.height(6.dp))
      Text(
        text = hint.reason,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Button(
          onClick = onRetry,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).height(48.dp).testTag("fallback_retry_button")
        ) {
          Text(stringResource(R.string.action_retry))
        }
        OutlinedButton(
          onClick = onOpenWebMode,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).height(48.dp).testTag("open_web_mode_cta")
        ) {
          Text("ReelVault Web", maxLines = 1)
          Spacer(Modifier.width(4.dp))
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun HowItWorksSection(onOpenWebMode: () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      text = stringResource(R.string.section_how_it_works),
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(top = 6.dp)
    )

    val steps =
      listOf(
        Triple("01", stringResource(R.string.step_one_title), stringResource(R.string.step_one_desc)),
        Triple("02", stringResource(R.string.step_two_title), stringResource(R.string.step_two_desc)),
        Triple("03", stringResource(R.string.step_three_title), stringResource(R.string.step_three_desc))
      )

    steps.forEach { (num, title, desc) ->
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = num,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
          )
          Spacer(Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = desc,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    }

    OutlinedButton(
      onClick = onOpenWebMode,
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_reelvault_web_button")
    ) {
      Icon(
        imageVector = Icons.Outlined.Public,
        contentDescription = null,
        modifier = Modifier.size(18.dp)
      )
      Spacer(Modifier.width(8.dp))
      Text("Launch ReelVault Web App")
    }
  }
}
