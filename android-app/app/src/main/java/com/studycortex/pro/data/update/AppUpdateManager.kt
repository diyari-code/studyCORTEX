package com.studycortex.pro.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.studycortex.pro.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val notes: String,
    val htmlUrl: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val sha256Digest: String?
)

sealed class ReleaseCheckOutcome {
    data class UpdateAvailable(val release: ReleaseInfo) : ReleaseCheckOutcome()
    data class UpToDate(val latestTag: String) : ReleaseCheckOutcome()
    data class Failed(val message: String, val fallbackUrl: String = AppUpdateManager.RELEASES_PAGE_URL) : ReleaseCheckOutcome()
}

sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data object Checking : UpdateUiState()
    data class UpToDate(val checkedAtMs: Long) : UpdateUiState()
    data class Available(val release: ReleaseInfo) : UpdateUiState()
    data class Downloading(val release: ReleaseInfo, val percent: Int) : UpdateUiState()
    data class ReadyToInstall(
        val release: ReleaseInfo,
        val apkFile: File,
        val needsInstallPermission: Boolean
    ) : UpdateUiState()
    data class Error(val message: String, val fallbackUrl: String = AppUpdateManager.RELEASES_PAGE_URL) : UpdateUiState()
}

object AppUpdateManager {

    const val REPO_OWNER = "diyari-code"
    const val REPO_NAME = "studyCORTEX"
    const val LATEST_RELEASE_API_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/$REPO_OWNER/$REPO_NAME/releases"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 25_000
    private const val MAX_REDIRECTS = 5
    const val AUTO_CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L

    private val versionCoreRegex = Regex("^[vV]?([0-9]+(?:\\.[0-9]+)*)")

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
        // Same numeric core: treat non-prerelease remote as newer than prerelease current (e.g. 1.1.0-rc1 -> 1.1.0)
        val curPre = curRaw.contains('-')
        val remPre = remRaw.contains('-')
        return curPre && !remPre
    }

    fun parseReleaseJson(rawJson: String, currentVersion: String): ReleaseCheckOutcome {
        return try {
            val root = Json.parseToJsonElement(rawJson) as? JsonObject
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
            val ver = normalizeVersionName(tagName).ifEmpty { tagName.removePrefix("v") }

            ReleaseCheckOutcome.UpdateAvailable(
                ReleaseInfo(
                    tagName = tagName,
                    versionName = ver,
                    releaseTitle = title,
                    notes = body,
                    htmlUrl = htmlUrl,
                    apkName = apkName.ifEmpty { "StudyCORTEX-Pro-$tagName.apk" },
                    apkDownloadUrl = downloadUrl,
                    apkSizeBytes = apkSize,
                    sha256Digest = sha256
                )
            )
        } catch (e: Exception) {
            ReleaseCheckOutcome.Failed("Could not parse update details: ${e.message ?: "Unknown error"}")
        }
    }

    suspend fun checkLatestRelease(currentVersion: String = BuildConfig.VERSION_NAME): ReleaseCheckOutcome =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = openHttpsWithRedirects(
                    initialUrl = LATEST_RELEASE_API_URL,
                    accept = "application/vnd.github+json",
                    userAgent = "StudyCORTEX-Pro/$currentVersion"
                )
                val code = conn.responseCode
                if (code !in 200..299) {
                    val hint = when (code) {
                        404 -> "No published GitHub release found yet."
                        403, 429 -> "GitHub API rate limit reached. Try again later."
                        else -> "GitHub returned HTTP $code."
                    }
                    return@withContext ReleaseCheckOutcome.Failed(hint)
                }
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseReleaseJson(body, currentVersion)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                ReleaseCheckOutcome.Failed("Offline or unable to reach GitHub (${e.javaClass.simpleName}).")
            } finally {
                conn?.disconnect()
            }
        }

    suspend fun downloadAndVerifyApk(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { if (!exists()) mkdirs() }
        val safeName = release.apkName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val targetFile = File(updatesDir, safeName)
        val partFile = File(updatesDir, "$safeName.part")
        var conn: HttpURLConnection? = null
        try {
            if (partFile.exists()) partFile.delete()
            conn = openHttpsWithRedirects(
                initialUrl = release.apkDownloadUrl,
                accept = "application/octet-stream",
                userAgent = "StudyCORTEX-Pro/${BuildConfig.VERSION_NAME}"
            )
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Download failed (HTTP $code).")
            }
            val totalExpected = when {
                release.apkSizeBytes > 0L -> release.apkSizeBytes
                conn.contentLengthLong > 0L -> conn.contentLengthLong
                else -> -1L
            }
            val sha = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastPercent = -1
            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        sha.update(buf, 0, read)
                        downloaded += read
                        if (totalExpected > 0L) {
                            val pct = ((downloaded * 100L) / totalExpected).toInt().coerceIn(0, 99)
                            if (pct != lastPercent) {
                                lastPercent = pct
                                onProgress(pct)
                            }
                        }
                    }
                    output.flush()
                    try { output.fd.sync() } catch (_: Exception) {}
                }
            }

            if (release.apkSizeBytes > 0L && downloaded != release.apkSizeBytes) {
                partFile.delete()
                error("Downloaded file size mismatch ($downloaded / ${release.apkSizeBytes} bytes).")
            }
            if (!hasZipMagicHeader(partFile)) {
                partFile.delete()
                error("Downloaded file is not a valid APK archive.")
            }
            if (release.sha256Digest != null) {
                val actualHex = sha.digest().joinToString("") { "%02x".format(it) }
                if (!actualHex.equals(release.sha256Digest, ignoreCase = true)) {
                    partFile.delete()
                    error("APK checksum verification failed. Please retry.")
                }
            }
            val pkgName = readArchivePackageName(context, partFile)
            if (pkgName != null && pkgName != context.packageName) {
                partFile.delete()
                error("Downloaded APK package mismatch ($pkgName).")
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            onProgress(100)
            Result.success(targetFile)
        } catch (ce: CancellationException) {
            partFile.delete()
            throw ce
        } catch (e: Exception) {
            partFile.delete()
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    fun cleanupStaleApks(context: Context) {
        try {
            val dir = File(context.cacheDir, "updates")
            if (!dir.exists()) return
            dir.listFiles()?.forEach { file ->
                if (file.isFile && (file.name.endsWith(".part") || file.name.endsWith(".apk"))) {
                    val pkgVer = if (file.name.endsWith(".apk")) readArchiveVersionName(context, file) else null
                    val stillNewer = pkgVer != null && isNewerVersion(BuildConfig.VERSION_NAME, pkgVer)
                    if (!stillNewer) {
                        file.delete()
                    }
                }
            }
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

    fun buildInstallApkIntent(context: Context, apkFile: File): Intent {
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

    private fun openHttpsWithRedirects(
        initialUrl: String,
        accept: String,
        userAgent: String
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

    @Suppress("DEPRECATION")
    private fun readArchivePackageName(context: Context, apkFile: File): String? {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            info?.packageName
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun readArchiveVersionName(context: Context, apkFile: File): String? {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            info?.versionName
        } catch (_: Exception) {
            null
        }
    }
}
