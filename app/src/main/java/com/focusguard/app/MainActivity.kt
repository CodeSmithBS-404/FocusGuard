package com.focusguard.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.service.UsageMonitorService
import com.focusguard.app.ui.navigation.FocusGuardNavHost
import com.focusguard.app.ui.theme.FocusGuardTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val pendingDestination = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannels(this)
        handleIntent(intent)

        val container = (application as FocusGuardApplication).container

        setContent {
            val settings by container.preferencesRepository.settings
                .collectAsStateWithLifecycle(initialValue = null)

            val loadedSettings = settings
            val darkTheme = loadedSettings?.darkThemeEnabled ?: true

            LaunchedEffect(darkTheme) {
                val bar = (if (darkTheme) Color(0xFF0B0F14) else Color(0xFFF4F7F6)).toArgb()
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) SystemBarStyle.dark(bar) else SystemBarStyle.light(bar, bar),
                    navigationBarStyle = if (darkTheme) SystemBarStyle.dark(bar) else SystemBarStyle.light(bar, bar)
                )
            }

            FocusGuardTheme(darkTheme = darkTheme) {
                if (loadedSettings == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    LaunchedEffect(loadedSettings.onboardingCompleted, loadedSettings.monitorServiceEnabled) {
                        if (loadedSettings.onboardingCompleted &&
                            loadedSettings.monitorServiceEnabled &&
                            PermissionHelper.hasUsageAccess(this@MainActivity)
                        ) {
                            UsageMonitorService.start(this@MainActivity)
                        }
                    }

                    FocusGuardNavHost(
                        container = container,
                        onboardingCompleted = loadedSettings.onboardingCompleted,
                        pendingDestination = pendingDestination.value,
                        onDestinationConsumed = { pendingDestination.value = null }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val container = (application as FocusGuardApplication).container
        container.headphoneMonitor.start()
        container.headphoneMonitor.refreshState(enforceVolumeRules = false)
        lifecycleScope.launch {
            container.usageHistoryRepository.syncFromSystem()
            val settings = container.preferencesRepository.settings.first()
            if (settings.onboardingCompleted &&
                settings.monitorServiceEnabled &&
                PermissionHelper.hasUsageAccess(this@MainActivity)
            ) {
                UsageMonitorService.start(this@MainActivity)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val dest = intent?.getStringExtra(NotificationHelper.EXTRA_NAV_DESTINATION)
        if (!dest.isNullOrBlank()) {
            pendingDestination.value = dest
        }
    }
}
