package com.focusguard.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.service.UsageMonitorService
import com.focusguard.app.ui.components.TonalCard

private data class SelfCheckRow(
    val label: String,
    val detail: String,
    val ok: Boolean
)

@Composable
fun FullSelfCheckCard(container: AppContainer) {
    val context = LocalContext.current
    var results by remember { mutableStateOf<List<SelfCheckRow>>(emptyList()) }

    fun runCheck() {
        val perms = PermissionHelper.checkAll(context)
        val audio = container.headphoneMonitor.refreshState(enforceVolumeRules = false)
        val serviceRunning = UsageMonitorService.isRunning.value
        val capActive = container.headphoneMonitor.shouldClampNow(audio.isCallActive, audio.isHeadphonesConnected)
        results = listOf(
            SelfCheckRow("Usage Access", if (perms.hasUsageAccess) "Granted" else "Missing", perms.hasUsageAccess),
            SelfCheckRow("Display Over Apps", if (perms.hasOverlayPermission) "Granted" else "Missing", perms.hasOverlayPermission),
            SelfCheckRow("Notifications", if (perms.hasNotificationPermission) "Granted" else "Missing", perms.hasNotificationPermission),
            SelfCheckRow("Accessibility (Strict Vol Lock)", if (perms.hasAccessibilityEnabled) "Connected" else "Optional — off", perms.hasAccessibilityEnabled),
            SelfCheckRow("Battery Unrestricted", if (perms.hasBatteryExemption) "Exempt" else "Restricted (may kill service)", perms.hasBatteryExemption),
            SelfCheckRow(
                "Live Volume Cap",
                "${audio.deviceName} · ${audio.volumePercent}% (Cap ${container.headphoneMonitor.currentCapPercent}%)" +
                    if (capActive) " · Active" else " · Standby",
                capActive || audio.volumePercent <= container.headphoneMonitor.currentCapPercent
            ),
            SelfCheckRow("Background Monitor Service", if (serviceRunning) "Heartbeat live" else "Not running", serviceRunning)
        )
    }

    TonalCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("System Self-Check", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Verify permissions, live volume cap & background service",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = { runCheck() },
                modifier = Modifier.height(38.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("Run Check", maxLines = 1, softWrap = false)
            }
        }
        if (results.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            results.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = row.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = (if (row.ok) "✓ " else "! ") + row.detail,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (row.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
