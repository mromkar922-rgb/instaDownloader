package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "downloads")
data class DownloadEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String,
  val platform: String,
  val sourceUrl: String,
  val mediaUrl: String,
  val thumbnailPath: String? = null,
  val fileName: String,
  val localUri: String? = null,
  val mimeType: String = "video/mp4",
  val qualityLabel: String = "HD",
  val totalBytes: Long = -1L,
  val downloadedBytes: Long = 0L,
  val status: String = DownloadStatus.QUEUED.name,
  val errorMessage: String? = null,
  val durationMs: Long = 0L,
  val width: Int = 0,
  val height: Int = 0,
  val createdAt: Long = System.currentTimeMillis()
) {
  val statusEnum: DownloadStatus
    get() = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.FAILED)
}
