package com.studycortex.pro.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.studycortex.pro.domain.model.ActiveMockSessionState
import com.studycortex.pro.domain.model.ActiveStudySessionState
import com.studycortex.pro.domain.model.SkippedTodayState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.studyCortexDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "studycortex_prefs"
)

data class ReminderPreferences(
    val enabled: Boolean = true,
    val hour: Int = 7,
    val minute: Int = 30
)

class AppPreferencesDataStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        val SKIPPED_TODAY_JSON = stringPreferencesKey("skipped_today_json")
        val ACTIVE_SESSION_JSON = stringPreferencesKey("active_session_json")
        val ACTIVE_MOCK_SESSION_JSON = stringPreferencesKey("active_mock_session_json")
        val SELECTED_HOME_EXAM_ID = stringPreferencesKey("selected_home_exam_id")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val SAF_BACKUP_FOLDER_URI = stringPreferencesKey("saf_backup_folder_uri")
        val LAST_VAULT_CHECKPOINT_MS = longPreferencesKey("last_vault_checkpoint_ms")
        val LAST_EXTERNAL_BACKUP_MS = longPreferencesKey("last_external_backup_ms")
        val LAST_OPEN_DATE = stringPreferencesKey("last_open_date")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val CACHED_RELEASE_ETAG = stringPreferencesKey("cached_release_etag")
        val CACHED_RELEASE_JSON = stringPreferencesKey("cached_release_json")
        val SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
    }

    val dailyGoalMinutesFlow: Flow<Int> = context.studyCortexDataStore.data.map { prefs ->
        (prefs[Keys.DAILY_GOAL_MINUTES] ?: 270).coerceIn(15, 1440)
    }

    val skippedTodayFlow: Flow<SkippedTodayState> = context.studyCortexDataStore.data.map { prefs ->
        val raw = prefs[Keys.SKIPPED_TODAY_JSON] ?: return@map SkippedTodayState()
        try { json.decodeFromString(SkippedTodayState.serializer(), raw) } catch (_: Exception) { SkippedTodayState() }
    }

    val activeSessionFlow: Flow<ActiveStudySessionState?> = context.studyCortexDataStore.data.map { prefs ->
        val raw = prefs[Keys.ACTIVE_SESSION_JSON] ?: return@map null
        if (raw.isBlank()) return@map null
        try { json.decodeFromString(ActiveStudySessionState.serializer(), raw) } catch (_: Exception) { null }
    }

    val activeMockSessionFlow: Flow<ActiveMockSessionState?> = context.studyCortexDataStore.data.map { prefs ->
        val raw = prefs[Keys.ACTIVE_MOCK_SESSION_JSON] ?: return@map null
        if (raw.isBlank()) return@map null
        try { json.decodeFromString(ActiveMockSessionState.serializer(), raw) } catch (_: Exception) { null }
    }

    val selectedHomeExamIdFlow: Flow<String> = context.studyCortexDataStore.data.map { prefs ->
        prefs[Keys.SELECTED_HOME_EXAM_ID] ?: ""
    }

    val reminderPrefsFlow: Flow<ReminderPreferences> = context.studyCortexDataStore.data.map { prefs ->
        ReminderPreferences(
            enabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
            hour = (prefs[Keys.REMINDER_HOUR] ?: 7).coerceIn(0, 23),
            minute = (prefs[Keys.REMINDER_MINUTE] ?: 30).coerceIn(0, 59)
        )
    }

    val safBackupFolderUriFlow: Flow<String?> = context.studyCortexDataStore.data.map { prefs ->
        prefs[Keys.SAF_BACKUP_FOLDER_URI]?.takeIf { it.isNotBlank() }
    }

    val lastVaultCheckpointMsFlow: Flow<Long> = context.studyCortexDataStore.data.map { prefs ->
        prefs[Keys.LAST_VAULT_CHECKPOINT_MS] ?: 0L
    }

    val lastExternalBackupMsFlow: Flow<Long> = context.studyCortexDataStore.data.map { prefs ->
        prefs[Keys.LAST_EXTERNAL_BACKUP_MS] ?: 0L
    }

    val autoCheckUpdatesFlow: Flow<Boolean> = context.studyCortexDataStore.data.map { prefs ->
        prefs[Keys.AUTO_CHECK_UPDATES] ?: true
    }

    val skippedUpdateTagFlow: Flow<String> = context.studyCortexDataStore.data.map { prefs ->
        prefs[Keys.SKIPPED_UPDATE_TAG] ?: ""
    }

    suspend fun getDailyGoalMinutes(): Int = dailyGoalMinutesFlow.first()
    suspend fun getSkippedToday(): SkippedTodayState = skippedTodayFlow.first()
    suspend fun getActiveSession(): ActiveStudySessionState? = activeSessionFlow.first()
    suspend fun getActiveMockSession(): ActiveMockSessionState? = activeMockSessionFlow.first()
    suspend fun getSelectedHomeExamId(): String = selectedHomeExamIdFlow.first()
    suspend fun getSafBackupFolderUri(): String? = safBackupFolderUriFlow.first()
    suspend fun getReminderPrefs(): ReminderPreferences = reminderPrefsFlow.first()
    suspend fun getLastOpenDate(): String = context.studyCortexDataStore.data.first()[Keys.LAST_OPEN_DATE] ?: ""
    suspend fun getLastUpdateCheckMs(): Long = context.studyCortexDataStore.data.first()[Keys.LAST_UPDATE_CHECK_MS] ?: 0L
    suspend fun getAutoCheckUpdates(): Boolean = autoCheckUpdatesFlow.first()
    suspend fun getCachedReleaseEtag(): String? = context.studyCortexDataStore.data.first()[Keys.CACHED_RELEASE_ETAG]?.takeIf { it.isNotBlank() }
    suspend fun getCachedReleaseJson(): String? = context.studyCortexDataStore.data.first()[Keys.CACHED_RELEASE_JSON]?.takeIf { it.isNotBlank() }
    suspend fun getSkippedUpdateTag(): String = skippedUpdateTagFlow.first()

    suspend fun setDailyGoalMinutes(minutes: Int) {
        context.studyCortexDataStore.edit { it[Keys.DAILY_GOAL_MINUTES] = minutes.coerceIn(15, 1440) }
    }

    suspend fun setSkippedToday(state: SkippedTodayState) {
        context.studyCortexDataStore.edit {
            it[Keys.SKIPPED_TODAY_JSON] = json.encodeToString(SkippedTodayState.serializer(), state)
        }
    }

    suspend fun setActiveSession(session: ActiveStudySessionState?) {
        context.studyCortexDataStore.edit {
            if (session == null) it.remove(Keys.ACTIVE_SESSION_JSON)
            else it[Keys.ACTIVE_SESSION_JSON] = json.encodeToString(ActiveStudySessionState.serializer(), session)
        }
    }

    suspend fun setActiveMockSession(session: ActiveMockSessionState?) {
        context.studyCortexDataStore.edit {
            if (session == null) it.remove(Keys.ACTIVE_MOCK_SESSION_JSON)
            else it[Keys.ACTIVE_MOCK_SESSION_JSON] = json.encodeToString(ActiveMockSessionState.serializer(), session)
        }
    }

    suspend fun setSelectedHomeExamId(id: String) {
        context.studyCortexDataStore.edit { it[Keys.SELECTED_HOME_EXAM_ID] = id }
    }

    suspend fun setReminderPrefs(enabled: Boolean, hour: Int, minute: Int) {
        context.studyCortexDataStore.edit {
            it[Keys.REMINDERS_ENABLED] = enabled
            it[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setSafBackupFolderUri(uri: String?) {
        context.studyCortexDataStore.edit {
            if (uri.isNullOrBlank()) it.remove(Keys.SAF_BACKUP_FOLDER_URI)
            else it[Keys.SAF_BACKUP_FOLDER_URI] = uri
        }
    }

    suspend fun setLastVaultCheckpointMs(epochMs: Long) {
        context.studyCortexDataStore.edit { it[Keys.LAST_VAULT_CHECKPOINT_MS] = epochMs }
    }

    suspend fun setLastExternalBackupMs(epochMs: Long) {
        context.studyCortexDataStore.edit { it[Keys.LAST_EXTERNAL_BACKUP_MS] = epochMs }
    }

    suspend fun setLastOpenDate(isoDate: String) {
        context.studyCortexDataStore.edit { it[Keys.LAST_OPEN_DATE] = isoDate }
    }

    suspend fun setLastUpdateCheckMs(epochMs: Long) {
        context.studyCortexDataStore.edit { it[Keys.LAST_UPDATE_CHECK_MS] = epochMs }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.studyCortexDataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setCachedRelease(etag: String?, jsonPayload: String?) {
        context.studyCortexDataStore.edit {
            if (etag.isNullOrBlank()) it.remove(Keys.CACHED_RELEASE_ETAG)
            else it[Keys.CACHED_RELEASE_ETAG] = etag
            if (jsonPayload.isNullOrBlank()) it.remove(Keys.CACHED_RELEASE_JSON)
            else it[Keys.CACHED_RELEASE_JSON] = jsonPayload
        }
    }

    suspend fun setSkippedUpdateTag(tag: String?) {
        context.studyCortexDataStore.edit {
            if (tag.isNullOrBlank()) it.remove(Keys.SKIPPED_UPDATE_TAG)
            else it[Keys.SKIPPED_UPDATE_TAG] = tag
        }
    }
}
