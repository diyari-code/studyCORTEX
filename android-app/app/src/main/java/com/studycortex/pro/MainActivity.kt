package com.studycortex.pro

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.studycortex.pro.service.StudyTimerForegroundService
import com.studycortex.pro.ui.navigation.StudyCortexAppShell
import com.studycortex.pro.ui.state.StudyCortexViewModel
import com.studycortex.pro.ui.theme.StudyCortexTheme

class MainActivity : ComponentActivity() {

    private val viewModel: StudyCortexViewModel by viewModels()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Graceful no-op if denied; in-app timer & UI continue seamlessly */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#0E1420")),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#0E1420"))
        )
        super.onCreate(savedInstanceState)

        handleTimerIntent(intent)

        setContent {
            StudyCortexTheme {
                StudyCortexAppShell(
                    vm = viewModel,
                    onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleTimerIntent(intent)
    }

    private fun handleTimerIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(StudyTimerForegroundService.EXTRA_COMPLETE_TIMER, false) == true) {
            intent.removeExtra(StudyTimerForegroundService.EXTRA_COMPLETE_TIMER)
            viewModel.openCompleteTimerSheet()
        }
        if (intent?.getBooleanExtra(com.studycortex.pro.data.update.AppUpdateManager.EXTRA_OPEN_UPDATER, false) == true) {
            intent.removeExtra(com.studycortex.pro.data.update.AppUpdateManager.EXTRA_OPEN_UPDATER)
            viewModel.openSettings()
        }
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
