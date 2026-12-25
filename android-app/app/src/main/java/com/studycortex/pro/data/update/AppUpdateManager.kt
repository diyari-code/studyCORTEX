package com.studycortex.pro.data.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.studycortex.pro.BuildConfig
import com.studycortex.pro.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

@Serializable
data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val notes: String,
    val formattedNotes: List<String> = emptyList(),
    val publishedAt: String = "",
    val htmlUrl: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val sha256Digest: String? = null,
    val source: String = "GitHub API"
)

data class DownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val percent: Int,
    val bytesPerSecond: Long,
    val etaSeconds: Long?,
    val resumedFromBytes: Long = 0L,
    val retryAttempt: Int = 1
) {
    companion object {
        fun formatMegabytes(bytes: Long): String {
            val mb = bytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
            return String.format(Locale.ROOT, "%.2f MB", mb)
        }

        fun formatSpeed(bytesPerSecond: Long): String {
            val bps = bytesPerSecond.coerceAtLeast(0L)
            return when {
                bps >= 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB/s", bps / (1024.0 * 1024.0))
                bps >= 1024L -> "${bps / 1024L} KB/s"
                bps > 0L -> "$bps B/s"
                else -> "Connecting..."
            }
        }

        fun formatEta(seconds: Long?): String {
            if (seconds == null || seconds <= 0L) return ""
            return when {
                seconds >= 60L -> {
                    val m = seconds / 60L
                    val s = seconds % 60L
                    if (s > 0L) "~${m}m ${s}s left" else "~${m}m left"
                }
                else -> "~${seconds}s left"
            }
        }
    }
}

sealed class InstallerEvent {
    data object PendingPrompt : InstallerEvent()
    data class NeedsUserConfirmation(val intent: Intent) : InstallerEvent()
    data object Succeeded : InstallerEvent()
    data object Cancelled : InstallerEvent()
    data class Failed(val statusCode: Int, val reason: String) : InstallerEvent()
}

sealed class ReleaseCheckOutcome {
    data class UpdateAvailable(val release: ReleaseInfo) : ReleaseCheckOutcome()
    data class UpToDate(val latestTag: String) : ReleaseCheckOutcome()
    data class Failed(val message: String, val fallbackUrl: String = AppUpdateManager.RELEASES_PAGE_URL) : ReleaseCheckOutcome()
}

sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data object Checking : UpdateUiState()
    data class UpToDate(val checkedAtMs: Long, val latestTag: String = "") : UpdateUiState()
    data class Available(
        val release: ReleaseInfo,
        val hasPartialDownload: Boolean = false,
        val partialBytes: Long = 0L
    ) : UpdateUiState()
    data class Downloading(val release: ReleaseInfo, val progress: DownloadProgress) : UpdateUiState()
    data class Verifying(val release: ReleaseInfo) : UpdateUiState()
    data class ReadyToInstall(
        val release: ReleaseInfo,
        val apkFile: File,
        val needsInstallPermission: Boolean,
        val installErrorHint: String? = null,
        val pendingConfirmationIntent: Intent? = null
    ) : UpdateUiState()
    data class Installing(val release: ReleaseInfo, val apkFile: File) : UpdateUiState()
    data class Error(
        val message: String,
        val fallbackUrl: String = AppUpdateManager.RELEASES_PAGE_URL,
        val cachedRelease: ReleaseInfo? = null
    ) : UpdateUiState()
}

data class ExpandedAssetParsed(
    val apkName: String,
    val apkDownloadUrl: String,
    val sha256Digest: String?,
    val publishedAt: String
)

data class AtomEntryParsed(
    val title: String,
    val rawContentHtml: String
)

object AppUpdateManager {

    const val REPO_OWNER = "diyari-code"
    const val REPO_NAME = "studyCORTEX"
    const val LATEST_RELEASE_API_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    const val LATEST_RELEASE_WEB_URL = "https://github.com/$REPO_OWNER/$REPO_NAME/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/$REPO_OWNER/$REPO_NAME/releases"
    const val RELEASES_ATOM_URL = "https://github.com/$REPO_OWNER/$REPO_NAME/releases.atom"
    const val EXTRA_OPEN_UPDATER = "extra_open_updater"

    const val AUTO_CHECK_INTERVAL_MS = 15L * 60L * 1000L
    const val SETTINGS_OPEN_CHECK_INTERVAL_MS = 2L * 60L * 1000L
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 35_000
    private const val MAX_REDIRECTS = 6
    private const val MAX_DOWNLOAD_ATTEMPTS = 3
    private const val PROGRESS_EMIT_INTERVAL_MS = 180L
    private const val UPDATES_CHANNEL_ID = "studycortex_app_updates"
    private const val UPDATE_NOTIF_ID = 4401

