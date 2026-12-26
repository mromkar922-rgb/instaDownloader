package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.TransferMetrics
import com.example.data.network.UrlParser
import java.io.File

@Composable
fun DownloadCard(
  item: DownloadEntity,
  metrics: TransferMetrics?,
  onPlay: () -> Unit,
  onShare: () -> Unit,
  onCopyLink: () -> Unit,
  onRetry: () -> Unit,
  onCancel: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier
) {
  val status = item.statusEnum
  val isCompleted = status == DownloadStatus.COMPLETED
  val isActive = status == DownloadStatus.DOWNLOADING || status == DownloadStatus.QUEUED
  val isFailed = status == DownloadStatus.FAILED || status == DownloadStatus.CANCELLED

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .then(if (isCompleted) Modifier.clickable(onClick = onPlay) else Modifier)
        .testTag("download_card_${item.id}")
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        // Thumbnail box
        Box(
          modifier =
            Modifier.size(width = 76.dp, height = 88.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.colorScheme.surfaceContainerHigh),
          contentAlignment = Alignment.Center
        ) {
          val thumbFile = item.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
          if (thumbFile != null) {
            AsyncImage(
              model = thumbFile,
              contentDescription = stringResource(R.string.cd_video_thumbnail),
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.Movie,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
              modifier = Modifier.size(28.dp)
            )
          }

          if (isCompleted) {
            Box(
              modifier =
                Modifier.size(30.dp)
                  .clip(CircleShape)
                  .background(Color.Black.copy(alpha = 0.55f)),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
              )
            }
          }

          val duration = UrlParser.formatDuration(item.durationMs)
          if (duration.isNotEmpty()) {
            Box(
              modifier =
                Modifier.align(Alignment.BottomEnd)
                  .padding(4.dp)
                  .clip(RoundedCornerShape(6.dp))
                  .background(Color.Black.copy(alpha = 0.72f))
                  .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
              Text(
                text = duration,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
              )
            }
          }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
              Text(
                text = item.platform,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
            if (isCompleted && item.qualityLabel.isNotBlank()) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer
              ) {
                Text(
                  text = item.qualityLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }
          }

          Spacer(Modifier.height(6.dp))

          Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )

          Spacer(Modifier.height(4.dp))

          when {
            isActive -> {
              val dlBytes = metrics?.downloadedBytes ?: item.downloadedBytes
              val totalBytes = metrics?.totalBytes ?: item.totalBytes
              val speed = UrlParser.formatSpeed(metrics?.bytesPerSecond ?: 0L)
              val eta = UrlParser.formatEta(metrics?.etaSeconds)
              val sizeText =
                if (totalBytes > 0L) {
                  "${UrlParser.formatBytes(dlBytes)} / ${UrlParser.formatBytes(totalBytes)}"
                } else {
                  UrlParser.formatBytes(dlBytes)
                }
              val detail = listOfNotNull(sizeText, speed.ifBlank { null }, eta.ifBlank { null }).joinToString(" · ")
              Text(
                text = if (status == DownloadStatus.QUEUED) "Preparing…" else detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            isCompleted -> {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Rounded.CheckCircle,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.tertiary,
                  modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                  text = "Saved · ${UrlParser.formatBytes(item.downloadedBytes)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
            isFailed -> {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Outlined.ErrorOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                  text = item.errorMessage ?: "Download failed",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.error,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
          }
        }
      }

      // Live progress bar for active downloads
      if (isActive) {
        Spacer(Modifier.height(10.dp))
        val targetProgress = metrics?.progress
        if (targetProgress != null) {
          val animated by animateFloatAsState(targetValue = targetProgress, label = "dl_progress")
          LinearProgressIndicator(
            progress = { animated },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            strokeCap = StrokeCap.Round
          )
        } else {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            strokeCap = StrokeCap.Round
          )
        }
      }

      // Clean action bar
      Spacer(Modifier.height(4.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (isActive) {
          IconButton(
            onClick = onCancel,
            modifier = Modifier.testTag("cancel_download_${item.id}")
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(R.string.action_cancel),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp)
            )
          }
        } else {
          IconButton(
            onClick = onCopyLink,
            modifier = Modifier.testTag("copy_link_${item.id}")
          ) {
            Icon(
              imageVector = Icons.Outlined.ContentCopy,
              contentDescription = stringResource(R.string.action_copy_link),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(19.dp)
            )
          }
          if (isFailed) {
            IconButton(
              onClick = onRetry,
              modifier = Modifier.testTag("retry_download_${item.id}")
            ) {
              Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = stringResource(R.string.action_retry),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
              )
            }
          }
          if (isCompleted) {
            IconButton(
              onClick = onShare,
              modifier = Modifier.testTag("share_video_${item.id}")
            ) {
              Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = stringResource(R.string.action_share),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
              )
            }
            IconButton(
              onClick = onPlay,
              modifier = Modifier.testTag("play_video_${item.id}")
            ) {
              Icon(
                imageVector = Icons.Outlined.PlayArrow,
                contentDescription = stringResource(R.string.action_play),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
              )
            }
          }
          IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("delete_video_${item.id}")
          ) {
            Icon(
              imageVector = Icons.Outlined.DeleteOutline,
              contentDescription = stringResource(R.string.action_delete),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp)
            )
          }
        }
      }
    }
  }
}
