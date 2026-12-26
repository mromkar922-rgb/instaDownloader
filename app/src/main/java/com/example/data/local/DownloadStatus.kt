package com.example.data.local

enum class DownloadStatus {
  QUEUED,
  DOWNLOADING,
  COMPLETED,
  FAILED,
  CANCELLED
}

enum class ThemeMode {
  SYSTEM,
  LIGHT,
  DARK
}

data class TransferMetrics(
  val downloadId: Long,
  val downloadedBytes: Long,
  val totalBytes: Long,
  val bytesPerSecond: Long,
  val etaSeconds: Long?
) {
  val progress: Float?
    get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
}
