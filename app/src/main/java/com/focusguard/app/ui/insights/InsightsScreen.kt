package com.focusguard.app.ui.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.ui.components.AppIconImage
import com.focusguard.app.ui.components.TonalCard
import com.focusguard.app.ui.home.HomeViewModel
import com.focusguard.app.ui.theme.TabularNumeralStyle
import java.text.NumberFormat
import java.util.Locale

@Composable
fun InsightsScreen(container: AppContainer) {
    val viewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val syncedSnapshot by container.usageHistoryRepository.snapshot.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }

    var selectedDayIdx by remember { mutableIntStateOf(-1) }

    DisposableEffect(lifecycleOwner) {
        viewModel.refreshHistory()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshHistory()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val doomColor = MaterialTheme.colorScheme.error
    val studyColor = MaterialTheme.colorScheme.primary
    val safeColor = MaterialTheme.colorScheme.primary
    val cautionColor = MaterialTheme.colorScheme.tertiary
    val dangerColor = MaterialTheme.colorScheme.error
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Opaque pinned header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Insights", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    "${numFmt.format(state.syncedEventCount)} Android events synced",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { viewModel.refreshHistory() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = MaterialTheme.colorScheme.primary)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Reclaimed Time Hero Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                            )
                        )
                    )
                    .padding(22.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("ESTIMATED RECLAIMED (7D)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = String.format(Locale.US, "%.1f hrs", state.estimatedHoursReclaimed),
                            style = MaterialTheme.typography.displayLarge.merge(TabularNumeralStyle),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "Best streak: ${state.longestStreakDays}d · Combined ${state.combinedHealthScore}/100",
                            style = MaterialTheme.typography.bodyMedium.merge(TabularNumeralStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }

            // Urges Defeated + Peak Distraction Hour Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TonalCard(modifier = Modifier.weight(1f), contentPadding = 14.dp) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${state.totalUrgesDefeated}",
                        style = MaterialTheme.typography.headlineMedium.merge(TabularNumeralStyle),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text("Urges Defeated", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TonalCard(modifier = Modifier.weight(1.3f), contentPadding = 14.dp) {
                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        state.peakDistractionHourLabel,
                        style = MaterialTheme.typography.titleSmall.merge(TabularNumeralStyle),
                        maxLines = 1
                    )
                    Text("Peak Distraction Hour", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // 30-Day Study Consistency Heatmap (GitHub-style tinted crimson grid)
            TonalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("30-Day Study Heatmap", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${state.heatmap30Days.count { it.studyMinutes > 0 }}/30 active",
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(10.dp))
                val heatmap = state.heatmap30Days
                val base = MaterialTheme.colorScheme.surfaceContainerHighest
                val accent = MaterialTheme.colorScheme.primary
                val rows = heatmap.chunked(10)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEach { day ->
                                val cellColor = when {
                                    day.studyMinutes <= 0 -> base
                                    day.studyMinutes < 20 -> accent.copy(alpha = 0.30f)
                                    day.studyMinutes < 50 -> accent.copy(alpha = 0.55f)
                                    day.studyMinutes < 90 -> accent.copy(alpha = 0.80f)
                                    else -> accent
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(cellColor)
                                )
                            }
                            repeat(10 - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Less", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    listOf(0f, 0.3f, 0.55f, 0.8f, 1f).forEach { alpha ->
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (alpha == 0f) base else accent.copy(alpha = alpha))
                        )
                        Spacer(Modifier.width(3.dp))
                    }
                    Text("More", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Interactive 7-day Doomscroll vs. Focus Chart
            TonalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("7-Day Doomscroll vs. Focus", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MiniLegend("Scroll", doomColor)
                        MiniLegend("Focus", studyColor)
                    }
                }

                Spacer(Modifier.height(10.dp))

                val bars = state.weeklyBars
                val activeDay = if (selectedDayIdx in bars.indices) bars[selectedDayIdx] else bars.lastOrNull()
                if (activeDay != null) {
                    Text(
                        text = "${activeDay.label}: ${activeDay.distractionMinutes}m scroll · ${activeDay.studyMinutes}m focus",
                        style = MaterialTheme.typography.labelMedium.merge(TabularNumeralStyle),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Spacer(Modifier.height(12.dp))
                val maxMin = maxOf(bars.maxOfOrNull { maxOf(it.distractionMinutes, it.studyMinutes) } ?: 0, 30).toFloat()

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(155.dp)
                ) {
                    val h = size.height
                    val w = size.width
                    drawLine(gridColor, Offset(0f, h), Offset(w, h), strokeWidth = 1.dp.toPx())
                    drawLine(gridColor.copy(alpha = 0.45f), Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1.dp.toPx())
                    if (bars.isEmpty()) return@Canvas
                    val slotW = w / bars.size
                    val barW = (slotW * 0.30f).coerceAtMost(16.dp.toPx())
                    val gap = 4.dp.toPx()
                    bars.forEachIndexed { idx, day ->
                        val cx = slotW * idx + slotW / 2f
                        val dH = (day.distractionMinutes / maxMin) * (h - 8.dp.toPx())
                        val sH = (day.studyMinutes / maxMin) * (h - 8.dp.toPx())
                        val dim = if (selectedDayIdx in bars.indices && selectedDayIdx != idx) 0.42f else 1f
                        if (dH > 0f) {
                            drawRoundRect(
                                color = doomColor.copy(alpha = dim),
                                topLeft = Offset(cx - barW - gap / 2f, h - dH),
                                size = Size(barW, dH.coerceAtLeast(5.dp.toPx())),
                                cornerRadius = CornerRadius(5.dp.toPx())
                            )
                        }
                        if (sH > 0f) {
                            drawRoundRect(
                                color = studyColor.copy(alpha = dim),
                                topLeft = Offset(cx + gap / 2f, h - sH),
                                size = Size(barW, sH.coerceAtLeast(5.dp.toPx())),
                                cornerRadius = CornerRadius(5.dp.toPx())
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    bars.forEachIndexed { idx, day ->
                        val isSel = selectedDayIdx == idx
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                                .clickable { selectedDayIdx = if (isSel) -1 else idx }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = day.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Headphone Safe vs Caution vs Danger Breakdown
            TonalCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Headphones, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("7-Day Headphone Volume Risk", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(12.dp))
                val totalEar = (state.earSafeMinutesWeek + state.earCautionMinutesWeek + state.earDangerMinutesWeek).coerceAtLeast(1)
                VolumeBreakdownBar("Safe (≤60%)", state.earSafeMinutesWeek, state.earSafeMinutesWeek.toFloat() / totalEar, safeColor)
                Spacer(Modifier.height(8.dp))
                VolumeBreakdownBar("Caution (61–79%)", state.earCautionMinutesWeek, state.earCautionMinutesWeek.toFloat() / totalEar, cautionColor)
                Spacer(Modifier.height(8.dp))
                VolumeBreakdownBar("Danger (≥80%)", state.earDangerMinutesWeek, state.earDangerMinutesWeek.toFloat() / totalEar, dangerColor)
            }

            // Top Distraction Apps
            TonalCard {
                Text("Top Distraction Apps (7d)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                val topRaw = syncedSnapshot.history.weeklyTopDistractionApps
                if (topRaw.isEmpty()) {
                    Text(
                        "No distraction app history yet. Grant Usage Access and tap Refresh.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val maxAppSec = topRaw.maxOfOrNull { it.durationSeconds }?.coerceAtLeast(60L) ?: 60L
                    topRaw.forEach { entry ->
                        val name = syncedSnapshot.appLabels[entry.packageName] ?: entry.packageName.substringAfterLast('.')
                        val mins = (entry.durationSeconds / 60L).toInt()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIconImage(packageName = entry.packageName, appName = name, size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(name, style = MaterialTheme.typography.titleSmall)
                                    Text("${mins}m", style = MaterialTheme.typography.labelLarge.merge(TabularNumeralStyle), color = doomColor)
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { (entry.durationSeconds.toFloat() / maxAppSec.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = doomColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun VolumeBreakdownBar(label: String, minutes: Int, fraction: Float, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${minutes}m", style = MaterialTheme.typography.labelLarge.merge(TabularNumeralStyle), color = color)
        }
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
    }
}

@Composable
private fun MiniLegend(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
