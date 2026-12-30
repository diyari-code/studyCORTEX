package com.studycortex.pro

import android.app.Application
import com.studycortex.pro.data.backup.BackupVaultManager
import com.studycortex.pro.data.local.MockTestDatabase
import com.studycortex.pro.data.local.StudyCortexDatabase
import com.studycortex.pro.data.preferences.AppPreferencesDataStore
import com.studycortex.pro.data.repository.StudyCortexRepository
import com.studycortex.pro.widget.StudyCortexGlanceWidget
import com.studycortex.pro.worker.DailyReminderWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ru.noties.jlatexmath.JLatexMathAndroid

class StudyCortexApplication : Application() {
    lateinit var database: StudyCortexDatabase
        private set
    lateinit var mockDatabase: MockTestDatabase
        private set
    lateinit var preferences: AppPreferencesDataStore
        private set
    lateinit var repository: StudyCortexRepository
        private set
    lateinit var backupVault: BackupVaultManager
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        runCatching { JLatexMathAndroid.init(this) }
        database = StudyCortexDatabase.getInstance(this)
        mockDatabase = MockTestDatabase.getInstance(this)
        preferences = AppPreferencesDataStore(this)
        repository = StudyCortexRepository(
            database = database,
            mockDatabase = mockDatabase,
            prefs = preferences,
            onDataMutated = {
                if (::backupVault.isInitialized) {
                    backupVault.scheduleCheckpoint()
                }
                StudyCortexGlanceWidget.refreshAll(this)
            }
        )
        backupVault = BackupVaultManager(
            context = this,
            repository = repository,
            prefs = preferences
        )

        appScope.launch {
            backupVault.recoverIfDatabaseEmpty()
            val reminderPrefs = preferences.getReminderPrefs()
            DailyReminderWorker.scheduleOrCancel(this@StudyCortexApplication, reminderPrefs)
        }
    }
}
