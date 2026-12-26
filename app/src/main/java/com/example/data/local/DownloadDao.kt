package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
  @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
  fun observeAll(): Flow<List<DownloadEntity>>

  @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): DownloadEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entity: DownloadEntity): Long

  @Update
  suspend fun update(entity: DownloadEntity)

  @Query(
    """
    UPDATE downloads
    SET status = :status,
        downloadedBytes = :downloadedBytes,
        totalBytes = :totalBytes,
        errorMessage = :errorMessage
    WHERE id = :id
    """
  )
  suspend fun updateProgress(
    id: Long,
    status: String,
    downloadedBytes: Long,
    totalBytes: Long,
    errorMessage: String? = null
  )

  @Query(
    """
    UPDATE downloads
    SET status = :status,
        localUri = :localUri,
        thumbnailPath = :thumbnailPath,
        downloadedBytes = :downloadedBytes,
        totalBytes = :totalBytes,
        durationMs = :durationMs,
        width = :width,
        height = :height,
        qualityLabel = :qualityLabel,
        errorMessage = NULL
    WHERE id = :id
    """
  )
  suspend fun markCompleted(
    id: Long,
    status: String = DownloadStatus.COMPLETED.name,
    localUri: String,
    thumbnailPath: String?,
    downloadedBytes: Long,
    totalBytes: Long,
    durationMs: Long,
    width: Int,
    height: Int,
    qualityLabel: String
  )

  @Delete
  suspend fun delete(entity: DownloadEntity)

  @Query("DELETE FROM downloads WHERE status IN ('FAILED', 'CANCELLED')")
  suspend fun deleteFailedAndCancelled()

  @Query("DELETE FROM downloads")
  suspend fun deleteAll()
}
