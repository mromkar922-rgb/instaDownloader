package com.example.data.network

import android.net.Uri
import java.util.Locale
import java.util.regex.Pattern

object UrlParser {
  const val REELVAULT_WEB_URL = "https://reelvault-5887.ai.studio/#downloader"

  private val urlPattern =
    Pattern.compile("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+", Pattern.CASE_INSENSITIVE)

  private val instagramShortcodePattern =
    Pattern.compile(
      "instagram\\.com/(?:[^/?#]+/)?(?:reel|reels|p|tv)/([A-Za-z0-9_-]{5,32})",
      Pattern.CASE_INSENSITIVE
    )

  private val videoExtensions = setOf("mp4", "mov", "webm", "mkv", "m4v", "3gp", "ts")

  fun extractFirstUrl(rawText: String?): String? {
    if (rawText.isNullOrBlank()) return null
    val matcher = urlPattern.matcher(rawText.trim())
    return if (matcher.find()) {
      matcher.group()?.trimEnd('.', ',', ';', ')', ']', '"', '\'')
    } else {
      null
    }
  }

  fun normalizeAndValidate(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val extracted = extractFirstUrl(trimmed) ?: return null
    val uri = runCatching { Uri.parse(extracted) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    val host = uri.host
    if ((scheme != "https" && scheme != "http") || host.isNullOrBlank()) return null
    return extracted
  }

  fun isSafeHttpsUrl(url: String): Boolean {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    return uri.scheme?.equals("https", ignoreCase = true) == true && !uri.host.isNullOrBlank()
  }

  fun isDirectVideoUrl(url: String): Boolean {
    val path = runCatching { Uri.parse(url).path }.getOrNull().orEmpty().lowercase(Locale.ROOT)
    val ext = path.substringAfterLast('.', "")
    return ext in videoExtensions
  }

  fun extractInstagramShortcode(url: String): String? {
    val matcher = instagramShortcodePattern.matcher(url)
    return if (matcher.find()) matcher.group(1) else null
  }

  fun isInstagramUrl(url: String): Boolean {
    val host = runCatching { Uri.parse(url).host }.getOrNull().orEmpty().lowercase(Locale.ROOT)
    return host.contains("instagram.com") || host.contains("instagr.am")
  }

  fun isTikTokUrl(url: String): Boolean {
    val host = runCatching { Uri.parse(url).host }.getOrNull().orEmpty().lowercase(Locale.ROOT)
    return host.contains("tiktok.com")
  }

  fun isProbableVideoStreamUrl(url: String): Boolean {
    if (!isSafeHttpsUrl(url)) return false
    val lower = url.lowercase(Locale.ROOT)
    if (lower.endsWith(".m3u8") || lower.contains(".m3u8?") || lower.endsWith(".mpd") || lower.contains(".mpd?")) {
      return false
    }
    if (lower.contains(".jpg") || lower.contains(".jpeg") || lower.contains(".png") || lower.contains(".webp")) {
      return false
    }
    if (lower.contains(".js") || lower.contains(".css") || lower.contains(".svg") || lower.contains(".woff")) {
      return false
    }
    // Skip audio-only Instagram DASH tracks when sniffing network streams.
    if (lower.contains("efg=") && lower.contains("audio")) return false
    if (lower.contains("dash_ln_heaac") || lower.contains("mime_type=audio")) return false

    return isDirectVideoUrl(url) ||
      lower.contains("mime_type=video") ||
      lower.contains("video/mp4") ||
      lower.contains(".mp4?") ||
      lower.contains(".webm?") ||
      lower.contains("video.twimg.com/") ||
      (lower.contains("cdninstagram.com/") && lower.contains(".mp4")) ||
      (lower.contains("fbcdn.net/") && lower.contains(".mp4")) ||
      (lower.contains("tiktokcdn") && (lower.contains("video") || lower.contains("mime_type=video")))
  }

  fun stripByteRangeParams(url: String): String {
    if (!url.contains("bytestart=") && !url.contains("byteend=")) return url
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return url
    val names = uri.queryParameterNames
    if (names.isEmpty()) return url
    val builder = uri.buildUpon().clearQuery()
    for (name in names) {
      if (name.equals("bytestart", ignoreCase = true) || name.equals("byteend", ignoreCase = true)) {
        continue
      }
      for (value in uri.getQueryParameters(name)) {
        builder.appendQueryParameter(name, value)
      }
    }
    return builder.build().toString()
  }

  fun unescapeJsonUrl(raw: String): String {
    return raw
      .replace("\\\\/", "/")
      .replace("\\/", "/")
      .replace("\\u0026", "&")
      .replace("\\u0025", "%")
      .replace("\\u003d", "=")
      .replace("\\u003D", "=")
      .replace("\\u002f", "/")
      .replace("\\u002F", "/")
      .replace("&amp;", "&")
      .replace("&#x2F;", "/")
      .replace("&#x3D;", "=")
      .replace("&#39;", "'")
      .replace("&quot;", "\"")
      .trim()
  }

  fun refererForMediaUrl(mediaUrl: String, sourceUrl: String): String {
    val host = runCatching { Uri.parse(mediaUrl).host }.getOrNull().orEmpty().lowercase(Locale.ROOT)
    return when {
      host.contains("cdninstagram.com") || host.contains("fbcdn.net") || host.contains("instagram.com") ->
        "https://www.instagram.com/"
      host.contains("tiktokcdn") || host.contains("tiktokv.com") || host.contains("tikwm.com") ->
        "https://www.tiktok.com/"
      host.contains("twimg.com") -> "https://x.com/"
      isSafeHttpsUrl(sourceUrl) -> sourceUrl
      else -> ""
    }
  }

  fun detectPlatform(url: String): String {
    val host = runCatching { Uri.parse(url).host }.getOrNull().orEmpty().lowercase(Locale.ROOT)
    return when {
      host.contains("instagram.com") || host.contains("instagr.am") -> "Instagram"
      host.contains("tiktok.com") -> "TikTok"
      host.contains("youtube.com") || host.contains("youtu.be") -> "YouTube"
      host.contains("x.com") || host.contains("twitter.com") -> "X"
      host.contains("facebook.com") || host.contains("fb.watch") -> "Facebook"
      host.contains("vimeo.com") -> "Vimeo"
      host.contains("reelvault") -> "ReelVault"
      isDirectVideoUrl(url) -> "Direct Video"
      else -> "Web Media"
    }
  }

  fun isKnownSocialPage(url: String): Boolean {
    val platform = detectPlatform(url)
    return platform in setOf("Instagram", "TikTok", "YouTube", "X", "Facebook")
  }

  fun sanitizeFileName(rawName: String, defaultExt: String = "mp4"): String {
    val cleaned =
      rawName
        .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
        .trim()
        .trimStart('.')
        .replace(Regex("\\s+"), "_")
        .take(64)
        .ifBlank { "reel_${System.currentTimeMillis()}" }

    val lower = cleaned.lowercase(Locale.ROOT)
    val hasVideoExt = videoExtensions.any { lower.endsWith(".$it") }
    return if (hasVideoExt) cleaned else "${cleaned}.${defaultExt}"
  }

  fun deriveTitleFromUrl(url: String): String {
    val uri = runCatching { Uri.parse(url) }.getOrNull()
    val segment = uri?.lastPathSegment?.substringBeforeLast('.')?.replace('_', ' ')?.replace('-', ' ')
    return if (!segment.isNullOrBlank() && segment.length in 3..60) {
      segment.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    } else {
      val platform = detectPlatform(url)
      "$platform Video"
    }
  }

  fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "Unknown size"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
      bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
      bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
      bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
      else -> "$bytes B"
    }
  }

  fun formatSpeed(bytesPerSecond: Long): String {
    if (bytesPerSecond <= 0L) return ""
    return "${formatBytes(bytesPerSecond)}/s"
  }

  fun formatEta(etaSeconds: Long?): String {
    if (etaSeconds == null || etaSeconds <= 0L) return ""
    val m = etaSeconds / 60
    val s = etaSeconds % 60
    return if (m > 0) "${m}m ${s}s left" else "${s}s left"
  }

  fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0L) return ""
    val totalSeconds = durationMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
  }

  fun qualityFromHeight(height: Int, preferred: String = "HD"): String {
    return when {
      height >= 2160 -> "4K"
      height >= 1440 -> "1440p"
      height >= 1080 -> "1080p HD"
      height >= 720 -> "720p HD"
      height >= 480 -> "480p"
      height > 0 -> "${height}p"
      else -> preferred
    }
  }
}
