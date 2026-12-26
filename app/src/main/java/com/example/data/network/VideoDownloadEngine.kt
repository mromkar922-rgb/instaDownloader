package com.example.data.network

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.CookieManager
import androidx.core.content.FileProvider
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadRepository
import com.example.data.local.DownloadStatus
import com.example.data.local.TransferMetrics
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class VideoDownloadEngine(
  private val context: Context,
  private val repository: DownloadRepository
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val activeJobs = ConcurrentHashMap<Long, Job>()

  private val client =
    OkHttpClient.Builder()
      .followRedirects(true)
      .followSslRedirects(true)
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(45, TimeUnit.SECONDS)
      .build()

  private val _metrics = MutableStateFlow<Map<Long, TransferMetrics>>(emptyMap())
  val metrics: StateFlow<Map<Long, TransferMetrics>> = _metrics.asStateFlow()

  fun isOnWifi(): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
      caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
  }

  suspend fun enqueue(media: ResolvedMedia, wifiOnly: Boolean): Result<Long> {
    if (!UrlParser.isSafeHttpsUrl(media.mediaUrl)) {
      return Result.failure(IllegalArgumentException("Only secure https:// video links can be downloaded."))
    }
    if (wifiOnly && !isOnWifi()) {
      return Result.failure(
        IllegalStateException("Wi-Fi only mode is enabled. Connect to Wi-Fi or turn it off in Settings.")
      )
    }

    val entity =
      DownloadEntity(
        title = media.title,
        platform = media.platform,
        sourceUrl = media.sourceUrl,
        mediaUrl = media.mediaUrl,
        fileName = media.fileName,
        mimeType = media.mimeType,
        qualityLabel = media.qualityLabel,
        totalBytes = media.contentLength,
        downloadedBytes = 0L,
        status = DownloadStatus.QUEUED.name
      )
    val id = repository.insert(entity)
    startJob(entity.copy(id = id))
    return Result.success(id)
  }

  suspend fun retry(entity: DownloadEntity, wifiOnly: Boolean): Result<Unit> {
    if (wifiOnly && !isOnWifi()) {
      return Result.failure(
        IllegalStateException("Wi-Fi only mode is enabled. Connect to Wi-Fi or turn it off in Settings.")
      )
    }
    cancel(entity.id)
    repository.updateProgress(
      id = entity.id,
      status = DownloadStatus.QUEUED,
      downloadedBytes = 0L,
      totalBytes = entity.totalBytes,
      errorMessage = null
    )
    startJob(entity)
    return Result.success(Unit)
  }

  fun cancel(downloadId: Long) {
    activeJobs.remove(downloadId)?.cancel()
    _metrics.update { it - downloadId }
    scope.launch {
      val current = repository.getById(downloadId) ?: return@launch
      if (current.statusEnum == DownloadStatus.DOWNLOADING || current.statusEnum == DownloadStatus.QUEUED) {
        repository.updateProgress(
          id = downloadId,
          status = DownloadStatus.CANCELLED,
          downloadedBytes = current.downloadedBytes,
          totalBytes = current.totalBytes,
          errorMessage = "Cancelled by user"
        )
      }
    }
  }

  suspend fun deleteItem(entity: DownloadEntity, deleteFileFromDevice: Boolean) =
    withContext(Dispatchers.IO) {
      cancel(entity.id)
      if (deleteFileFromDevice) {
        entity.localUri?.let { uriStr ->
          runCatching {
            val uri = Uri.parse(uriStr)
            if (uri.scheme == "content") {
              context.contentResolver.delete(uri, null, null)
            } else if (uri.scheme == "file") {
              uri.path?.let { File(it).delete() }
            }
          }
        }
      }
      entity.thumbnailPath?.let { path -> runCatching { File(path).delete() } }
      repository.delete(entity)
    }

  private fun startJob(entity: DownloadEntity) {
    val job =
      scope.launch {
        var destinationUri: Uri? = null
        var legacyFile: File? = null
        try {
          repository.updateProgress(
            id = entity.id,
            status = DownloadStatus.DOWNLOADING,
            downloadedBytes = 0L,
            totalBytes = entity.totalBytes
          )

          val referer = UrlParser.refererForMediaUrl(entity.mediaUrl, entity.sourceUrl)
          val cookies =
            runCatching { CookieManager.getInstance().getCookie(entity.mediaUrl) }.getOrNull()

          val request =
            Request.Builder()
              .url(entity.mediaUrl)
              .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
              )
              .header("Accept", "*/*")
              .header("Accept-Language", "en-US,en;q=0.9")
              .apply {
                if (referer.isNotBlank()) header("Referer", referer)
                if (!cookies.isNullOrBlank()) header("Cookie", cookies)
              }
              .get()
              .build()

          client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
              throw IOException("Download failed (HTTP ${response.code})")
            }

            val rawContentType = response.header("Content-Type").orEmpty().lowercase()
            if (rawContentType.startsWith("text/html") || rawContentType.startsWith("application/json")) {
              throw IOException("Link expired or blocked. Please fetch the link again.")
            }

            val body = response.body ?: throw IOException("Server returned an empty file.")
            val totalBytes = if (body.contentLength() > 0L) body.contentLength() else entity.totalBytes
            val mimeType =
              rawContentType.substringBefore(';').takeIf { it.startsWith("video/") }
                ?: entity.mimeType

            val target = createDestination(entity.fileName, mimeType)
            destinationUri = target.uri
            legacyFile = target.legacyFile

            val outStream: OutputStream = target.outputStream
            outStream.use { out ->
              val buffer = ByteArray(16 * 1024)
              var downloaded = 0L
              var lastEmitTime = System.currentTimeMillis()
              var lastDbTime = System.currentTimeMillis()
              var windowStartBytes = 0L
              var currentSpeed = 0L

              body.byteStream().use { input ->
                while (isActive) {
                  val read = input.read(buffer)
                  if (read == -1) break
                  out.write(buffer, 0, read)
                  downloaded += read

                  val now = System.currentTimeMillis()
                  val dt = now - lastEmitTime
                  if (dt >= 180L) {
                    val deltaBytes = downloaded - windowStartBytes
                    currentSpeed = (deltaBytes * 1000L) / dt.coerceAtLeast(1L)
                    val eta =
                      if (totalBytes > downloaded && currentSpeed > 0L) {
                        (totalBytes - downloaded) / currentSpeed
                      } else null

                    _metrics.update {
                      it +
                        (entity.id to
                          TransferMetrics(
                            downloadId = entity.id,
                            downloadedBytes = downloaded,
                            totalBytes = totalBytes,
                            bytesPerSecond = currentSpeed,
                            etaSeconds = eta
                          ))
                    }
                    lastEmitTime = now
                    windowStartBytes = downloaded
                  }

                  if (now - lastDbTime >= 600L) {
                    repository.updateProgress(
                      id = entity.id,
                      status = DownloadStatus.DOWNLOADING,
                      downloadedBytes = downloaded,
                      totalBytes = totalBytes
                    )
                    lastDbTime = now
                  }
                }
              }

              if (!isActive) throw CancellationException()

              out.flush()
              finalizeDestination(target.uri)

              val meta = extractVideoInfoAndThumbnail(entity.id, target.uri)
              val resolvedQuality =
                if (meta.height > 0) UrlParser.qualityFromHeight(meta.height, entity.qualityLabel)
                else entity.qualityLabel

              repository.markCompleted(
                id = entity.id,
                localUri = target.uri.toString(),
                thumbnailPath = meta.thumbnailPath,
                downloadedBytes = downloaded,
                totalBytes = if (totalBytes > 0L) totalBytes else downloaded,
                durationMs = meta.durationMs,
                width = meta.width,
                height = meta.height,
                qualityLabel = resolvedQuality
              )
            }
          }
        } catch (ce: CancellationException) {
          cleanupIncomplete(destinationUri, legacyFile)
          throw ce
        } catch (e: Exception) {
          cleanupIncomplete(destinationUri, legacyFile)
          repository.updateProgress(
            id = entity.id,
            status = DownloadStatus.FAILED,
            downloadedBytes = 0L,
            totalBytes = entity.totalBytes,
            errorMessage = e.localizedMessage ?: "Unable to download video."
          )
        } finally {
          activeJobs.remove(entity.id)
          _metrics.update { it - entity.id }
        }
      }
    activeJobs[entity.id] = job
  }

  private data class DestinationTarget(
    val uri: Uri,
    val outputStream: OutputStream,
    val legacyFile: File? = null
  )

  private fun createDestination(fileName: String, mimeType: String): DestinationTarget {
    val safeName = UrlParser.sanitizeFileName(fileName)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values =
        ContentValues().apply {
          put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
          put(MediaStore.Video.Media.MIME_TYPE, mimeType)
          put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/instaDownloader")
          put(MediaStore.Video.Media.IS_PENDING, 1)
        }
      val uri =
        context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
          ?: throw IOException("Couldn't create gallery entry.")
      val stream =
        context.contentResolver.openOutputStream(uri)
          ?: throw IOException("Couldn't open output stream.")
      DestinationTarget(uri = uri, outputStream = stream)
    } else {
      val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "instaDownloader")
      if (!dir.exists()) dir.mkdirs()
      val file = File(dir, safeName)
      val uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
      DestinationTarget(uri = uri, outputStream = FileOutputStream(file), legacyFile = file)
    }
  }

  private fun finalizeDestination(uri: Uri) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
      val values = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
      context.contentResolver.update(uri, values, null, null)
    }
  }

  private fun cleanupIncomplete(uri: Uri?, legacyFile: File?) {
    if (uri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
      runCatching { context.contentResolver.delete(uri, null, null) }
    }
    legacyFile?.let { runCatching { it.delete() } }
  }

  private data class VideoMeta(
    val thumbnailPath: String? = null,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0
  )

  private fun extractVideoInfoAndThumbnail(downloadId: Long, uri: Uri): VideoMeta {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      val duration =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
      val width =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
      val height =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
      val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
      val thumbPath =
        frame?.let { bmp ->
          val thumbDir = File(context.cacheDir, "thumbs").apply { if (!exists()) mkdirs() }
          val file = File(thumbDir, "thumb_$downloadId.jpg")
          FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
          }
          bmp.recycle()
          file.absolutePath
        }
      VideoMeta(thumbnailPath = thumbPath, durationMs = duration, width = width, height = height)
    } catch (_: Exception) {
      VideoMeta()
    } finally {
      runCatching { retriever.release() }
    }
  }
}
