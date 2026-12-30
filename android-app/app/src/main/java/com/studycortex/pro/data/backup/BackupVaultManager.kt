package com.studycortex.pro.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.studycortex.pro.data.preferences.AppPreferencesDataStore
import com.studycortex.pro.data.repository.StudyCortexRepository
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.model.AppStateSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class RestorePointInfo(
    val fileName: String,
    val label: String,
    val epochMs: Long,
    val sizeBytes: Long
)

/**
 * 3-Layer Offline Backup Vault:
 * - Layer 1: Atomic internal JSON checkpoint (files/autobackup/studycortex_latest.json) for WAL-safe OS Auto-Backup.
 * - Layer 2a: 7 rolling internal restore points (files/restore_points/).
 * - Layer 2b: Optional persistable SAF auto-backup folder (DocumentFile).
 * - Layer 3: Manual Export/Share/Import (.json) compatible with Web App @27.
 */
class BackupVaultManager(
    private val context: Context,
    private val repository: StudyCortexRepository,
    private val prefs: AppPreferencesDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ioMutex = Mutex()
    private var debounceJob: Job? = null

    private val autoBackupDir: File
        get() = File(context.filesDir, "autobackup").apply { if (!exists()) mkdirs() }

    private val latestCheckpointFile: File
        get() = File(autoBackupDir, LATEST_CHECKPOINT_NAME)

    private val restorePointsDir: File
        get() = File(context.filesDir, "restore_points").apply { if (!exists()) mkdirs() }

    private val shareCacheDir: File
        get() = File(context.cacheDir, "backups").apply { if (!exists()) mkdirs() }

    fun scheduleCheckpoint(forceRestorePoint: Boolean = false) {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(DEBOUNCE_MS)
            writeCheckpointNow(forceRestorePoint = forceRestorePoint, reasonTag = "auto")
        }
    }

    suspend fun writeCheckpointNow(
        forceRestorePoint: Boolean = false,
        reasonTag: String = "manual"
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            ioMutex.withLock {
                val snapshot = repository.getSnapshot()
                val encoded = BackupJsonCodec.encode(snapshot)
                val now = System.currentTimeMillis()

                // Layer 1: Atomic temp-file write + rename
                val tmp = File(autoBackupDir, "$LATEST_CHECKPOINT_NAME.tmp")
                tmp.writeText(encoded, Charsets.UTF_8)
                if (!tmp.renameTo(latestCheckpointFile)) {
                    latestCheckpointFile.writeText(encoded, Charsets.UTF_8)
                    tmp.delete()
                }
                prefs.setLastVaultCheckpointMs(now)

                // Layer 2a: 7 rolling restore points (coalesced within 5 min unless forced)
                val existing = listRestorePointsLocked()
                val newestMs = existing.firstOrNull()?.epochMs ?: 0L
                if (forceRestorePoint || (now - newestMs) >= RESTORE_POINT_MIN_INTERVAL_MS || existing.isEmpty()) {
                    val safeTag = reasonTag.replace(Regex("[^a-zA-Z0-9_-]"), "").ifEmpty { "auto" }
                    val rpFile = File(restorePointsDir, "restore_${now}_$safeTag.json")
                    rpFile.writeText(encoded, Charsets.UTF_8)
                    pruneRestorePointsLocked()
                }

                // Layer 2b: Optional SAF external auto-backup folder
                val safOk = writeToSafFolderIfConfigured(encoded, now)
                safOk
            }
        }
    }

    private suspend fun writeToSafFolderIfConfigured(encodedJson: String, nowMs: Long): Boolean {
        val uriStr = prefs.getSafBackupFolderUri() ?: return false
        return try {
            val treeUri = Uri.parse(uriStr)
            val hasPersistedWrite = context.contentResolver.persistedUriPermissions.any {
                it.uri == treeUri && it.isWritePermission
            }
            if (!hasPersistedWrite) {
                prefs.setSafBackupFolderUri(null)
                return false
            }
            val tree = DocumentFile.fromTreeUri(context, treeUri)
            if (tree == null || !tree.exists() || !tree.canWrite()) {
                return false
            }
            val existing = tree.findFile(SAF_LATEST_NAME)
                ?: tree.listFiles().firstOrNull {
                    it.name == SAF_LATEST_NAME || it.name == "$SAF_LATEST_NAME.json"
                }
            val target = existing ?: tree.createFile("application/json", SAF_LATEST_NAME) ?: return false
            val ok = writeBytesSafely(target.uri, encodedJson.toByteArray(Charsets.UTF_8))
            if (!ok) return false
            prefs.setLastExternalBackupMs(nowMs)
            true
        } catch (_: SecurityException) {
            // Permission revoked externally — clear saved folder gracefully
            prefs.setSafBackupFolderUri(null)
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun writeBytesSafely(uri: Uri, bytes: ByteArray): Boolean {
        // Android 11+ Scoped Storage providers can reject "wt"; truncate explicitly via ParcelFileDescriptor first.
        try {
            val pfd = try {
                context.contentResolver.openFileDescriptor(uri, "rw")
            } catch (_: Exception) {
                context.contentResolver.openFileDescriptor(uri, "w")
            }
            if (pfd != null) {
                pfd.use { descriptor ->
                    java.io.FileOutputStream(descriptor.fileDescriptor).use { fos ->
                        try { fos.channel.truncate(0L) } catch (_: Exception) {}
                        fos.write(bytes)
                        fos.flush()
                        try { descriptor.fileDescriptor.sync() } catch (_: Exception) {}
                    }
                }
                return true
            }
        } catch (_: Exception) {
            // Fall through to openOutputStream for virtual document providers
        }
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
                true
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    suspend fun recoverIfDatabaseEmpty(): Boolean = withContext(Dispatchers.IO) {
        try {
            if (!repository.isDatabaseEmpty()) return@withContext false
            if (!latestCheckpointFile.exists()) return@withContext false
            val raw = latestCheckpointFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return@withContext false
            val parsed = BackupJsonCodec.decodeLenient(raw)
            val total = countSnapshotRecords(parsed)
            if (total == 0) return@withContext false
            repository.replaceAllData(parsed)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun listRestorePoints(): List<RestorePointInfo> = withContext(Dispatchers.IO) {
        ioMutex.withLock { listRestorePointsLocked() }
    }

    private fun listRestorePointsLocked(): List<RestorePointInfo> {
        val files = restorePointsDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }.orEmpty()
        return files.map { file ->
            val parts = file.nameWithoutExtension.split("_")
            val epoch = parts.getOrNull(1)?.toLongOrNull() ?: file.lastModified()
            val tag = parts.getOrNull(2)?.uppercase() ?: "AUTO"
            RestorePointInfo(
                fileName = file.name,
                label = tag,
                epochMs = epoch,
                sizeBytes = file.length()
            )
        }.sortedByDescending { it.epochMs }
    }

    private fun pruneRestorePointsLocked() {
        val sorted = listRestorePointsLocked()
        if (sorted.size > MAX_RESTORE_POINTS) {
            sorted.drop(MAX_RESTORE_POINTS).forEach { rp ->
                File(restorePointsDir, rp.fileName).delete()
            }
        }
    }

    suspend fun restoreFromPoint(fileName: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(restorePointsDir, fileName)
            require(file.exists() && file.canonicalPath.startsWith(restorePointsDir.canonicalPath)) {
                "Restore point file not found."
            }
            val raw = file.readText(Charsets.UTF_8)
            val parsed = BackupJsonCodec.decodeLenient(raw)
            // Keep safety point of current state before restoring
            writeSafetyPointInternal("pre_restore")
            repository.replaceAllData(parsed)
            writeCheckpointNow(forceRestorePoint = false, reasonTag = "restored")
            countSnapshotRecords(parsed)
        }
    }

    private suspend fun writeSafetyPointInternal(tag: String) {
        try {
            val cur = repository.getSnapshot()
            if (countSnapshotRecords(cur) == 0) return
            val encoded = BackupJsonCodec.encode(cur)
            val now = System.currentTimeMillis()
            File(restorePointsDir, "restore_${now}_$tag.json").writeText(encoded, Charsets.UTF_8)
            ioMutex.withLock { pruneRestorePointsLocked() }
        } catch (_: Exception) {}
    }

    suspend fun exportToUri(uri: Uri): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = BackupJsonCodec.encode(repository.getSnapshot())
            val bytes = encoded.toByteArray(Charsets.UTF_8)
            if (!writeBytesSafely(uri, bytes)) {
                error("Could not open destination file for writing.")
            }
            prefs.setLastExternalBackupMs(System.currentTimeMillis())
            bytes.size.toLong()
        }
    }

    suspend fun createShareIntent(): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val todayStr = NormalizationEngine.formatLocalDate()
            val encoded = BackupJsonCodec.encode(repository.getSnapshot())
            val shareFile = File(shareCacheDir, "StudyCORTEX_Backup_$todayStr.json")
            shareFile.writeText(encoded, Charsets.UTF_8)
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                shareFile
            )
            prefs.setLastExternalBackupMs(System.currentTimeMillis())
            Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "StudyCORTEX Backup ($todayStr)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    suspend fun importFromUri(uri: Uri, mergeWithExisting: Boolean): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Could not read selected backup file.")
            require(raw.isNotBlank()) { "Selected JSON file is empty." }
            writeSafetyPointInternal("pre_import")
            val imported = repository.importBackupJson(raw, mergeWithExisting = mergeWithExisting)
            writeCheckpointNow(forceRestorePoint = false, reasonTag = if (mergeWithExisting) "merged" else "imported")
            countSnapshotRecords(imported)
        }
    }

    suspend fun createPreResetSafetyPoint() {
        withContext(Dispatchers.IO) {
            writeSafetyPointInternal("pre_reset")
        }
    }

    companion object {
        const val LATEST_CHECKPOINT_NAME = "studycortex_latest.json"
        const val SAF_LATEST_NAME = "studycortex_autobackup_latest.json"
        private const val DEBOUNCE_MS = 1500L
        private const val RESTORE_POINT_MIN_INTERVAL_MS = 5L * 60L * 1000L
        private const val MAX_RESTORE_POINTS = 7

        fun countSnapshotRecords(s: AppStateSnapshot): Int {
            return s.syllabus.size + s.sessions.size + s.plannedSessions.size +
                s.problems.size + s.revisions.size + s.mistakes.size +
                s.doubts.size + s.backlog.size + s.tests.size + s.exams.size + s.goals.size +
                s.mockTests.size + s.mockAttempts.size
        }
    }
}
