package com.example.data.network

import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class ResolvedMedia(
  val title: String,
  val platform: String,
  val sourceUrl: String,
  val mediaUrl: String,
  val thumbnailUrl: String? = null,
  val fileName: String,
  val mimeType: String = "video/mp4",
  val contentLength: Long = -1L,
  val qualityLabel: String = "HD"
)

sealed interface MediaResolveResult {
  data class Success(val media: ResolvedMedia) : MediaResolveResult

  data class RequiresWebMode(val sourceUrl: String, val platform: String, val reason: String) :
    MediaResolveResult

  data class Error(val message: String) : MediaResolveResult
}

class MediaMetadataExtractor(
  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .followRedirects(true)
      .followSslRedirects(true)
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .build()
) {
  companion object {
    private const val MOBILE_UA =
      "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val DESKTOP_UA =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val CRAWLER_UA = "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
    private const val WHATSAPP_UA = "WhatsApp/2.24.16.76 A"
    private const val IG_APP_ID = "936619743392459"

    private val ogVideoRegex =
      Pattern.compile(
        "<meta[^>]+(?:property|name)=[\"'](?:og:video:secure_url|og:video:url|og:video|twitter:player:stream)[\"'][^>]+content=[\"']([^\"']+)[\"']",
        Pattern.CASE_INSENSITIVE
      )
    private val ogVideoAltRegex =
      Pattern.compile(
        "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"'](?:og:video:secure_url|og:video:url|og:video|twitter:player:stream)[\"']",
        Pattern.CASE_INSENSITIVE
      )
    private val ogTitleRegex =
      Pattern.compile(
        "<meta[^>]+(?:property|name)=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']",
        Pattern.CASE_INSENSITIVE
      )
    private val ogTitleAltRegex =
      Pattern.compile(
        "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"']og:title[\"']",
        Pattern.CASE_INSENSITIVE
      )
    private val ogImageRegex =
      Pattern.compile(
        "<meta[^>]+(?:property|name)=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']",
        Pattern.CASE_INSENSITIVE
      )
    private val htmlTitleRegex =
      Pattern.compile("<title[^>]*>([^<]{1,120})</title>", Pattern.CASE_INSENSITIVE)
    private val jsonContentUrlRegex =
      Pattern.compile("\"contentUrl\"\\s*:\\s*\"(https?:\\\\?/\\\\?/[^\"\\\\]+(?:\\\\/[^\"\\\\]+)*)\"", Pattern.CASE_INSENSITIVE)
    private val jsonVideoUrlRegex =
      Pattern.compile("\"(?:video_url|playable_url|playable_url_quality_hd|browser_native_hd_url|browser_native_sd_url)\"\\s*:\\s*\"(https?:\\\\?/\\\\?/[^\"]+)\"", Pattern.CASE_INSENSITIVE)
    private val videoVersionsUrlRegex =
      Pattern.compile("\"video_versions\"\\s*:\\s*\\[\\s*\\{[^}]*\"url\"\\s*:\\s*\"(https?:\\\\?/\\\\?/[^\"]+)\"", Pattern.CASE_INSENSITIVE)
    private val igDisplayUrlRegex =
      Pattern.compile("\"(?:display_url|thumbnail_src)\"\\s*:\\s*\"(https?:\\\\?/\\\\?/[^\"]+)\"", Pattern.CASE_INSENSITIVE)
    private val embeddedMediaImgRegex =
      Pattern.compile("<img[^>]+class=\"[^\"]*EmbeddedMediaImage[^\"]*\"[^>]+src=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE)
    private val videoTagSrcRegex =
      Pattern.compile("<(?:video|source)[^>]+src=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE)
  }

  suspend fun inspect(rawInput: String, preferredQuality: String): MediaResolveResult =
    withContext(Dispatchers.IO) {
      val cleanUrl =
        UrlParser.normalizeAndValidate(rawInput)
          ?: return@withContext MediaResolveResult.Error(
            "Enter a valid http:// or https:// video link."
          )

      if (cleanUrl.startsWith("http://", ignoreCase = true)) {
        return@withContext MediaResolveResult.Error(
          "For security, only https:// video links are supported."
        )
      }

      // 1) Resolve short/share redirects first (instagr.am, share/reel, vm.tiktok, fb.watch)
      val canonicalUrl = resolveRedirectUrl(cleanUrl)
      val platform = UrlParser.detectPlatform(canonicalUrl)

      // 2) Fast HEAD check for direct video streams
      val headResult =
        runCatching { tryInspectDirect(canonicalUrl, cleanUrl, platform, preferredQuality) }
          .getOrNull()
      if (headResult != null) return@withContext headResult

      // 3) Direct video file extension (even when server blocks HEAD)
      if (UrlParser.isDirectVideoUrl(canonicalUrl)) {
        val name = extractFileName(canonicalUrl, null, "video/mp4")
        return@withContext MediaResolveResult.Success(
          ResolvedMedia(
            title = UrlParser.deriveTitleFromUrl(canonicalUrl),
            platform = platform,
            sourceUrl = cleanUrl,
            mediaUrl = canonicalUrl,
            fileName = name,
            mimeType = guessMimeType(canonicalUrl) ?: "video/mp4",
            contentLength = -1L,
            qualityLabel = preferredQuality
          )
        )
      }

      // 4) Platform-specific multi-endpoint extraction (Instagram, TikTok)
      if (UrlParser.isInstagramUrl(canonicalUrl)) {
        val igResult = tryExtractInstagram(cleanUrl, canonicalUrl, preferredQuality)
        if (igResult != null) return@withContext igResult
      }

      if (UrlParser.isTikTokUrl(canonicalUrl)) {
        val ttResult = tryExtractTikTok(cleanUrl, canonicalUrl, preferredQuality)
        if (ttResult != null) return@withContext ttResult
      }

      // 5) Public HTML / OpenGraph / JSON-LD / <video src> extraction (standard + crawler UA)
      val htmlResult =
        tryExtractFromHtml(cleanUrl, canonicalUrl, platform, preferredQuality, MOBILE_UA)
          ?: tryExtractFromHtml(cleanUrl, canonicalUrl, platform, preferredQuality, CRAWLER_UA)
      if (htmlResult != null) return@withContext htmlResult

      // 6) Return RequiresWebMode signal so ViewModel runs automatic in-app WebView stream resolver
      return@withContext MediaResolveResult.RequiresWebMode(
        sourceUrl = canonicalUrl,
        platform = platform,
        reason =
          if (UrlParser.isKnownSocialPage(canonicalUrl)) {
            "This $platform post may be private, login-protected, or region-locked. Try a public reel link."
          } else {
            "No downloadable MP4 stream was found on this page. Paste a direct .mp4 video link instead."
          }
      )
    }

  private fun resolveRedirectUrl(url: String): String {
    return runCatching {
        val req =
          Request.Builder()
            .url(url)
            .header("User-Agent", MOBILE_UA)
            .header("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
            .head()
            .build()
        client.newCall(req).execute().use { res ->
          val finalUrl = res.request.url.toString()
          if (UrlParser.isSafeHttpsUrl(finalUrl)) finalUrl else url
        }
      }
      .getOrDefault(url)
  }

  private fun tryExtractInstagram(
    sourceUrl: String,
    canonicalUrl: String,
    preferredQuality: String
  ): MediaResolveResult.Success? {
    val shortcode = UrlParser.extractInstagramShortcode(canonicalUrl)

    // 4a) Instagram public embed endpoints often include full progressive video_url JSON with no login
    if (shortcode != null) {
      val embedUrls =
        listOf(
          "https://www.instagram.com/reel/$shortcode/embed/captioned/",
          "https://www.instagram.com/p/$shortcode/embed/captioned/",
          "https://www.instagram.com/p/$shortcode/embed/"
        )
      for (embedUrl in embedUrls) {
        val res =
          runCatching {
              fetchTextWithHeaders(
                url = embedUrl,
                headers =
                  mapOf(
                    "User-Agent" to DESKTOP_UA,
                    "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                    "Accept-Language" to "en-US,en;q=0.9",
                    "Referer" to "https://www.instagram.com/"
                  ),
                maxBytes = 768 * 1024
              )
            }
            .getOrNull()
        if (!res.isNullOrBlank()) {
          parseMediaFromInstagramPayload(res, sourceUrl, preferredQuality)?.let { return it }
        }
      }

      // 4b) Public ?__a=1&__d=dis JSON endpoint
      val jsonEndpoints =
        listOf(
          "https://www.instagram.com/reel/$shortcode/?__a=1&__d=dis",
          "https://www.instagram.com/p/$shortcode/?__a=1&__d=dis"
        )
      for (endpoint in jsonEndpoints) {
        val jsonText =
          runCatching {
              fetchTextWithHeaders(
                url = endpoint,
                headers =
                  mapOf(
                    "User-Agent" to MOBILE_UA,
                    "X-IG-App-ID" to IG_APP_ID,
                    "Accept" to "application/json",
                    "Referer" to canonicalUrl
                  ),
                maxBytes = 768 * 1024
              )
            }
            .getOrNull()
        if (!jsonText.isNullOrBlank()) {
          parseMediaFromInstagramPayload(jsonText, sourceUrl, preferredQuality)?.let { return it }
        }
      }
    }

    // 4c) Social link-preview crawler user agents (often expose og:video:secure_url on public reels)
    for (ua in listOf(CRAWLER_UA, WHATSAPP_UA)) {
      val html =
        runCatching {
            fetchTextWithHeaders(
              url = canonicalUrl,
              headers =
                mapOf(
                  "User-Agent" to ua,
                  "Accept" to "text/html,application/xhtml+xml,*/*;q=0.8",
                  "Accept-Language" to "en-US,en;q=0.9"
                ),
              maxBytes = 768 * 1024
            )
          }
          .getOrNull()
      if (!html.isNullOrBlank()) {
        parseMediaFromInstagramPayload(html, sourceUrl, preferredQuality)?.let { return it }
      }
    }

    return null
  }

  private fun parseMediaFromInstagramPayload(
    payload: String,
    sourceUrl: String,
    preferredQuality: String
  ): MediaResolveResult.Success? {
    val candidate =
      matchFirst(videoVersionsUrlRegex, payload)
        ?: matchFirst(jsonVideoUrlRegex, payload)
        ?: matchFirst(ogVideoRegex, payload)
        ?: matchFirst(ogVideoAltRegex, payload)
        ?: matchFirst(videoTagSrcRegex, payload)
        ?: return null

    val cleanedVideoUrl =
      UrlParser.stripByteRangeParams(UrlParser.unescapeJsonUrl(candidate))
    if (!UrlParser.isSafeHttpsUrl(cleanedVideoUrl)) return null
    if (!UrlParser.isProbableVideoStreamUrl(cleanedVideoUrl) && !cleanedVideoUrl.contains(".mp4")) {
      return null
    }

    val rawThumb =
      matchFirst(igDisplayUrlRegex, payload)
        ?: matchFirst(embeddedMediaImgRegex, payload)
        ?: matchFirst(ogImageRegex, payload)
    val thumbUrl =
      rawThumb?.let { UrlParser.unescapeJsonUrl(it) }?.takeIf { UrlParser.isSafeHttpsUrl(it) }

    val rawTitle =
      matchFirst(ogTitleRegex, payload)
        ?: matchFirst(ogTitleAltRegex, payload)
        ?: matchFirst(htmlTitleRegex, payload)
    val cleanTitle =
      rawTitle
        ?.let { UrlParser.unescapeJsonUrl(it) }
        ?.replace(Regex("\\s+on Instagram.*$", RegexOption.IGNORE_CASE), "")
        ?.trim()
        ?.take(80)
        ?.ifBlank { null }
        ?: "Instagram Reel"

    val contentLength = probeContentLength(cleanedVideoUrl, "https://www.instagram.com/")
    return MediaResolveResult.Success(
      ResolvedMedia(
        title = cleanTitle,
        platform = "Instagram",
        sourceUrl = sourceUrl,
        mediaUrl = cleanedVideoUrl,
        thumbnailUrl = thumbUrl,
        fileName = UrlParser.sanitizeFileName(cleanTitle, "mp4"),
        mimeType = "video/mp4",
        contentLength = contentLength,
        qualityLabel = preferredQuality
      )
    )
  }

  private fun tryExtractTikTok(
    sourceUrl: String,
    canonicalUrl: String,
    preferredQuality: String
  ): MediaResolveResult.Success? {
    val encoded = URLEncoder.encode(canonicalUrl, "UTF-8")
    val apiUrl = "https://www.tikwm.com/api/?url=$encoded&hd=1"
    val jsonText =
      runCatching {
          fetchTextWithHeaders(
            url = apiUrl,
            headers = mapOf("User-Agent" to MOBILE_UA, "Accept" to "application/json"),
            maxBytes = 256 * 1024
          )
        }
        .getOrNull() ?: return null

    return runCatching {
        val root = JSONObject(jsonText)
        if (root.optInt("code", -1) != 0) return null
        val data = root.optJSONObject("data") ?: return null
        val playUrl =
          data.optString("hdplay").takeIf { UrlParser.isSafeHttpsUrl(it) }
            ?: data.optString("play").takeIf { UrlParser.isSafeHttpsUrl(it) }
            ?: return null
        val cover = data.optString("cover").takeIf { UrlParser.isSafeHttpsUrl(it) }
        val title =
          data.optString("title").trim().take(80).ifBlank { "TikTok Video" }
        val size =
          data.optLong("hd_size", -1L).takeIf { it > 0L }
            ?: data.optLong("size", -1L).takeIf { it > 0L }
            ?: probeContentLength(playUrl, "https://www.tiktok.com/")
        MediaResolveResult.Success(
          ResolvedMedia(
            title = title,
            platform = "TikTok",
            sourceUrl = sourceUrl,
            mediaUrl = playUrl,
            thumbnailUrl = cover,
            fileName = UrlParser.sanitizeFileName(title, "mp4"),
            mimeType = "video/mp4",
            contentLength = size,
            qualityLabel = if (data.optString("hdplay").isNotBlank()) "HD" else preferredQuality
          )
        )
      }
      .getOrNull()
  }

  private fun tryExtractFromHtml(
    sourceUrl: String,
    canonicalUrl: String,
    platform: String,
    preferredQuality: String,
    userAgent: String
  ): MediaResolveResult.Success? {
    return try {
      val request =
        Request.Builder()
          .url(canonicalUrl)
          .header("User-Agent", userAgent)
          .header("Accept", "text/html,application/xhtml+xml,video/*;q=0.9,*/*;q=0.8")
          .get()
          .build()

      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) return null
        val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
        val finalUrl = response.request.url.toString()

        if (contentType.startsWith("video/") ||
          (contentType.contains("octet-stream") && UrlParser.isDirectVideoUrl(finalUrl))
        ) {
          val mime =
            if (contentType.startsWith("video/")) contentType.substringBefore(';') else "video/mp4"
          val contentLength = response.header("Content-Length")?.toLongOrNull() ?: -1L
          val fileName = extractFileName(finalUrl, response.header("Content-Disposition"), mime)
          return MediaResolveResult.Success(
            ResolvedMedia(
              title = UrlParser.deriveTitleFromUrl(finalUrl),
              platform = UrlParser.detectPlatform(finalUrl),
              sourceUrl = sourceUrl,
              mediaUrl = finalUrl,
              fileName = fileName,
              mimeType = mime,
              contentLength = contentLength,
              qualityLabel = preferredQuality
            )
          )
        }

        val body = response.body ?: return null
        val html = readLimitedText(body.byteStream(), maxBytes = 768 * 1024)

        val title =
          (matchFirst(ogTitleRegex, html)
              ?: matchFirst(ogTitleAltRegex, html)
              ?: matchFirst(htmlTitleRegex, html)
              ?: UrlParser.deriveTitleFromUrl(canonicalUrl))
            .let { UrlParser.unescapeJsonUrl(it) }
            .trim()
            .take(80)

        val thumbnailUrl =
          matchFirst(ogImageRegex, html)?.let {
            resolveRelativeUrl(finalUrl, UrlParser.unescapeJsonUrl(it))
          }

        val rawVideoUrl =
          matchFirst(ogVideoRegex, html)
            ?: matchFirst(ogVideoAltRegex, html)
            ?: matchFirst(jsonVideoUrlRegex, html)
            ?: matchFirst(jsonContentUrlRegex, html)
            ?: matchFirst(videoTagSrcRegex, html)

        if (!rawVideoUrl.isNullOrBlank()) {
          val unescaped = UrlParser.stripByteRangeParams(UrlParser.unescapeJsonUrl(rawVideoUrl))
          val resolvedVideoUrl = resolveRelativeUrl(finalUrl, unescaped)
          if (resolvedVideoUrl != null && UrlParser.isSafeHttpsUrl(resolvedVideoUrl)) {
            val size = probeContentLength(resolvedVideoUrl, finalUrl)
            val mime = guessMimeType(resolvedVideoUrl) ?: "video/mp4"
            return MediaResolveResult.Success(
              ResolvedMedia(
                title = title,
                platform = platform,
                sourceUrl = sourceUrl,
                mediaUrl = resolvedVideoUrl,
                thumbnailUrl = thumbnailUrl,
                fileName = UrlParser.sanitizeFileName(title, extensionForMime(mime)),
                mimeType = mime,
                contentLength = size,
                qualityLabel = preferredQuality
              )
            )
          }
        }
        null
      }
    } catch (_: IOException) {
      null
    }
  }

  private fun tryInspectDirect(
    url: String,
    sourceUrl: String,
    platform: String,
    preferredQuality: String
  ): MediaResolveResult.Success? {
    val request =
      Request.Builder()
        .url(url)
        .header("User-Agent", MOBILE_UA)
        .head()
        .build()

    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) return null
      val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
      val finalUrl = response.request.url.toString()
      val isVideo =
        contentType.startsWith("video/") ||
          (contentType.contains("octet-stream") && UrlParser.isDirectVideoUrl(finalUrl))
      if (!isVideo) return null

      val mime =
        if (contentType.startsWith("video/")) contentType.substringBefore(';')
        else guessMimeType(finalUrl) ?: "video/mp4"
      val contentLength = response.header("Content-Length")?.toLongOrNull() ?: -1L
      val fileName = extractFileName(finalUrl, response.header("Content-Disposition"), mime)
      val cleanTitle =
        fileName.substringBeforeLast('.').replace('_', ' ').replace('-', ' ').ifBlank {
          UrlParser.deriveTitleFromUrl(finalUrl)
        }

      return MediaResolveResult.Success(
        ResolvedMedia(
          title = cleanTitle.take(80),
          platform = platform,
          sourceUrl = sourceUrl,
          mediaUrl = finalUrl,
          fileName = fileName,
          mimeType = mime,
          contentLength = contentLength,
          qualityLabel = preferredQuality
        )
      )
    }
  }

  private fun fetchTextWithHeaders(
    url: String,
    headers: Map<String, String>,
    maxBytes: Int
  ): String? {
    val builder = Request.Builder().url(url).get()
    headers.forEach { (k, v) -> builder.header(k, v) }
    client.newCall(builder.build()).execute().use { response ->
      if (!response.isSuccessful) return null
      val body = response.body ?: return null
      return readLimitedText(body.byteStream(), maxBytes)
    }
  }

  fun probeContentLength(videoUrl: String, referer: String): Long {
    return runCatching {
        val req =
          Request.Builder()
            .url(videoUrl)
            .header("User-Agent", MOBILE_UA)
            .apply { if (referer.isNotBlank()) header("Referer", referer) }
            .head()
            .build()
        client.newCall(req).execute().use { res ->
          res.header("Content-Length")?.toLongOrNull() ?: -1L
        }
      }
      .getOrDefault(-1L)
  }

  private fun readLimitedText(input: java.io.InputStream, maxBytes: Int): String {
    val buffer = ByteArray(8192)
    val out = java.io.ByteArrayOutputStream()
    var total = 0
    while (total < maxBytes) {
      val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
      if (read <= 0) break
      out.write(buffer, 0, read)
      total += read
    }
    return out.toString(Charsets.UTF_8.name())
  }

  private fun matchFirst(pattern: Pattern, input: String): String? {
    val matcher = pattern.matcher(input)
    return if (matcher.find()) matcher.group(1)?.trim() else null
  }

  private fun resolveRelativeUrl(baseUrl: String, candidate: String): String? {
    return runCatching {
        val cleaned = candidate.trim()
        if (cleaned.startsWith("//")) "https:$cleaned"
        else URI(baseUrl).resolve(cleaned).toString()
      }
      .getOrNull()
  }

  private fun extractFileName(url: String, contentDisposition: String?, mimeType: String): String {
    if (!contentDisposition.isNullOrBlank()) {
      val matcher =
        Pattern.compile("filename\\*?=(?:UTF-8'')?\"?([^\";]+)\"?", Pattern.CASE_INSENSITIVE)
          .matcher(contentDisposition)
      if (matcher.find()) {
        matcher.group(1)?.let { return UrlParser.sanitizeFileName(it, extensionForMime(mimeType)) }
      }
    }
    val lastSegment = runCatching { Uri.parse(url).lastPathSegment }.getOrNull().orEmpty()
    val raw = lastSegment.ifBlank { "insta_video_${System.currentTimeMillis()}" }
    return UrlParser.sanitizeFileName(raw, extensionForMime(mimeType))
  }

  private fun guessMimeType(url: String): String? {
    val ext = MimeTypeMap.getFileExtensionFromUrl(url)?.lowercase(Locale.ROOT)
    return if (!ext.isNullOrBlank()) MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) else null
  }

  private fun extensionForMime(mimeType: String): String {
    return when {
      mimeType.contains("webm") -> "webm"
      mimeType.contains("quicktime") -> "mov"
      mimeType.contains("x-matroska") -> "mkv"
      else -> "mp4"
    }
  }
}