    private val _installerEvents = MutableSharedFlow<InstallerEvent>(extraBufferCapacity = 8)
    val installerEvents: SharedFlow<InstallerEvent> = _installerEvents.asSharedFlow()

    internal fun emitInstallerEvent(event: InstallerEvent) {
        _installerEvents.tryEmit(event)
    }

    private val versionCoreRegex = Regex("^[vV]?([0-9]+(?:\\.[0-9]+)*)")
    private val htmlTagRegex = Regex("<[^>]+>")
    private val multiSpaceRegex = Regex("\\s+")
    private val mdLinkRegex = Regex("\\[([^\\]]+)]\\(([^)]+)\\)")
    private val expandedApkHrefRegex = Regex("""href="(/diyari-code/studyCORTEX/releases/download/[^"]+\.apk)"""", RegexOption.IGNORE_CASE)
    private val expandedShaRegex = Regex("""sha256:([0-9a-fA-F]{64})""")
    private val expandedTimeRegex = Regex("""<relative-time[^>]*datetime="([^"]+)"""")
    private val atomEntryRegex = Regex("<entry>([\\s\\S]*?)</entry>")
    private val atomIdTagRegex = Regex("<id>[^<]*/([^/<]+)</id>")
    private val atomTitleRegex = Regex("<title[^>]*>([\\s\\S]*?)</title>")
    private val atomContentRegex = Regex("<content[^>]*>([\\s\\S]*?)</content>")
    private val atomLinkHrefRegex = Regex("""<link[^>]*href="https://github\.com/[^"]+/releases/tag/([^"]+)"""")

    private val updateJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun normalizeVersionName(raw: String): String {
        val m = versionCoreRegex.find(raw.trim()) ?: return ""
        return m.groupValues[1]
    }

    fun isNewerVersion(currentVersion: String, remoteTagOrVersion: String): Boolean {
        val curRaw = currentVersion.trim()
        val remRaw = remoteTagOrVersion.trim()
        val curCore = normalizeVersionName(curRaw)
        val remCore = normalizeVersionName(remRaw)
        if (curCore.isEmpty() || remCore.isEmpty()) return false

        val curParts = curCore.split('.').mapNotNull { it.toIntOrNull() }
        val remParts = remCore.split('.').mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(curParts.size, remParts.size)
        for (i in 0 until maxLen) {
            val c = curParts.getOrElse(i) { 0 }
            val r = remParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        val curPre = curRaw.contains('-')
        val remPre = remRaw.contains('-')
        return curPre && !remPre
    }

    fun unescapeHtml(raw: String): String {
        return raw
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&rarr;", "→")
            .replace("&nbsp;", " ")
    }

    fun formatReleaseNotes(rawNotes: String): List<String> {
        if (rawNotes.isBlank()) return emptyList()
        val unescaped = if (rawNotes.contains("&lt;") || rawNotes.contains("&gt;")) unescapeHtml(rawNotes) else rawNotes
        val normalized = unescaped
            .replace(Regex("(?i)<li[^>]*>"), "\n• ")
            .replace(Regex("(?i)</li>"), "\n")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|h[1-6]|div|ul|ol)>"), "\n")
            .replace(Regex("(?i)<(p|h[1-6]|div|ul|ol)[^>]*>"), "\n")
            .replace(htmlTagRegex, "")

        val results = mutableListOf<String>()
        var skipSection = false
        for (rawLine in normalized.lines()) {
            var line = unescapeHtml(rawLine).trim()
            if (line.isEmpty()) continue
            // Skip redundant install boilerplate section in compact UI notes
            val lowerCheck = line.lowercase(Locale.ROOT).trimStart('#', '*', ' ', '•', '-')
            if (lowerCheck.startsWith("how to update") || lowerCheck.startsWith("upgrading from")) {
                skipSection = true
                continue
            }
            if (skipSection && (line.startsWith("#") || lowerCheck.startsWith("what's"))) {
                skipSection = false
            }
            if (skipSection) continue

            // Skip top-level version heading that duplicates card header
            if (line.startsWith("## ") && lowerCheck.startsWith("studycortex pro")) continue
            if (lowerCheck == "what's new & fixed" || lowerCheck == "what's fixed & added") continue

            line = line
                .replace(Regex("^#{1,6}\\s+"), "")
                .replace(Regex("^[-*•]\\s+"), "")
                .replace(mdLinkRegex, "$1")
                .replace("**", "")
                .replace("__", "")
                .replace("`", "")
                .replace(multiSpaceRegex, " ")
                .trim()

            if (line.length >= 4) {
                results.add(line)
            }
        }
        return results.distinct().take(10)
    }

    fun parseReleaseJson(rawJson: String, currentVersion: String, source: String = "GitHub API"): ReleaseCheckOutcome {
        return try {
            val root = updateJson.parseToJsonElement(rawJson) as? JsonObject
                ?: return ReleaseCheckOutcome.Failed("Unexpected response from GitHub Releases.")
            if ((root["draft"] as? JsonPrimitive)?.booleanOrNull == true) {
                return ReleaseCheckOutcome.UpToDate(currentVersion)
            }
            val tagName = (root["tag_name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (tagName.isEmpty()) {
                return ReleaseCheckOutcome.Failed("Latest release is missing a version tag.")
            }
            val htmlUrl = (root["html_url"] as? JsonPrimitive)?.contentOrNull?.trim()
                ?.takeIf { it.startsWith("https://") }
                ?: RELEASES_PAGE_URL
            if (!isNewerVersion(currentVersion, tagName)) {
                return ReleaseCheckOutcome.UpToDate(tagName)
            }
            val assets = root["assets"] as? JsonArray ?: JsonArray(emptyList())
            val apkAsset = assets.mapNotNull { it as? JsonObject }.firstOrNull { asset ->
                val name = (asset["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                name.endsWith(".apk", ignoreCase = true)
            } ?: return ReleaseCheckOutcome.Failed(
                message = "Release $tagName does not contain an APK file yet.",
                fallbackUrl = htmlUrl
            )
            val apkName = (apkAsset["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val downloadUrl = (apkAsset["browser_download_url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (!downloadUrl.startsWith("https://")) {
                return ReleaseCheckOutcome.Failed("Invalid APK download URL.", htmlUrl)
            }
            val apkSize = (apkAsset["size"] as? JsonPrimitive)?.longOrNull ?: 0L
            val rawDigest = (apkAsset["digest"] as? JsonPrimitive)?.contentOrNull?.trim()
            val sha256 = rawDigest?.removePrefix("sha256:")?.takeIf { it.length == 64 }
            val title = (root["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().ifEmpty { "StudyCORTEX Pro $tagName" }
            val body = (root["body"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val publishedAt = (root["published_at"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val ver = normalizeVersionName(tagName).ifEmpty { tagName.removePrefix("v") }

            ReleaseCheckOutcome.UpdateAvailable(
                ReleaseInfo(
                    tagName = tagName,
                    versionName = ver,
                    releaseTitle = title,
                    notes = body,
                    formattedNotes = formatReleaseNotes(body),
                    publishedAt = publishedAt,
                    htmlUrl = htmlUrl,
                    apkName = apkName.ifEmpty { "StudyCORTEX-Pro-$tagName.apk" },
                    apkDownloadUrl = downloadUrl,
                    apkSizeBytes = apkSize,
                    sha256Digest = sha256,
                    source = source
                )
            )
        } catch (e: Exception) {
            ReleaseCheckOutcome.Failed("Could not parse update details: ${e.message ?: "Unknown error"}")
        }
    }

    fun parseExpandedAssetsHtml(html: String, tagName: String): ExpandedAssetParsed? {
        val hrefMatch = expandedApkHrefRegex.find(html) ?: return null
        val path = hrefMatch.groupValues[1]
        val apkName = path.substringAfterLast('/').ifBlank { "StudyCORTEX-Pro-$tagName.apk" }
        val shaMatch = expandedShaRegex.find(html)
        val timeMatch = expandedTimeRegex.find(html)
        return ExpandedAssetParsed(
            apkName = apkName,
            apkDownloadUrl = "https://github.com$path",
            sha256Digest = shaMatch?.groupValues?.getOrNull(1),
            publishedAt = timeMatch?.groupValues?.getOrNull(1).orEmpty()
        )
    }

    fun parseAtomEntryForTag(atomXml: String, targetTag: String?): AtomEntryParsed? {
        val entries = atomEntryRegex.findAll(atomXml).toList()
        if (entries.isEmpty()) return null
        val chosen = if (targetTag.isNullOrBlank()) {
            entries.first()
        } else {
            entries.firstOrNull { match ->
                val chunk = match.groupValues[1]
                val idTag = atomIdTagRegex.find(chunk)?.groupValues?.getOrNull(1).orEmpty()
                idTag.equals(targetTag, ignoreCase = true) ||
                    chunk.contains("/releases/tag/$targetTag\"", ignoreCase = true)
            } ?: return null
        }
        val body = chosen.groupValues[1]
        val title = atomTitleRegex.find(body)?.groupValues?.getOrNull(1)?.let { unescapeHtml(it).trim() }.orEmpty()
        val content = atomContentRegex.find(body)?.groupValues?.getOrNull(1)?.let { unescapeHtml(it).trim() }.orEmpty()
        return AtomEntryParsed(title = title, rawContentHtml = content)
    }

    fun parseLatestTagFromAtom(atomXml: String): String? {
        val firstEntry = atomEntryRegex.find(atomXml)?.groupValues?.getOrNull(1) ?: return null
        return atomIdTagRegex.find(firstEntry)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            ?: atomLinkHrefRegex.find(firstEntry)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    suspend fun checkLatestRelease(
        currentVersion: String = BuildConfig.VERSION_NAME,
        forceNoCache: Boolean = false,
        cachedEtag: String? = null,
        cachedJson: String? = null,
        onCacheUpdate: (suspend (etag: String?, json: String) -> Unit)? = null
    ): ReleaseCheckOutcome = withContext(Dispatchers.IO) {
        var primaryConn: HttpURLConnection? = null
        var primaryFailureReason: String? = null
        try {
            val url = if (forceNoCache) {
                "$LATEST_RELEASE_API_URL?t=${System.currentTimeMillis()}"
            } else {
                LATEST_RELEASE_API_URL
            }
            val headers = mutableMapOf<String, String>()
            if (forceNoCache) {
                headers["Cache-Control"] = "no-cache, no-store, max-age=0"
                headers["Pragma"] = "no-cache"
            } else if (!cachedEtag.isNullOrBlank() && !cachedJson.isNullOrBlank()) {
                headers["If-None-Match"] = cachedEtag
            }

            primaryConn = openHttpsWithRedirects(
                initialUrl = url,
                accept = "application/vnd.github+json",
                userAgent = "StudyCORTEX-Pro/$currentVersion",
                extraHeaders = headers
            )
            val code = primaryConn.responseCode
            when (code) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    if (!cachedJson.isNullOrBlank()) {
                        return@withContext parseReleaseJson(cachedJson, currentVersion, source = "GitHub API (Cached)")
                    }
                }
                in 200..299 -> {
                    val body = primaryConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val newEtag = primaryConn.getHeaderField("ETag")?.trim()
                    if (onCacheUpdate != null && body.isNotBlank()) {
                        try { onCacheUpdate(newEtag, body) } catch (_: Exception) {}
                    }
                    return@withContext parseReleaseJson(body, currentVersion, source = "GitHub API")
                }
                404 -> primaryFailureReason = "GitHub API returned HTTP 404."
                403, 429 -> primaryFailureReason = "GitHub API rate limit reached (HTTP $code)."
                else -> primaryFailureReason = "GitHub API returned HTTP $code."
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            primaryFailureReason = e.javaClass.simpleName
        } finally {
            primaryConn?.disconnect()
        }

        // Automatic Zero-Rate-Limit GitHub Web Fallback
        val fallback = checkViaGitHubWebFallback(currentVersion)
        if (fallback !is ReleaseCheckOutcome.Failed) {
            return@withContext fallback
        }
        val detail = primaryFailureReason?.let { " ($it)" }.orEmpty()
        ReleaseCheckOutcome.Failed(
            message = "Unable to check for updates right now$detail. Check your internet connection and retry.",
            fallbackUrl = RELEASES_PAGE_URL
        )
    }

    private suspend fun checkViaGitHubWebFallback(currentVersion: String): ReleaseCheckOutcome {
        return try {
            var latestTag: String? = null
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(LATEST_RELEASE_WEB_URL).openConnection() as HttpsURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "StudyCORTEX-Pro/$currentVersion")
                    setRequestProperty("Cache-Control", "no-cache")
                }
                val code = conn.responseCode
                if (code in 301..308) {
                    val loc = conn.getHeaderField("Location").orEmpty()
                    if (loc.contains("/releases/tag/")) {
                        latestTag = loc.substringAfter("/releases/tag/").substringBefore('?').substringBefore('#').trim()
                    }
                }
            } finally {
                conn?.disconnect()
            }

            // Secondary tag discovery from releases.atom if redirect was missing
            val atomXml = fetchSmallTextOrNull(RELEASES_ATOM_URL, currentVersion)
            if (latestTag.isNullOrBlank() && atomXml != null) {
                latestTag = parseLatestTagFromAtom(atomXml)
            }
            if (latestTag.isNullOrBlank()) {
                return ReleaseCheckOutcome.Failed("Could not detect latest GitHub release tag.")
            }
            if (!isNewerVersion(currentVersion, latestTag)) {
                return ReleaseCheckOutcome.UpToDate(latestTag)
            }

            val expandedUrl = "https://github.com/$REPO_OWNER/$REPO_NAME/releases/expanded_assets/$latestTag"
            val expandedHtml = fetchSmallTextOrNull(expandedUrl, currentVersion)
            val parsedAsset = expandedHtml?.let { parseExpandedAssetsHtml(it, latestTag) }
            val apkName = parsedAsset?.apkName ?: "StudyCORTEX-Pro-$latestTag.apk"
            val apkUrl = parsedAsset?.apkDownloadUrl
                ?: "https://github.com/$REPO_OWNER/$REPO_NAME/releases/download/$latestTag/$apkName"
            val sha256 = parsedAsset?.sha256Digest
            val publishedAt = parsedAsset?.publishedAt.orEmpty()

            val atomEntry = atomXml?.let { parseAtomEntryForTag(it, latestTag) }
            val title = atomEntry?.title?.takeIf { it.isNotBlank() } ?: "StudyCORTEX Pro $latestTag"
            val rawNotes = atomEntry?.rawContentHtml.orEmpty()
            val apkSize = fetchHeadContentLength(apkUrl, currentVersion)
            val ver = normalizeVersionName(latestTag).ifEmpty { latestTag.removePrefix("v") }

            ReleaseCheckOutcome.UpdateAvailable(
                ReleaseInfo(
                    tagName = latestTag,
                    versionName = ver,
                    releaseTitle = title,
                    notes = rawNotes,
                    formattedNotes = formatReleaseNotes(rawNotes),
                    publishedAt = publishedAt,
                    htmlUrl = "https://github.com/$REPO_OWNER/$REPO_NAME/releases/tag/$latestTag",
                    apkName = apkName,
                    apkDownloadUrl = apkUrl,
                    apkSizeBytes = apkSize,
                    sha256Digest = sha256,
                    source = "GitHub Web"
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            ReleaseCheckOutcome.Failed("GitHub fallback check failed (${e.javaClass.simpleName}).")
        }
    }

    private fun fetchSmallTextOrNull(url: String, currentVersion: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = openHttpsWithRedirects(
                initialUrl = url,
                accept = "text/html,application/atom+xml,application/xml;q=0.9,*/*;q=0.8",
                userAgent = "StudyCORTEX-Pro/$currentVersion"
            )
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchHeadContentLength(url: String, currentVersion: String): Long {
        var currentUrl = url
        repeat(MAX_REDIRECTS) {
            var conn: HttpURLConnection? = null
            try {
                if (!currentUrl.startsWith("https://")) return 0L
                conn = (URL(currentUrl).openConnection() as HttpsURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    requestMethod = "HEAD"
                    setRequestProperty("User-Agent", "StudyCORTEX-Pro/$currentVersion")
                }
                val code = conn.responseCode
                if (code in 301..308) {
                    val loc = conn.getHeaderField("Location")?.trim().orEmpty()
                    if (loc.isEmpty()) return 0L
                    currentUrl = if (loc.startsWith("https://")) loc else URL(URL(currentUrl), loc).toString()
                } else {
                    return if (code in 200..299) conn.contentLengthLong.coerceAtLeast(0L) else 0L
                }
            } catch (_: Exception) {
                return 0L
            } finally {
                conn?.disconnect()
            }
        }
        return 0L
    }

    fun updatesDir(context: Context): File =
        File(context.filesDir, "updates").apply { if (!exists()) mkdirs() }

    private fun safeApkFileName(apkName: String): String =
        apkName.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    private fun releaseMetaKey(release: ReleaseInfo): String =
        "${release.tagName}|${release.apkSizeBytes}|${release.sha256Digest.orEmpty()}"

    fun getPartialDownloadBytes(context: Context, release: ReleaseInfo): Long {
        val dir = updatesDir(context)
        val safeName = safeApkFileName(release.apkName)
        val partFile = File(dir, "$safeName.part")
        val metaFile = File(dir, "$safeName.part.meta")
        if (!partFile.exists() || !metaFile.exists()) return 0L
        val meta = try { metaFile.readText(Charsets.UTF_8).trim() } catch (_: Exception) { return 0L }
        if (meta != releaseMetaKey(release)) return 0L
        return partFile.length().coerceAtLeast(0L)
    }

    fun findVerifiedDownloadedApk(context: Context, release: ReleaseInfo): File? {
        val safeName = safeApkFileName(release.apkName)
        val target = File(updatesDir(context), safeName)
        if (!target.exists() || target.length() <= 0L) return null
        return if (verifyApkFile(context, target, release).isSuccess) target else null
    }

    fun verifyApkFile(context: Context, file: File, release: ReleaseInfo): Result<File> {
        if (!file.exists() || file.length() <= 0L) {
            return Result.failure(IllegalStateException("Downloaded APK file is missing or empty."))
        }
        if (release.apkSizeBytes > 0L && file.length() != release.apkSizeBytes) {
            return Result.failure(
                IllegalStateException("File size mismatch (${file.length()} / ${release.apkSizeBytes} bytes).")
            )
        }
        if (!hasZipMagicHeader(file)) {
            return Result.failure(IllegalStateException("Downloaded file is not a valid APK archive."))
        }
        if (!release.sha256Digest.isNullOrBlank()) {
            val actualHex = computeFileSha256(file)
            if (actualHex == null || !actualHex.equals(release.sha256Digest, ignoreCase = true)) {
                return Result.failure(IllegalStateException("APK SHA-256 verification failed. Please retry."))
            }
        }
        val archiveInfo = readArchivePackageInfo(context, file)
        if (archiveInfo != null) {
            if (archiveInfo.packageName != context.packageName) {
                return Result.failure(
                    IllegalStateException("APK package mismatch (${archiveInfo.packageName}).")
                )
            }
            val archiveCode = PackageInfoCompat.getLongVersionCode(archiveInfo)
            val installedCode = BuildConfig.VERSION_CODE.toLong()
            if (archiveCode < installedCode) {
                return Result.failure(
                    IllegalStateException("APK version ($archiveCode) is older than installed ($installedCode).")
                )
            }
        }
        if (!verifySigningCertificateMatch(context, file)) {
            return Result.failure(
                IllegalStateException("APK signing certificate does not match the installed app.")
            )
        }
        return Result.success(file)
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        release: ReleaseInfo,
        onProgress: (DownloadProgress) -> Unit,
        onVerifying: () -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val existing = findVerifiedDownloadedApk(context, release)
        if (existing != null) {
            onVerifying()
            return@withContext Result.success(existing)
        }

        val dir = updatesDir(context)
        val safeName = safeApkFileName(release.apkName)
        val targetFile = File(dir, safeName)
        val partFile = File(dir, "$safeName.part")
        val metaFile = File(dir, "$safeName.part.meta")
        val expectedMeta = releaseMetaKey(release)

        val currentMeta = if (metaFile.exists()) {
            try { metaFile.readText(Charsets.UTF_8).trim() } catch (_: Exception) { "" }
        } else ""
        if (currentMeta != expectedMeta) {
            if (partFile.exists()) partFile.delete()
            try { metaFile.writeText(expectedMeta, Charsets.UTF_8) } catch (_: Exception) {}
        }

        var lastError: Exception? = null
        for (attempt in 1..MAX_DOWNLOAD_ATTEMPTS) {
            var conn: HttpURLConnection? = null
            try {
                var resumeOffset = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L
                if (release.apkSizeBytes > 0L && resumeOffset == release.apkSizeBytes) {
                    break
                }
                if (release.apkSizeBytes > 0L && resumeOffset > release.apkSizeBytes) {
                    partFile.delete()
                    resumeOffset = 0L
                }

                val extraHeaders = mutableMapOf<String, String>()
                if (resumeOffset > 0L) {
                    extraHeaders["Range"] = "bytes=$resumeOffset-"
                }
                conn = openHttpsWithRedirects(
                    initialUrl = release.apkDownloadUrl,
                    accept = "application/octet-stream",
                    userAgent = "StudyCORTEX-Pro/${BuildConfig.VERSION_NAME}",
                    extraHeaders = extraHeaders
                )
                val code = conn.responseCode
                if (code == 416) {
                    // Range not satisfiable -> reset partial file and retry from 0
                    partFile.delete()
                    continue
                }
                if (code !in 200..299) {
                    throw IOException("Download failed (HTTP $code).")
                }

                val isPartialAppend = (code == HttpURLConnection.HTTP_PARTIAL && resumeOffset > 0L)
                val initialOffset = if (isPartialAppend) resumeOffset else 0L
                val totalExpected = when {
                    release.apkSizeBytes > 0L -> release.apkSizeBytes
                    isPartialAppend && conn.contentLengthLong > 0L -> initialOffset + conn.contentLengthLong
                    conn.contentLengthLong > 0L -> conn.contentLengthLong
                    else -> -1L
                }

                var downloaded = initialOffset
                val startTimeMs = System.currentTimeMillis()
                var bytesSinceStart = 0L
                var lastEmitMs = 0L

                onProgress(
                    DownloadProgress(
                        downloadedBytes = downloaded,
                        totalBytes = totalExpected,
                        percent = if (totalExpected > 0L) ((downloaded * 100L) / totalExpected).toInt().coerceIn(0, 99) else 0,
                        bytesPerSecond = 0L,
                        etaSeconds = null,
                        resumedFromBytes = initialOffset,
                        retryAttempt = attempt
                    )
                )

                conn.inputStream.use { input ->
                    FileOutputStream(partFile, isPartialAppend).use { output ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            bytesSinceStart += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS) {
                                lastEmitMs = now
                                val elapsedSec = ((now - startTimeMs).coerceAtLeast(1L)) / 1000.0
                                val speed = (bytesSinceStart / elapsedSec).toLong().coerceAtLeast(0L)
                                val eta = if (totalExpected > 0L && speed > 0L && downloaded < totalExpected) {
                                    (totalExpected - downloaded) / speed
                                } else null
                                val pct = if (totalExpected > 0L) {
                                    ((downloaded * 100L) / totalExpected).toInt().coerceIn(0, 99)
                                } else 0
                                onProgress(
                                    DownloadProgress(
                                        downloadedBytes = downloaded,
                                        totalBytes = totalExpected,
                                        percent = pct,
                                        bytesPerSecond = speed,
                                        etaSeconds = eta,
                                        resumedFromBytes = initialOffset,
                                        retryAttempt = attempt
                                    )
                                )
                            }
                        }
                        output.flush()
                        try { output.fd.sync() } catch (_: Exception) {}
                    }
                }
                lastError = null
                break
            } catch (ce: CancellationException) {
                // Keep .part & .part.meta intact so user can pause and resume later!
                throw ce
            } catch (e: IOException) {
                lastError = e
                if (attempt < MAX_DOWNLOAD_ATTEMPTS) {
                    val partialLen = if (partFile.exists()) partFile.length() else 0L
                    onProgress(
                        DownloadProgress(
                            downloadedBytes = partialLen,
                            totalBytes = release.apkSizeBytes,
                            percent = if (release.apkSizeBytes > 0L) ((partialLen * 100L) / release.apkSizeBytes).toInt().coerceIn(0, 99) else 0,
                            bytesPerSecond = 0L,
                            etaSeconds = null,
                            resumedFromBytes = partialLen,
                            retryAttempt = attempt + 1
                        )
                    )
                    delay(1500L * attempt)
                }
            } catch (e: Exception) {
                lastError = e
                break
            } finally {
                conn?.disconnect()
            }
        }

        if (lastError != null) {
            return@withContext Result.failure(lastError)
        }

        onVerifying()
        val verifyRes = verifyApkFile(context, partFile, release)
        if (verifyRes.isFailure) {
            partFile.delete()
            metaFile.delete()
            return@withContext verifyRes
        }

        if (targetFile.exists()) targetFile.delete()
        if (!partFile.renameTo(targetFile)) {
            partFile.copyTo(targetFile, overwrite = true)
            partFile.delete()
        }
        metaFile.delete()
        Result.success(targetFile)
    }

    fun installViaPackageInstallerSession(context: Context, apkFile: File): Result<Int> {
        return try {
            val pi = context.packageManager.packageInstaller
            // Clean up any stale abandoned sessions from earlier failed attempts
            try {
                pi.mySessions.forEach { info ->
                    try { pi.abandonSession(info.sessionId) } catch (_: Exception) {}
                }
            } catch (_: Exception) {}

            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                if (apkFile.length() > 0L) setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
            val sessionId = pi.createSession(params)
            val session = pi.openSession(sessionId)
            session.use { s ->
                s.openWrite("studycortex_update.apk", 0L, apkFile.length()).use { out ->
                    FileInputStream(apkFile).use { input ->
                        input.copyTo(out, bufferSize = 32 * 1024)
                    }
                    s.fsync(out)
                }
                val callbackIntent = Intent(context, UpdateInstallerReceiver::class.java).apply {
                    action = UpdateInstallerReceiver.ACTION_INSTALL_COMMIT
                    setPackage(context.packageName)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val sender = PendingIntent.getBroadcast(context, sessionId, callbackIntent, flags)
                s.commit(sender.intentSender)
            }
            Result.success(sessionId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun cleanupStaleApks(context: Context) {
        val dirs = listOf(File(context.filesDir, "updates"), File(context.cacheDir, "updates"))
        for (dir in dirs) {
            try {
                if (!dir.exists()) continue
                dir.listFiles()?.forEach { file ->
                    if (!file.isFile) return@forEach
                    when {
                        file.name.endsWith(".apk") -> {
                            val pkgVer = readArchiveVersionName(context, file)
                            val stillNewer = pkgVer != null && isNewerVersion(BuildConfig.VERSION_NAME, pkgVer)
                            if (!stillNewer) file.delete()
                        }
                        file.name.endsWith(".part.meta") -> {
                            val metaTag = try { file.readText(Charsets.UTF_8).substringBefore('|').trim() } catch (_: Exception) { "" }
                            val stillNewer = metaTag.isNotEmpty() && isNewerVersion(BuildConfig.VERSION_NAME, metaTag)
                            if (!stillNewer) {
                                val siblingPart = File(dir, file.name.removeSuffix(".meta"))
                                siblingPart.delete()
                                file.delete()
                            }
                        }
                        file.name.endsWith(".part") -> {
                            val meta = File(dir, "${file.name}.meta")
                            if (!meta.exists()) file.delete()
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun postUpdateReadyNotification(context: Context, release: ReleaseInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                UPDATES_CHANNEL_ID,
                "App Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications when a verified StudyCORTEX Pro update is ready to install"
            }
            nm.createNotificationChannel(ch)

            val tapIntent = PendingIntent.getActivity(
                context,
                922,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_OPEN_UPDATER, true)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(context, UPDATES_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("StudyCORTEX ${release.tagName} Ready")
                .setContentText("Verified update downloaded. Tap to install without losing any data.")
                .setContentIntent(tapIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            nm.notify(UPDATE_NOTIF_ID, notif)
        } catch (_: Exception) {}
    }

    fun canInstallPackages(context: Context): Boolean {
        return try {
            context.packageManager.canRequestPackageInstalls()
        } catch (_: Exception) {
            false
        }
    }

    fun buildAllowUnknownSourcesIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildInstallApkIntent(context: Context, apkFile: File): Intent =
        buildClassicInstallApkIntent(context, apkFile)

    fun buildClassicInstallApkIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun decodeCachedReleaseJson(rawJson: String, currentVersion: String): ReleaseInfo? {
        return (parseReleaseJson(rawJson, currentVersion, source = "Cached") as? ReleaseCheckOutcome.UpdateAvailable)?.release
    }

    private fun openHttpsWithRedirects(
        initialUrl: String,
        accept: String,
        userAgent: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            require(currentUrl.startsWith("https://")) { "Only HTTPS update URLs are allowed." }
            val conn = (URL(currentUrl).openConnection() as HttpsURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", userAgent)
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            if (code in 301..308) {
                val loc = conn.getHeaderField("Location")?.trim().orEmpty()
                conn.disconnect()
                if (loc.isEmpty()) error("Redirect without Location header.")
                currentUrl = if (loc.startsWith("https://")) loc else URL(URL(currentUrl), loc).toString()
            } else {
                return conn
            }
        }
        error("Too many redirects while contacting GitHub.")
    }

    private fun hasZipMagicHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                fis.read(header) == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun computeFileSha256(file: File): String? {
        return try {
            val md = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { fis ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val read = fis.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun verifySigningCertificateMatch(context: Context, apkFile: File): Boolean {
        return try {
            val installedDigests = getInstalledSigningDigests(context)
            val archiveDigests = getArchiveSigningDigests(context, apkFile)
            if (installedDigests.isEmpty() || archiveDigests.isEmpty()) return true
            installedDigests.any { it in archiveDigests }
        } catch (_: Exception) {
            true
        }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledSigningDigests(context: Context): Set<String> {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        }
        return extractCertDigests(info)
    }

    @Suppress("DEPRECATION")
    private fun getArchiveSigningDigests(context: Context, apkFile: File): Set<String> {
        val pm = context.packageManager
        val info: PackageInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
        }
        return if (info != null) extractCertDigests(info) else emptySet()
    }

    @Suppress("DEPRECATION")
    private fun extractCertDigests(info: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { si ->
                if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
            }
        } else {
            info.signatures
        } ?: return emptySet()
        return sigs.mapNotNull { sig ->
            try {
                val md = MessageDigest.getInstance("SHA-256")
                md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
            } catch (_: Exception) {
                null
            }
        }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun readArchivePackageInfo(context: Context, apkFile: File): PackageInfo? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readArchiveVersionName(context: Context, apkFile: File): String? =
        readArchivePackageInfo(context, apkFile)?.versionName
}
