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
            val surfaceMode = loadedSettings?.surfaceMode ?: com.focusguard.app.core.prefs.SurfaceMode.DARK
            val accent = loadedSettings?.themeAccent ?: com.focusguard.app.core.prefs.ThemeAccent.BOTANICAL_SAGE
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val darkTheme = when (surfaceMode) {
                com.focusguard.app.core.prefs.SurfaceMode.FOLLOW_SYSTEM -> systemDark
                com.focusguard.app.core.prefs.SurfaceMode.LIGHT -> false
                com.focusguard.app.core.prefs.SurfaceMode.DARK,
                com.focusguard.app.core.prefs.SurfaceMode.AMOLED_BLACK -> true
            }

            LaunchedEffect(surfaceMode, accent, systemDark) {
                val bar = when {
                    !darkTheme -> Color(0xFFF6F7F4)
                    surfaceMode == com.focusguard.app.core.prefs.SurfaceMode.AMOLED_BLACK -> Color(0xFF000000)
                    accent == com.focusguard.app.core.prefs.ThemeAccent.NORDIC_SLATE -> Color(0xFF0F1317)
                    accent == com.focusguard.app.core.prefs.ThemeAccent.WARM_CLAY_SAND -> Color(0xFF15110F)
                    accent == com.focusguard.app.core.prefs.ThemeAccent.FOREST_MOSS -> Color(0xFF0E130F)
                    accent == com.focusguard.app.core.prefs.ThemeAccent.TWILIGHT_LAVENDER -> Color(0xFF111116)
                    else -> Color(0xFF101412)
                }.toArgb()
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) SystemBarStyle.dark(bar) else SystemBarStyle.light(bar, bar),
                    navigationBarStyle = if (darkTheme) SystemBarStyle.dark(bar) else SystemBarStyle.light(bar, bar)
                )
            }

            FocusGuardTheme(surfaceMode = surfaceMode, accent = accent) {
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
