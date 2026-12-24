package com.focusguard.app.ui.guard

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusguard.app.core.prefs.GuardSettings
import com.focusguard.app.data.local.entity.AppRecoveryPlanEntity
import com.focusguard.app.domain.recovery.AddictionRecoveryEngine
import com.focusguard.app.domain.recovery.RecoveryPace
import com.focusguard.app.domain.recovery.RecoveryStage
import com.focusguard.app.ui.components.TonalCard
import com.focusguard.app.ui.theme.TabularNumeralStyle

@Composable
fun AdaptiveDetoxPlanCard(
    settings: GuardSettings,
    plans: List<AppRecoveryPlanEntity>,
    isRecalculating: Boolean,
    onToggleMaster: (Boolean) -> Unit,
    onSelectPace: (RecoveryPace) -> Unit,
    onSelectStage: (Int) -> Unit,
    onRecalculateBaseline: () -> Unit,
    onToggleSpeedBump: (Boolean) -> Unit,
    onToggleTrafficCaps: (Boolean) -> Unit,
    onToggleDimVeil: (Boolean) -> Unit,
    onToggleIntentionCheck: (Boolean) -> Unit
) {
    val activePace = runCatching { RecoveryPace.valueOf(settings.detoxPaceName) }
        .getOrDefault(RecoveryPace.BALANCED)
    val paceBadgeText = when (activePace) {
        RecoveryPace.GENTLE -> "Gentle -8%/wk"
        RecoveryPace.BALANCED -> "Balanced -12%/wk"
        RecoveryPace.FOCUSED -> "Focused -18%/wk"
    }
    val currentStageLevel = plans.maxOfOrNull { it.stageLevel }?.coerceIn(1, 5) ?: 1
    val activeStage = RecoveryStage.fromLevel(currentStageLevel)
    val isEnabled = settings.adaptiveDetoxEnabled && !settings.detoxTaperingPaused

    val stageLabels = listOf(
        1 to "Aware",
        2 to "Pause",
        3 to "Traffic",
        4 to "Rewire",
        5 to "Master"
    )

    TonalCard(
        cornerRadius = 24.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        borderColor = if (isEnabled) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        }
    ) {
        // Header + Master Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.SelfImprovement,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Adaptive Detox Plan",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .padding(top = 3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isEnabled) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (isEnabled) "Stage ${activeStage.level} · $paceBadgeText" else "Tapering Paused",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = if (isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            com.focusguard.app.ui.components.FocusSwitch(
                checked = isEnabled,
                onCheckedChange = onToggleMaster
            )
        }

        Spacer(Modifier.height(14.dp))

        // Visual 5-Stage Toughness Ladder
        Text(
            text = "Toughness Ladder",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            stageLabels.forEach { (level, label) ->
                val isCurrent = level == currentStageLevel
                val isPassed = level < currentStageLevel
                val bg = when {
                    isCurrent -> MaterialTheme.colorScheme.primary
                    isPassed -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                }
                val fg = when {
                    isCurrent -> MaterialTheme.colorScheme.onPrimary
                    isPassed -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .clickable { onSelectStage(level) }
                        .padding(vertical = 7.dp, horizontal = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$level",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle).copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = fg,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = fg,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = activeStage.summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(14.dp))

        // Pace Picker Chips
        Text(
            text = "Weekly Tapering Pace",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                RecoveryPace.GENTLE to "Gentle (-8%)",
                RecoveryPace.BALANCED to "Balanced (-12%)",
                RecoveryPace.FOCUSED to "Focused (-18%)"
            ).forEach { (pace, shortLabel) ->
                val selected = activePace == pace
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectPace(pace) }
                        .padding(horizontal = 4.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 7-Day Baseline & Live Tapering Summary
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "7-Day Baseline & Caps",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            OutlinedButton(
                onClick = onRecalculateBaseline,
                enabled = !isRecalculating,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                if (isRecalculating) {
                    CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    "Recalculate",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        if (plans.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(12.dp)
            ) {
                Text(
                    text = "Track distraction apps below, then tap Recalculate to build an achievable 90%-of-baseline detox plan from Android history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                plans.take(4).forEach { plan ->
                    val dropPct = AddictionRecoveryEngine.computeReductionPercent(
                        plan.baselineDailyMinutes, plan.currentDailyMinutesCap
                    ).coerceAtLeast(0)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = plan.appName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${plan.baselineDailyMinutes}m baseline → ${plan.currentDailyMinutesCap}m cap · ${plan.currentDailyOpensCap} opens/day",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle).copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (dropPct > 0) "−$dropPct%" else "Base",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle).copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Integrated Friction Toggles
        Text(
            text = "Integrated Friction Controls",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        DetoxFrictionRow(
            icon = Icons.Rounded.HourglassTop,
            title = "Pre-Open Speed Bump",
            subtitle = "3–8s breathing pause when launching tracked apps",
            checked = settings.preOpenSpeedBumpEnabled,
            onCheckedChange = onToggleSpeedBump
        )
        Spacer(Modifier.height(6.dp))
        DetoxFrictionRow(
            icon = Icons.Rounded.SwapVert,
            title = "Daily Open / Traffic Caps",
            subtitle = "Limits how many times per day an app can open",
            checked = settings.dailyOpenTrafficCapEnabled,
            onCheckedChange = onToggleTrafficCaps
        )
        Spacer(Modifier.height(6.dp))
        DetoxFrictionRow(
            icon = Icons.Rounded.BrightnessMedium,
            title = "Low-Stimulation Dim Veil",
            subtitle = "Dims distraction apps once ≥70% daily cap is used",
            checked = settings.dopamineVeilEnabled,
            onCheckedChange = onToggleDimVeil
        )
        Spacer(Modifier.height(6.dp))
        DetoxFrictionRow(
            icon = Icons.Rounded.Psychology,
            title = "Intention & Trigger Check",
            subtitle = "Logs Bored / Stressed / Procrastinating / Habit",
            checked = settings.intentionTriggerCheckEnabled,
            onCheckedChange = onToggleIntentionCheck
        )
    }
}

@Composable
private fun DetoxFrictionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
        Spacer(Modifier.width(6.dp))
        com.focusguard.app.ui.components.FocusSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
