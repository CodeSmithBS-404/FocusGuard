package com.focusguard.app.ui.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusguard.app.ui.components.TonalCard
import com.focusguard.app.ui.home.HomeDashboardState
import com.focusguard.app.ui.theme.TabularNumeralStyle
import java.util.Locale

@Composable
fun WeeklyProgressReportCard(state: HomeDashboardState) {
    val focusMinutesWeek = state.weeklyBars.sumOf { it.studyMinutes }
    val focusHoursLabel = if (focusMinutesWeek >= 60) {
        String.format(Locale.getDefault(), "%.1fh", focusMinutesWeek / 60f)
    } else {
        "${focusMinutesWeek}m"
    }
    val totalEarMin = state.earSafeMinutesWeek + state.earCautionMinutesWeek + state.earDangerMinutesWeek
    val earSafetyPct = if (totalEarMin > 0) {
        ((state.earSafeMinutesWeek * 100f) / totalEarMin).toInt().coerceIn(0, 100)
    } else 100
    val topApp = state.topDistractionApps.firstOrNull()?.appName ?: "None"

    TonalCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "WEEKLY PROGRESS REPORT",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = "${String.format(Locale.getDefault(), "%.1f", state.estimatedHoursReclaimed)}h reclaimed",
                    style = MaterialTheme.typography.titleLarge.merge(TabularNumeralStyle),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Text(
                text = "Ear Safe $earSafetyPct%",
                style = MaterialTheme.typography.labelMedium.merge(TabularNumeralStyle),
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReportMetricChip("Focus", focusHoursLabel, Modifier.weight(1f))
            ReportMetricChip("Urges Beat", "${state.totalUrgesDefeated}", Modifier.weight(1f))
            ReportMetricChip("Top App", topApp, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ReportMetricChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.merge(TabularNumeralStyle),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}
