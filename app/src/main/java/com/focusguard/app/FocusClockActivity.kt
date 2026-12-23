package com.focusguard.app

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusguard.app.core.prefs.SoundscapeMode
import com.focusguard.app.core.prefs.SurfaceMode
import com.focusguard.app.core.prefs.ThemeAccent
import com.focusguard.app.domain.timer.PomodoroPhase
import com.focusguard.app.ui.theme.FocusGuardTheme
import com.focusguard.app.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-Screen Zen Pomodoro Desk Clock that displays safely over the lock screen.
 * - Uses setShowWhenLocked(true) + setTurnScreenOn(true) (API 27+, legacy flags fallback).
 * - Holds FLAG_KEEP_SCREEN_ON strictly while visible AND actively running; clears immediately
 *   when paused, finished, backgrounded, or closed.
 * - Auto-fades controls after 5s; optional Auto-Dim after 30s + 3dp pixel shift every 60s for OLED safety.
 */
class FocusClockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableShowOverLockScreen()
        hideSystemBars()

        val container = (application as FocusGuardApplication).container

        setContent {
            val settings by container.preferencesRepository.settings
                .collectAsStateWithLifecycle(initialValue = null)
            val pomo by container.pomodoroTimerManager.state.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            val surfaceMode = settings?.surfaceMode ?: SurfaceMode.AMOLED_BLACK
            val accent = settings?.themeAccent ?: ThemeAccent.OBSIDIAN_ICE_BLUE
            val autoDimEnabled = settings?.pomodoroDeskAutoDim ?: true
            val soundscape = settings?.soundscapeMode ?: SoundscapeMode.OFF

            // Strict FLAG_KEEP_SCREEN_ON lifecycle: ONLY while running and visible
            DisposableEffect(pomo.isRunning) {
                if (pomo.isRunning) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            var controlsVisible by remember { mutableStateOf(true) }
            var interactionTick by remember { mutableIntStateOf(0) }
            var isDimmed by remember { mutableStateOf(false) }
            var shiftStep by remember { mutableIntStateOf(0) }

            // Auto-fade controls after 5s of inactivity
            LaunchedEffect(interactionTick, controlsVisible) {
                if (controlsVisible) {
                    delay(5_000L)
                    controlsVisible = false
                }
            }

            // Optional OLED Auto-Dim after 30s of inactivity while running
            LaunchedEffect(interactionTick, autoDimEnabled, pomo.isRunning) {
                setWindowBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
                isDimmed = false
                if (autoDimEnabled && pomo.isRunning) {
                    delay(30_000L)
                    isDimmed = true
                    setWindowBrightness(0.08f)
                }
            }

            // Gentle 3dp pixel shift every 60s to protect OLED panels
            LaunchedEffect(Unit) {
                while (true) {
                    delay(60_000L)
                    shiftStep = (shiftStep + 1) % 4
                }
            }

            val shiftDp = when (shiftStep) {
                1 -> 3 to 0
                2 -> 3 to 3
                3 -> 0 to 3
                else -> 0 to 0
            }

            FocusGuardTheme(surfaceMode = surfaceMode, accent = accent) {
                val bgColor = if (surfaceMode == SurfaceMode.AMOLED_BLACK) {
                    Color.Black
                } else {
                    MaterialTheme.colorScheme.background
                }
                val ringColor = when (pomo.phase) {
                    PomodoroPhase.SHORT_BREAK, PomodoroPhase.LONG_BREAK -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.primary
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgColor)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            controlsVisible = true
                            interactionTick += 1
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .offset { IntOffset(shiftDp.first.dp.roundToPx(), shiftDp.second.dp.roundToPx()) }
                            .padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDimmed) 0.35f else 0.75f))
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = pomo.phaseLabel.uppercase(),
                                style = MaterialTheme.typography.labelLarge.merge(TabularNumeralStyle),
                                color = ringColor
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        Text(
                            text = pomo.formattedTime,
                            style = MaterialTheme.typography.displayLarge.merge(TabularNumeralStyle).copy(
                                fontSize = 84.sp,
                                lineHeight = 92.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = if (isDimmed) 0.65f else 1f),
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center
                        )

                        if (!pomo.linkedTaskTitle.isNullOrBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = pomo.linkedTaskTitle!!,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }

                        Spacer(Modifier.height(22.dp))

                        LinearProgressIndicator(
                            progress = { pomo.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .width(220.dp)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = ringColor.copy(alpha = if (isDimmed) 0.55f else 1f),
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )

                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (controlsVisible) "Tap controls below" else "Tap anywhere for controls",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        )
                    }

                    // Auto-fading bottom controls — balanced widths so all 4 controls fit crisply
                    AnimatedVisibility(
                        visible = controlsVisible,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 32.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    interactionTick += 1
                                    if (pomo.isRunning) {
                                        container.pomodoroTimerManager.pause()
                                    } else {
                                        container.pomodoroTimerManager.startOrResume()
                                    }
                                },
                                modifier = Modifier.height(48.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ringColor,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(
                                    if (pomo.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (pomo.isRunning) "Pause" else "Resume",
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (pomo.isRunning) "Pause" else "Resume", maxLines = 1, softWrap = false)
                            }

                            OutlinedButton(
                                onClick = {
                                    interactionTick += 1
                                    container.pomodoroTimerManager.extendFiveMinutes()
                                },
                                modifier = Modifier.height(48.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(2.dp))
                                Text("5m", maxLines = 1, softWrap = false)
                            }

                            androidx.compose.material3.FilledTonalIconButton(
                                onClick = {
                                    interactionTick += 1
                                    val next = when (soundscape) {
                                        SoundscapeMode.OFF -> SoundscapeMode.BROWN_NOISE
                                        SoundscapeMode.BROWN_NOISE -> SoundscapeMode.GENTLE_RAIN
                                        SoundscapeMode.GENTLE_RAIN -> SoundscapeMode.PINK_NOISE
                                        SoundscapeMode.PINK_NOISE -> SoundscapeMode.DEEP_HUM
                                        SoundscapeMode.DEEP_HUM -> SoundscapeMode.OFF
                                    }
                                    container.soundscapeEngine.setMode(next)
                                    scope.launch { container.preferencesRepository.setSoundscapeMode(next) }
                                },
                                modifier = Modifier.size(48.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = if (soundscape != SoundscapeMode.OFF) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            ) {
                                Icon(
                                    Icons.Rounded.MusicNote,
                                    contentDescription = "Cycle soundscape",
                                    tint = if (soundscape != SoundscapeMode.OFF) ringColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            androidx.compose.material3.FilledTonalIconButton(
                                onClick = { finish() },
                                modifier = Modifier.size(48.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Exit Desk Clock",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        // Safety guarantee: never hold keep-screen-on or custom brightness after leaving Desk Clock
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setWindowBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
    }

    override fun onDestroy() {
        super.onDestroy()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun setWindowBrightness(value: Float) {
        runCatching {
            val lp = window.attributes
            lp.screenBrightness = value
            window.attributes = lp
        }
    }

    private fun enableShowOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    companion object {
        fun launch(context: Context) {
            val intent = Intent(context, FocusClockActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
