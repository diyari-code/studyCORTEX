package com.studycortex.pro.ui.settings

import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.BuildConfig
import com.studycortex.pro.data.backup.BackupVaultManager
import com.studycortex.pro.data.backup.RestorePointInfo
import com.studycortex.pro.data.preferences.ReminderPreferences
import com.studycortex.pro.data.update.AppUpdateManager
import com.studycortex.pro.data.update.ReleaseInfo
import com.studycortex.pro.data.update.UpdateUiState
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexProgressBar
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.components.cortexTextFieldColors
import com.studycortex.pro.ui.state.VaultUiMeta
import com.studycortex.pro.ui.theme.CortexColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBackupSheet(
    appState: AppStateSnapshot,
    vaultMeta: VaultUiMeta,
    reminderPrefs: ReminderPreferences,
    restorePoints: List<RestorePointInfo>,
    updateUiState: UpdateUiState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: (ReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onRefreshRestorePoints: () -> Unit,
    onSaveDailyGoal: (Int) -> Unit,
    onPickSafFolder: () -> Unit,
    onClearSafFolder: () -> Unit,
    onBackupNow: () -> Unit,
    onExportJson: () -> Unit,
    onShareJson: () -> Unit,
    onImportJson: (mergeMode: Boolean) -> Unit,
    onRestorePoint: (RestorePointInfo) -> Unit,
    onUpdateReminders: (Boolean, Int, Int) -> Unit,
    onResetAllData: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var goalStr by remember(appState.settings.dailyGoalMinutes) {
        mutableStateOf(appState.settings.dailyGoalMinutes.toString())
    }
    var mergeImport by remember { mutableStateOf(true) }
    var showPoints by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { onRefreshRestorePoints() }

    val totalRecords = remember(appState) { BackupVaultManager.countSnapshotRecords(appState) }
    val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.ROOT) }
    val cpText = if (vaultMeta.lastCheckpointMs > 0L) timeFmt.format(Date(vaultMeta.lastCheckpointMs)) else "Pending first save"
    val extText = if (vaultMeta.lastExternalBackupMs > 0L) timeFmt.format(Date(vaultMeta.lastExternalBackupMs)) else "Not yet exported"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CortexColors.CardBg,
        contentColor = CortexColors.Text,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(CortexColors.BorderStrong)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Settings & Local Vault", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)

            // Built-in In-App Updater Card
            AppUpdatesCard(
                updateUiState = updateUiState,
                timeFmt = timeFmt,
                onCheckForUpdates = onCheckForUpdates,
                onDownloadUpdate = onDownloadUpdate,
                onCancelDownload = onCancelDownload,
                onInstallUpdate = onInstallUpdate,
                onOpenUrl = onOpenUrl
            )

            // Daily Goal
            CortexCard(bg = CortexColors.BgSubtle) {
                Text("DAILY STUDY GOAL (MINUTES)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = goalStr,
                        onValueChange = { goalStr = it.filter { ch -> ch.isDigit() } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = cortexTextFieldColors(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onSaveDailyGoal((goalStr.toIntOrNull() ?: 270).coerceIn(15, 1440)) },
                        colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(180, 270, 360).forEach { preset ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(CortexColors.Surface2)
                                .border(1.dp, CortexColors.BorderStrong, RoundedCornerShape(8.dp))
                                .clickable {
                                    goalStr = preset.toString()
                                    onSaveDailyGoal(preset)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text("${preset}m (${preset / 60}h${if (preset % 60 > 0) "30" else ""})", fontSize = 11.sp, color = CortexColors.TextSecondary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // 3-Layer Local Vault Health Card
            CortexCard(border = CortexColors.SuccessBorder, bg = CortexColors.BgSubtle) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = CortexColors.SuccessText, modifier = Modifier.size(18.dp))
                    Text("LOCAL VAULT — 100% OFFLINE", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.SuccessText)
                }
                Spacer(Modifier.height(6.dp))
                Text("SQLite Records: $totalRecords (11 indexed tables)", fontSize = 12.sp, color = CortexColors.Text)
                Text("Auto-Checkpoint (OS Cloud Safe): $cpText", fontSize = 11.5.sp, color = CortexColors.TextMuted)
                Text("Last External / SAF Backup: $extText", fontSize = 11.5.sp, color = CortexColors.TextMuted)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onBackupNow,
                        border = BorderStroke(1.dp, CortexColors.SuccessBorder),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.weight(1f).height(38.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text("Backup Now", color = CortexColors.SuccessText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onPickSafFolder,
                        border = BorderStroke(1.dp, CortexColors.PrimaryBorder),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.weight(1.2f).height(38.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = CortexColors.PrimaryText, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (vaultMeta.safFolderUri != null) "Change Folder" else "Auto Folder", color = CortexColors.PrimaryText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (vaultMeta.safFolderUri != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CortexTag("SAF Auto-Sync Active", TagStyle.SUCCESS)
                        TextButton(onClick = onClearSafFolder) {
                            Text("Clear", color = CortexColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                }
            }

            // Export / Share / Import (.json compatible with Web @27)
            CortexCard(bg = CortexColors.BgSubtle) {
                Text("PORTABLE JSON BACKUP (WEB @27 COMPATIBLE)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onExportJson,
                        colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(40.dp)
                    ) {
                        Text("Export .json", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onShareJson,
                        border = BorderStroke(1.dp, CortexColors.BorderStrong),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(40.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = CortexColors.TextSecondary, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share", color = CortexColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(true to "Smart Merge", false to "Replace All").forEach { (isMerge, label) ->
                        val active = mergeImport == isMerge
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) CortexColors.PrimaryLight else CortexColors.Surface2)
                                .border(1.dp, if (active) CortexColors.PrimaryBorder else CortexColors.Border, RoundedCornerShape(8.dp))
                                .clickable { mergeImport = isMerge }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (active) CortexColors.PrimaryText else CortexColors.TextMuted)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onImportJson(mergeImport) },
                    border = BorderStroke(1.dp, CortexColors.WarningBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = CortexColors.WarningText, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (mergeImport) "Import JSON (Smart Merge)" else "Import JSON (Replace All)",
                        color = CortexColors.WarningText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 7 Rolling Restore Points
            CortexCard(bg = CortexColors.BgSubtle) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { showPoints = !showPoints },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, tint = CortexColors.PrimaryText, modifier = Modifier.size(17.dp))
                        Text("ROLLING RESTORE POINTS (${restorePoints.size}/7)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextSecondary)
                    }
                    Icon(if (showPoints) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = CortexColors.TextMuted)
                }
                AnimatedVisibility(visible = showPoints) {
                    Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (restorePoints.isEmpty()) {
                            Text("No restore points created yet. Tap \"Backup Now\" above.", fontSize = 12.sp, color = CortexColors.TextMuted)
                        } else {
                            restorePoints.forEach { rp ->
                                val kb = (rp.sizeBytes / 1024L).coerceAtLeast(1L)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(CortexColors.Surface2)
                                        .border(1.dp, CortexColors.Border, RoundedCornerShape(9.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(timeFmt.format(Date(rp.epochMs)), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text)
                                        Text("${rp.label} • ${kb} KB", fontSize = 10.5.sp, color = CortexColors.TextMuted)
                                    }
                                    TextButton(onClick = { onRestorePoint(rp) }) {
                                        Text("Restore", color = CortexColors.PrimaryText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Daily Study Reminders
            CortexCard(bg = CortexColors.BgSubtle) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("DAILY STUDY REMINDERS", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted)
                        val hhmm = String.format(Locale.ROOT, "%02d:%02d", reminderPrefs.hour, reminderPrefs.minute)
                        Text(
                            if (reminderPrefs.enabled) "Scheduled at $hhmm (due revisions / exams ≤7d)" else "Disabled",
                            fontSize = 12.sp,
                            color = CortexColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = reminderPrefs.enabled,
                        onCheckedChange = { enabled -> onUpdateReminders(enabled, reminderPrefs.hour, reminderPrefs.minute) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = CortexColors.Primary)
                    )
                }
                if (reminderPrefs.enabled) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> onUpdateReminders(true, h, m) },
                                reminderPrefs.hour,
                                reminderPrefs.minute,
                                false
                            ).show()
                        },
                        border = BorderStroke(1.dp, CortexColors.BorderStrong),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.height(34.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                    ) {
                        Text("Change Reminder Time", color = CortexColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Danger Zone
            CortexCard(border = CortexColors.DangerBorder, bg = CortexColors.DangerBg) {
                Text("DANGER ZONE", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.DangerText)
                Spacer(Modifier.height(4.dp))
                Text("A pre-reset safety restore point is kept automatically, but export a .json backup first.", fontSize = 11.5.sp, color = CortexColors.TextSecondary)
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onResetAllData,
                    colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Danger),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Text("Reset All Local Data", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                }
            }
        }
    }
}

@Composable
private fun AppUpdatesCard(
    updateUiState: UpdateUiState,
    timeFmt: SimpleDateFormat,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: (ReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val hasUpdate = updateUiState is UpdateUiState.Available ||
        updateUiState is UpdateUiState.Downloading ||
        updateUiState is UpdateUiState.ReadyToInstall
    val border = when {
        hasUpdate -> CortexColors.PrimaryBorder
        updateUiState is UpdateUiState.Error -> CortexColors.WarningBorder
        else -> CortexColors.Border
    }

    CortexCard(border = border, bg = CortexColors.BgSubtle) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = CortexColors.PrimaryText, modifier = Modifier.size(18.dp))
                Text("APP UPDATES", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.PrimaryText)
            }
            CortexTag("v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", TagStyle.NEUTRAL)
        }
        Spacer(Modifier.height(6.dp))

        when (updateUiState) {
            is UpdateUiState.Idle -> {
                Text("Check GitHub Releases for new signed updates without losing any data.", fontSize = 11.5.sp, color = CortexColors.TextMuted)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onCheckForUpdates,
                        border = BorderStroke(1.dp, CortexColors.PrimaryBorder),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.weight(1f).height(38.dp)
                    ) {
                        Text("Check for Updates", color = CortexColors.PrimaryText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { onOpenUrl(AppUpdateManager.RELEASES_PAGE_URL) }) {
                        Text("GitHub", color = CortexColors.TextMuted, fontSize = 11.sp)
                    }
                }
            }
            is UpdateUiState.Checking -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = CortexColors.PrimaryText)
                    Text("Checking GitHub Releases...", fontSize = 12.sp, color = CortexColors.TextSecondary)
                }
            }
            is UpdateUiState.UpToDate -> {
                Text("You are on the latest version • Checked ${timeFmt.format(Date(updateUiState.checkedAtMs))}", fontSize = 11.5.sp, color = CortexColors.SuccessText, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onCheckForUpdates,
                    border = BorderStroke(1.dp, CortexColors.BorderStrong),
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier.height(34.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                ) {
                    Text("Check Again", color = CortexColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            is UpdateUiState.Available -> {
                val rel = updateUiState.release
                val sizeLabel = if (rel.apkSizeBytes > 0L) {
                    String.format(Locale.ROOT, "%.1f MB", rel.apkSizeBytes / (1024.0 * 1024.0))
                } else {
                    "APK"
                }
                CortexTag("UPDATE AVAILABLE: ${rel.tagName}", TagStyle.SUCCESS)
                Spacer(Modifier.height(4.dp))
                Text(rel.releaseTitle, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text)
                if (rel.notes.isNotBlank()) {
                    val snippet = rel.notes.lines().filter { it.isNotBlank() }.take(3).joinToString("\n")
                    Text(snippet, fontSize = 11.sp, color = CortexColors.TextMuted, maxLines = 3)
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onDownloadUpdate(rel) },
                        colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.weight(1f).height(40.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Download & Update ($sizeLabel)", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    TextButton(onClick = { onOpenUrl(rel.htmlUrl) }) {
                        Text("Notes", color = CortexColors.TextMuted, fontSize = 11.sp)
                    }
                }
            }
            is UpdateUiState.Downloading -> {
                Text("Downloading ${updateUiState.release.tagName}... ${updateUiState.percent}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CortexColors.PrimaryText)
                Spacer(Modifier.height(6.dp))
                CortexProgressBar(fraction = updateUiState.percent / 100f, color = CortexColors.Primary, height = 7.dp)
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = onCancelDownload) {
                    Text("Cancel Download", color = CortexColors.DangerText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
            is UpdateUiState.ReadyToInstall -> {
                Text("Verified ${updateUiState.release.tagName} APK is ready to install!", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CortexColors.SuccessText)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (updateUiState.needsInstallPermission) {
                        "Allow \"Install unknown apps\" once for StudyCORTEX Pro, then return to install."
                    } else {
                        "Your SQLite data and settings will be preserved automatically."
                    },
                    fontSize = 11.sp,
                    color = CortexColors.TextMuted
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onInstallUpdate,
                    colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Success),
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier.fillMaxWidth().height(40.dp)
                ) {
                    Text(
                        if (updateUiState.needsInstallPermission) "Allow Install Permission" else "Install Update Now",
                        color = CortexColors.Bg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            is UpdateUiState.Error -> {
                Text(updateUiState.message, fontSize = 11.5.sp, color = CortexColors.WarningText)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onCheckForUpdates,
                        border = BorderStroke(1.dp, CortexColors.PrimaryBorder),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.weight(1f).height(36.dp)
                    ) {
                        Text("Retry", color = CortexColors.PrimaryText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onOpenUrl(updateUiState.fallbackUrl) },
                        border = BorderStroke(1.dp, CortexColors.BorderStrong),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.weight(1f).height(36.dp)
                    ) {
                        Text("View on GitHub", color = CortexColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
