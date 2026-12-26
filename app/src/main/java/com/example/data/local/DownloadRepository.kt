package com.example.data.local

import kotlinx.coroutines.flow.Flow

class DownloadRepository(private val dao: DownloadDao) {
  val allDownloads: Flow<List<DownloadEntity>> = dao.observeAll()

  suspend fun getById(id: Long): DownloadEntity? = dao.getById(id)

  suspend fun insert(entity: DownloadEntity): Long = dao.insert(entity)

  suspend fun update(entity: DownloadEntity) = dao.update(entity)

  suspend fun updateProgress(
    id: Long,
    status: DownloadStatus,
    downloadedBytes: Long,
    totalBytes: Long,
    errorMessage: String? = null
  ) {
    dao.updateProgress(
      id = id,
      status = status.name,
      downloadedBytes = downloadedBytes,
      totalBytes = totalBytes,
      errorMessage = errorMessage
    )
  }

  suspend fun markCompleted(
    id: Long,
    localUri: String,
    thumbnailPath: String?,
    downloadedBytes: Long,
    totalBytes: Long,
    durationMs: Long,
    width: Int,
    height: Int,
    qualityLabel: String
  ) {
    dao.markCompleted(
      id = id,
      localUri = localUri,
      thumbnailPath = thumbnailPath,
      downloadedBytes = downloadedBytes,
      totalBytes = totalBytes,
      durationMs = durationMs,
      width = width,
      height = height,
      qualityLabel = qualityLabel
    )
  }

  suspend fun delete(entity: DownloadEntity) = dao.delete(entity)

  suspend fun deleteFailedAndCancelled() = dao.deleteFailedAndCancelled()

  suspend fun deleteAll() = dao.deleteAll()
}
