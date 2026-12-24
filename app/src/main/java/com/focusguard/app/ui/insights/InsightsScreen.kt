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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.data.local.entity.AppLimitEntity
import com.focusguard.app.domain.history.TodayActivityAggregator
import com.focusguard.app.domain.history.TodayAppUsage
import com.focusguard.app.ui.components.AppIconImage
import com.focusguard.app.ui.components.TonalCard
import com.focusguard.app.ui.home.HomeViewModel
import com.focusguard.app.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InsightsScreen(container: AppContainer) {
    val viewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val syncedSnapshot by container.usageHistoryRepository.snapshot.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }

    var selectedView by remember { mutableIntStateOf(0) } // 0 = Today's Activity, 1 = Weekly & Heatmap
    var todaySubTab by remember { mutableIntStateOf(0) } // 0 = Apps, 1 = Timeline
    var selectedDayIdx by remember { mutableIntStateOf(-1) }
    var quickActionApp by remember { mutableStateOf<Pair<TodayAppUsage, String>?>(null) }

    DisposableEffect(lifecycleOwner) {
        viewModel.refreshHistory()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshHistory()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val doomColor = MaterialTheme.colorScheme.tertiary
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Activity", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    Text(
                        "Screen time & daily patterns",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { viewModel.refreshHistory() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Today's Activity", "Weekly & Heatmap").forEachIndexed { idx, label ->
                    val active = selectedView == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable { selectedView = idx }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (selectedView == 0) {
                val act = syncedSnapshot.todayActivity
                val isDownOrSame = act.deltaVsYesterdaySeconds <= 0L
                val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

                // Daily Summary Header
                TonalCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("TOTAL SCREEN TIME TODAY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(
                                TodayActivityAggregator.formatDurationCompact(act.totalScreenSecondsToday),
                                style = MaterialTheme.typography.displayLarge.merge(TabularNumeralStyle),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isDownOrSame) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.tertiaryContainer
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = TodayActivityAggregator.formatDeltaVsYesterday(act.deltaVsYesterdaySeconds),
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                                color = if (isDownOrSame) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MiniStatTile(Modifier.weight(1f), "${act.unlockCount}", "Phone Unlocks")
                        MiniStatTile(Modifier.weight(1f), "${act.totalAppOpens}", "App Opens")
                        MiniStatTile(Modifier.weight(1f), "${act.usedApps.size}", "Apps Used")
                    }
                }

                // Hourly Activity Bar Chart (12 AM -> Now)
                TonalCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Hourly Activity (Today)", style = MaterialTheme.typography.titleMedium)
                        Text("12 AM → Now", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(10.dp))
                    val hours = act.hourlyScreenSeconds
                    val maxH = maxOf(hours.maxOrNull() ?: 0L, 300L).toFloat()
                    Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                        val h = size.height
                        val w = size.width
                        drawLine(gridColor, Offset(0f, h), Offset(w, h), strokeWidth = 1.dp.toPx())
                        val slot = w / 24f
                        val barW = (slot * 0.62f).coerceAtLeast(3.dp.toPx())
                        hours.forEachIndexed { idx, sec ->
                            if (sec > 0L) {
                                val bh = ((sec.toFloat() / maxH) * (h - 6.dp.toPx())).coerceAtLeast(3.dp.toPx())
                                drawRoundRect(
                                    color = studyColor,
                                    topLeft = Offset(idx * slot + (slot - barW) / 2f, h - bh),
                                    size = Size(barW, bh),
                                    cornerRadius = CornerRadius(3.dp.toPx())
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("12a", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("6a", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("12p", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("6p", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("11p", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // Toggle: Apps Breakdown | Chronological Timeline
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = todaySubTab == 0,
                        onClick = { todaySubTab = 0 },
                        label = { Text("Used Apps (${act.usedApps.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    FilterChip(
                        selected = todaySubTab == 1,
                        onClick = { todaySubTab = 1 },
                        label = { Text("Timeline (${act.timeline.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }

                if (todaySubTab == 0) {
                    TonalCard {
                        if (act.usedApps.isEmpty()) {
                            Text(
                                "No app usage recorded yet today. Grant Usage Access and tap Refresh.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val maxSec = act.usedApps.maxOfOrNull { it.durationSeconds }?.coerceAtLeast(60L) ?: 60L
                            act.usedApps.forEach { app ->
                                val label = syncedSnapshot.appLabels[app.packageName]
                                    ?: app.packageName.substringAfterLast('.').ifBlank { app.packageName }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { quickActionApp = app to label }
                                        .padding(vertical = 7.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppIconImage(packageName = app.packageName, appName = label, size = 38.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                label,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                TodayActivityAggregator.formatDurationCompact(app.durationSeconds),
                                                style = MaterialTheme.typography.labelLarge.merge(TabularNumeralStyle),
                                                color = if (app.isDistraction) doomColor else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        LinearProgressIndicator(
                                            progress = { (app.durationSeconds.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(3.dp)),
                                            color = if (app.isDistraction) doomColor else studyColor,
                                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            gapSize = 0.dp,
                                            drawStopIndicator = {}
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            "${app.openCount} opens · ${app.category.label}${if (app.isDistraction) " · Tracked" else ""}",
                                            style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    TonalCard {
                        if (act.timeline.isEmpty()) {
                            Text(
                                "No sessions ≥10s recorded yet today.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            act.timeline.forEach { sess ->
                                val label = syncedSnapshot.appLabels[sess.packageName]
                                    ?: sess.packageName.substringAfterLast('.').ifBlank { sess.packageName }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        timeFmt.format(Date(sess.startMillis)),
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(64.dp),
                                        maxLines = 1
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(studyColor)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        TodayActivityAggregator.formatDurationCompact(sess.durationSeconds),
                                        style = MaterialTheme.typography.labelLarge.merge(TabularNumeralStyle),
                                        color = MaterialTheme.colorScheme.secondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Weekly & Heatmap View
                WeeklyProgressReportCard(state = state)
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

                // 30-Day Study Consistency Heatmap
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
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        heatmap.chunked(10).forEach { rowItems ->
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
                                repeat(10 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }

                // Interactive 7-day Doomscroll vs. Focus Chart
                TonalCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("7-Day Scroll vs. Focus", style = MaterialTheme.typography.titleMedium)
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
                    Canvas(modifier = Modifier.fillMaxWidth().height(155.dp)) {
                        val h = size.height
                        val w = size.width
                        drawLine(gridColor, Offset(0f, h), Offset(w, h), strokeWidth = 1.dp.toPx())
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

                // Headphone Volume Risk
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

                // Natural Recovery Progress & Top Scroll Triggers
                val plans by container.recoveryRepository.observeAllPlans().collectAsStateWithLifecycle(initialValue = emptyList())
                val topTriggers by container.recoveryRepository.observeTopTriggersLast14Days().collectAsStateWithLifecycle(initialValue = emptyList())
                if (plans.isNotEmpty() || topTriggers.isNotEmpty()) {
                    TonalCard {
                        Text("Detox & Recovery Progress", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        plans.take(3).forEach { p ->
                            val stage = com.focusguard.app.domain.recovery.RecoveryStage.fromLevel(p.stageLevel)
                            val minDrop = com.focusguard.app.domain.recovery.AddictionRecoveryEngine.computeReductionPercent(
                                p.baselineDailyMinutes, p.currentDailyMinutesCap
                            )
                            val openDrop = com.focusguard.app.domain.recovery.AddictionRecoveryEngine.computeReductionPercent(
                                p.baselineDailyOpens, p.currentDailyOpensCap
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${p.appName} · Stage ${stage.level}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${p.currentDailyMinutesCap}m / ${p.currentDailyOpensCap} opens",
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    "↓ ${minDrop.coerceAtLeast(0)}% time · ↓ ${openDrop.coerceAtLeast(0)}% opens vs baseline",
                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (topTriggers.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text("Your Top Scroll Triggers (14d)", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                topTriggers.take(3).joinToString(" · ") { "${it.triggerLabel} (${it.totalCount})" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }

    // 1-Tap Quick Action Dialog on any app row in Today's Activity
    quickActionApp?.let { (app, label) ->
        var tracked by remember(app) { mutableStateOf(app.isDistraction) }
        var dailyCap by remember(app) { mutableIntStateOf(30) }
        AlertDialog(
            onDismissRequest = { quickActionApp = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIconImage(app.packageName, label, size = 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Track as Distraction App", style = MaterialTheme.typography.titleSmall)
                        com.focusguard.app.ui.components.FocusSwitch(checked = tracked, onCheckedChange = { tracked = it })
                    }
                    Text("Quick Daily Timer: ${dailyCap}m", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(15, 30, 45).forEach { m ->
                            OutlinedButton(
                                onClick = { dailyCap = m; tracked = true },
                                modifier = Modifier.weight(1f)
                            ) { Text("${m}m", maxLines = 1) }
                        }
                    }
                    Slider(
                        value = dailyCap.toFloat(),
                        onValueChange = { dailyCap = ((it / 5).toInt() * 5).coerceIn(5, 180) },
                        valueRange = 5f..180f
                    )
                }
            },
            dismissButton = { TextButton(onClick = { quickActionApp = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            container.appLimitRepository.upsertAppLimit(
                                AppLimitEntity(
                                    packageName = app.packageName,
                                    appName = label,
                                    isDistractionApp = tracked,
                                    softLimitMinutes = (dailyCap / 2).coerceIn(5, 20),
                                    hardLimitMinutes = (dailyCap * 3 / 4).coerceIn(10, 45),
                                    dailyCapMinutes = dailyCap,
                                    cooldownMinutes = 3
                                )
                            )
                            viewModel.refreshHistory()
                        }
                        quickActionApp = null
                    }
                ) { Text("Save") }
            }
        )
    }
}

@Composable
private fun MiniStatTile(modifier: Modifier, value: String, label: String) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.merge(TabularNumeralStyle),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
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
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            gapSize = 0.dp,
            drawStopIndicator = {}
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
