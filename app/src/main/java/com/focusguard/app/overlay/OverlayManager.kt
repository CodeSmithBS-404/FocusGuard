package com.focusguard.app.overlay

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.focusguard.app.MainActivity
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.core.prefs.OverlayBackdropStyle

/**
 * Native-View WindowManager overlay engine enforcing the strict Color System Split:
 * - Main App UI stays Crimson / Ruby Red
 * - ALL Alert Pop-Up Windows / Cards / Pills are strictly calming EMERALD / FOREST GREEN
 * - Full-screen blocking backdrop behind the green pop-up supports:
 *   Red Stop Wash (default) / Calming Green Wash / Dark Blur.
 *
 * Also avoids ComposeView-in-Service lifecycle crashes, executes strictly on Main thread,
 * and tracks distraction-scoped overlays so exiting the distraction app auto-dismisses them immediately.
 */
class OverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null
    private var currentTintView: View? = null
    private var activeTimer: CountDownTimer? = null
    private var autoDismissRunnable: Runnable? = null
    private var tintDismissRunnable: Runnable? = null
    private var onOverlayDismissed: (() -> Unit)? = null

    @Volatile
    var isDistractionOverlayShowing: Boolean = false
        private set

    private fun canDraw(): Boolean = Settings.canDrawOverlays(context)

    fun dismiss() {
        mainHandler.post {
            dismissInternal()
            dismissTintInternal()
        }
    }

    /**
     * Auto-dismisses any overlay tied to a distraction app the instant the user leaves it
     * so a shield or red wash can never get stuck on the home screen or inside FocusGuard.
     */
    fun dismissDistractionOverlay() {
        mainHandler.post {
            if (isDistractionOverlayShowing || currentTintView != null) {
                dismissInternal()
                dismissTintInternal()
            }
        }
    }

    fun forceExitToFocusGuard(destination: String = "study") {
        mainHandler.post {
            val focusIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(NotificationHelper.EXTRA_NAV_DESTINATION, destination)
            }
            val launched = runCatching {
                context.startActivity(focusIntent)
                true
            }.getOrDefault(false)

            if (!launched) {
                forceExitToHome()
            }
        }
    }

    fun forceExitToHome() {
        mainHandler.post {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            runCatching { context.startActivity(homeIntent) }
        }
    }

    /**
     * Subtle non-blocking 10-second red border/tint warning (FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE)
     * that visually warns the user right before the full shield drops.
     */
    fun showSoftRedWarningTint(durationMillis: Long = 10_000L) {
        if (!canDraw()) return
        mainHandler.post {
            dismissTintInternal()
            val frame = FrameLayout(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(Color.parseColor(OverlayThemeTokens.SOFT_RED_TINT_FILL_HEX))
                    setStroke(dp(8), Color.parseColor(OverlayThemeTokens.SOFT_RED_TINT_BORDER_HEX))
                }
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            runCatching {
                windowManager.addView(frame, params)
                currentTintView = frame
            }
            val runnable = Runnable { dismissTintInternal() }
            tintDismissRunnable = runnable
            mainHandler.postDelayed(runnable, durationMillis.coerceIn(2_000L, 30_000L))
        }
    }

    /**
     * STRICTLY GREEN floating top pill for soft nudges.
     */
    fun showSoftNudge(appName: String, elapsedMinutes: Int) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            isDistractionOverlayShowing = true
            val container = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), dp(14), dp(18), dp(14))
                background = greenCardBg(dp(26).toFloat(), dp(2))
                elevation = dp(12).toFloat()
            }

            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(context).apply {
                text = "$appName · ${elapsedMinutes}m scrolling"
                setTextColor(Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
            })
            textCol.addView(TextView(context).apply {
                text = "Time for a quick eye break? Tap to dismiss."
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
            container.addView(textCol)
            container.setOnClickListener { dismiss() }

            addViewSafely(container, topBannerParams(focusable = false, yOffsetDp = 48))
            scheduleAutoDismiss(8_000L)
        }
    }

    /**
     * Green completion banner when a Pomodoro Focus or Break phase finishes.
     */
    fun showPomodoroCompleteBanner(title: String, message: String) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            isDistractionOverlayShowing = false
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(16), dp(20), dp(16))
                background = greenCardBg(dp(24).toFloat(), dp(2))
                elevation = dp(14).toFloat()
            }
            card.addView(badgeText("POMODORO COMPLETE"))
            card.addView(spacer(dp(6)))
            card.addView(TextView(context).apply {
                text = title
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                typeface = Typeface.DEFAULT_BOLD
            })
            card.addView(spacer(dp(3)))
            card.addView(TextView(context).apply {
                text = message
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            })
            card.setOnClickListener { dismissInternal() }
            addViewSafely(card, topBannerParams(focusable = false, yOffsetDp = 52))
            scheduleAutoDismiss(7_000L)
        }
    }

    /**
     * Normal Mode / Mindful Doomscroll Intervention:
     * Full-screen configurable backdrop wash (default Red Stop Wash) with a strictly GREEN
     * centered alert pop-up card, breathing countdown ring, pinned note, next task, and Force Exit CTA.
     */
    fun showMindfulIntervention(
        appName: String,
        elapsedMinutes: Int,
        reasonLabel: String,
        nextTaskTitle: String,
        pinnedNoteTitle: String,
        pinnedNoteBody: String,
        backdropStyle: OverlayBackdropStyle = OverlayBackdropStyle.RED_STOP_WASH,
        allowSnooze: Boolean = true,
        isDistractionScoped: Boolean = true,
        onSnooze: () -> Unit = {},
        onDismissed: () -> Unit = {}
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            dismissTintInternal()
            isDistractionOverlayShowing = isDistractionScoped
            onOverlayDismissed = onDismissed

            val root = createBackdropRoot(backdropStyle)
            val card = createGreenModalCard()

            card.addView(badgeText(if (allowSnooze) "MINDFUL PAUSE" else "FOCUS SHIELD"))
            card.addView(spacer(dp(12)))

            if (allowSnooze) {
                val breathCircle = createBreathingCircle()
                card.addView(breathCircle)
                startBreathingAnimation(breathCircle)
                card.addView(spacer(dp(14)))
            }

            card.addView(TextView(context).apply {
                text = "$elapsedMinutes min on $appName"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(4)))
            card.addView(TextView(context).apply {
                text = reasonLabel
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
            })

            card.addView(spacer(dp(16)))
            card.addView(greenInfoCard("NEXT STUDY REMINDER", nextTaskTitle, ""))
            card.addView(spacer(dp(8)))
            card.addView(greenInfoCard("PINNED STUDY NOTE", pinnedNoteTitle, pinnedNoteBody))
            card.addView(spacer(dp(16)))

            val breathLabel = TextView(context).apply {
                text = if (allowSnooze) {
                    "Take a slow breath… Inhale (10s)"
                } else {
                    "Zero-bypass lock active. Return to your study focus."
                }
                setTextColor(Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            card.addView(breathLabel)
            card.addView(spacer(dp(16)))

            card.addView(primaryGreenButton("Close & Study Now") {
                dismissInternal()
                forceExitToFocusGuard("study")
            })

            if (allowSnooze) {
                card.addView(spacer(dp(10)))
                val snoozeBtn = secondaryGreenButton("Snooze 5 mins (10s)", enabled = false).apply {
                    alpha = 0.55f
                    setOnClickListener {
                        onSnooze()
                        dismissInternal()
                    }
                }
                card.addView(snoozeBtn)

                activeTimer = object : CountDownTimer(10_000L, 1_000L) {
                    override fun onTick(millisUntilFinished: Long) {
                        val secs = ((millisUntilFinished + 999) / 1000).toInt().coerceAtLeast(1)
                        val cue = if (secs > 5) {
                            "Inhale slowly through your nose…"
                        } else {
                            "Exhale gently & look 20 ft away…"
                        }
                        breathLabel.text = "$cue (${secs}s)"
                        snoozeBtn.text = "Snooze 5 mins (${secs}s)"
                    }

                    override fun onFinish() {
                        breathLabel.text = "Ready to choose intentionally."
                        snoozeBtn.isEnabled = true
                        snoozeBtn.alpha = 1f
                        snoozeBtn.text = "Snooze 5 mins"
                    }
                }.start()
            }

            root.addView(card)
            addViewSafely(root, fullScreenParams())
        }
    }

    /**
     * 20-20-20 Eye Rest / Breathing Shield centered as a strictly GREEN card over the
     * configurable full-screen wash (default Red Stop Wash) when triggered in a distraction app.
     */
    fun showEyeRestShield(
        appName: String,
        pinnedNoteTitle: String,
        backdropStyle: OverlayBackdropStyle = OverlayBackdropStyle.RED_STOP_WASH,
        countdownSeconds: Int = 20,
        onDismissed: () -> Unit = {}
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            dismissTintInternal()
            isDistractionOverlayShowing = true
            onOverlayDismissed = onDismissed

            val safeSecs = countdownSeconds.coerceIn(10, 30)
            val root = createBackdropRoot(backdropStyle)
            val card = createGreenModalCard()

            card.addView(badgeText("20-20-20 EYE REST"))
            card.addView(spacer(dp(12)))

            val circle = createBreathingCircle()
            card.addView(circle)
            startBreathingAnimation(circle)
            card.addView(spacer(dp(12)))

            val countText = TextView(context).apply {
                text = "${safeSecs}s"
                setTextColor(Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 42f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            card.addView(countText)

            card.addView(TextView(context).apply {
                text = "Look 20 feet away & rest your eyes"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(4)))
            card.addView(TextView(context).apply {
                text = "Paused $appName gently to protect your vision."
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(14)))
            card.addView(greenInfoCard("PINNED STUDY NOTE", pinnedNoteTitle, ""))
            card.addView(spacer(dp(16)))

            card.addView(primaryGreenButton("Force Exit & Study") {
                dismissInternal()
                forceExitToFocusGuard("study")
            })
            card.addView(spacer(dp(8)))
            val doneBtn = secondaryGreenButton("Rest Eyes (${safeSecs}s)", enabled = false).apply {
                alpha = 0.65f
                setOnClickListener { dismissInternal() }
            }
            card.addView(doneBtn)

            root.addView(card)
            addViewSafely(root, fullScreenParams())

            activeTimer = object : CountDownTimer(safeSecs * 1_000L, 1_000L) {
                override fun onTick(millisUntilFinished: Long) {
                    val s = ((millisUntilFinished + 999) / 1000).toInt().coerceAtLeast(1)
                    countText.text = "${s}s"
                    doneBtn.text = "Rest Eyes (${s}s)"
                }

                override fun onFinish() {
                    countText.text = "Done"
                    doneBtn.isEnabled = true
                    doneBtn.alpha = 1f
                    doneBtn.text = "Done"
                }
            }.start()
        }
    }

    /**
     * Strict Normal Mode Auto Force-Exit: strictly GREEN alert card over full-screen backdrop wash.
     */
    fun showAutoForceExitCountdown(
        appName: String,
        reasonLabel: String,
        nextTaskTitle: String,
        pinnedNoteTitle: String,
        backdropStyle: OverlayBackdropStyle = OverlayBackdropStyle.RED_STOP_WASH,
        countdownSeconds: Int = 5,
        onDismissed: () -> Unit = {}
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            dismissTintInternal()
            isDistractionOverlayShowing = true
            onOverlayDismissed = onDismissed

            val safeSecs = countdownSeconds.coerceIn(3, 15)
            val root = createBackdropRoot(backdropStyle)
            val card = createGreenModalCard()

            card.addView(badgeText("AUTO FORCE-EXIT"))
            card.addView(spacer(dp(12)))

            val countdownText = TextView(context).apply {
                text = "$safeSecs"
                setTextColor(Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 58f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            card.addView(countdownText)

            val subtitleText = TextView(context).apply {
                text = "Exiting $appName in ${safeSecs}s…"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            card.addView(subtitleText)
            card.addView(spacer(dp(4)))
            card.addView(TextView(context).apply {
                text = reasonLabel
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
            })

            card.addView(spacer(dp(16)))
            card.addView(greenInfoCard("NEXT TASK", nextTaskTitle, ""))
            card.addView(spacer(dp(8)))
            card.addView(greenInfoCard("PINNED NOTE", pinnedNoteTitle, ""))
            card.addView(spacer(dp(18)))

            card.addView(primaryGreenButton("Close & Study Now") {
                dismissInternal()
                forceExitToFocusGuard("study")
            })

            root.addView(card)
            addViewSafely(root, fullScreenParams())

            activeTimer = object : CountDownTimer(safeSecs * 1_000L, 1_000L) {
                override fun onTick(millisUntilFinished: Long) {
                    val secs = ((millisUntilFinished + 999) / 1000).toInt().coerceAtLeast(1)
                    countdownText.text = "$secs"
                    subtitleText.text = "Exiting $appName in ${secs}s…"
                }

                override fun onFinish() {
                    countdownText.text = "0"
                    subtitleText.text = "Switching to FocusGuard…"
                    dismissInternal()
                    forceExitToFocusGuard("study")
                }
            }.start()
        }
    }

    /**
     * Strictly GREEN Task Due pop-up card.
     */
    fun showTaskDueOverlay(taskTitle: String, subject: String) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            isDistractionOverlayShowing = true

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(18), dp(20), dp(18))
                background = greenCardBg(dp(24).toFloat(), dp(2))
                elevation = dp(14).toFloat()
            }

            card.addView(badgeText("TASK DUE NOW"))
            card.addView(spacer(dp(6)))
            card.addView(TextView(context).apply {
                text = taskTitle
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
            })
            if (subject.isNotBlank()) {
                card.addView(TextView(context).apply {
                    text = subject
                    setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                })
            }

            card.addView(spacer(dp(12)))

            val btnRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            btnRow.addView(secondaryGreenButton("Later").apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f).apply {
                    rightMargin = dp(8)
                }
                setOnClickListener { dismissInternal() }
            })
            btnRow.addView(primaryGreenButton("Close & Study Now") {
                dismissInternal()
                forceExitToFocusGuard("study")
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f)
            })
            card.addView(btnRow)

            addViewSafely(card, topBannerParams(focusable = true, yOffsetDp = 56))
        }
    }

    /**
     * Strict Study / Extreme Shield: strictly GREEN alert pop-up card over configurable full-screen wash.
     */
    fun showStrictStudyBlock(
        appName: String,
        reason: String,
        backdropStyle: OverlayBackdropStyle = OverlayBackdropStyle.RED_STOP_WASH,
        allowSnooze: Boolean = false,
        isExtreme: Boolean = false,
        remainingLabel: String? = null,
        pinnedNoteTitle: String? = null,
        pinnedNoteBody: String? = null,
        onDismissed: () -> Unit = {}
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            dismissTintInternal()
            isDistractionOverlayShowing = true
            onOverlayDismissed = onDismissed

            val root = createBackdropRoot(backdropStyle)
            val card = createGreenModalCard()

            card.addView(badgeText(if (isExtreme) "EXTREME FOCUS SHIELD" else "STRICT GUARD ACTIVE"))
            card.addView(spacer(dp(12)))
            card.addView(TextView(context).apply {
                text = "$appName is locked"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            if (!remainingLabel.isNullOrBlank()) {
                card.addView(spacer(dp(6)))
                card.addView(TextView(context).apply {
                    text = remainingLabel
                    setTextColor(Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                })
            }
            card.addView(spacer(dp(8)))
            card.addView(TextView(context).apply {
                text = reason
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                gravity = Gravity.CENTER
            })

            if (!pinnedNoteTitle.isNullOrBlank()) {
                card.addView(spacer(dp(14)))
                card.addView(greenInfoCard("PINNED STUDY NOTE", pinnedNoteTitle, pinnedNoteBody.orEmpty()))
            }

            card.addView(spacer(dp(20)))
            card.addView(primaryGreenButton("Close & Study Now") {
                dismissInternal()
                forceExitToFocusGuard("study")
            })

            if (allowSnooze && !isExtreme) {
                card.addView(spacer(dp(10)))
                card.addView(secondaryGreenButton("Done").apply {
                    setOnClickListener { dismissInternal() }
                })
            }

            root.addView(card)
            addViewSafely(root, fullScreenParams())
        }
    }

    /**
     * Strictly GREEN Headphone Safety / WHO 60/60 Ear Alert card (never red).
     */
    fun showEarSafetyOverlay(
        title: String,
        message: String,
        isDanger: Boolean,
        showBluetoothDisconnect: Boolean = true
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            isDistractionOverlayShowing = false

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(18), dp(20), dp(18))
                background = greenCardBg(dp(24).toFloat(), dp(2))
                elevation = dp(14).toFloat()
            }

            card.addView(badgeText(if (isDanger) "HEARING SAFETY CHECK" else "WHO 60/60 EAR REST"))
            card.addView(spacer(dp(6)))
            card.addView(TextView(context).apply {
                text = title
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
            })
            card.addView(spacer(dp(4)))
            card.addView(TextView(context).apply {
                text = message
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            })
            card.addView(spacer(dp(14)))

            val btnRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            if (showBluetoothDisconnect) {
                btnRow.addView(secondaryGreenButton("Bluetooth").apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f).apply {
                        rightMargin = dp(8)
                    }
                    setOnClickListener {
                        dismissInternal()
                        PermissionHelper.launchSafely(context, PermissionHelper.bluetoothSettingsIntent())
                    }
                })
            }
            btnRow.addView(primaryGreenButton("Done") { dismissInternal() }.apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            card.addView(btnRow)

            addViewSafely(card, topBannerParams(focusable = true, yOffsetDp = 56))
        }
    }

    /**
     * Strictly GREEN Intentional Launch Check-In prompt.
     */
    fun showIntentionalLaunchPrompt(
        appName: String,
        backdropStyle: OverlayBackdropStyle = OverlayBackdropStyle.RED_STOP_WASH,
        onDurationPicked: (Int) -> Unit
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            isDistractionOverlayShowing = true

            val root = createBackdropRoot(backdropStyle)
            val card = createGreenModalCard()

            card.addView(badgeText("INTENTIONAL CHECK-IN"))
            card.addView(spacer(dp(8)))
            card.addView(TextView(context).apply {
                text = "How long do you need on $appName?"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(16)))

            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(5, 10, 15).forEachIndexed { idx, mins ->
                row.addView(primaryGreenButton("${mins}m") {
                    onDurationPicked(mins)
                    dismissInternal()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < 2) rightMargin = dp(8)
                    }
                })
            }
            card.addView(row)
            card.addView(spacer(dp(10)))

            card.addView(secondaryGreenButton("Close & Study Now").apply {
                setOnClickListener {
                    dismissInternal()
                    forceExitToFocusGuard("home")
                }
            })

            root.addView(card)
            addViewSafely(root, fullScreenParams())
        }
    }

    private fun createBackdropRoot(style: OverlayBackdropStyle): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(20), dp(36), dp(20), dp(36))
        setBackgroundColor(Color.parseColor(OverlayThemeTokens.backdropColorHexFor(style)))
    }

    private fun createGreenModalCard(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(22), dp(24), dp(22), dp(22))
        background = greenCardBg(dp(28).toFloat(), dp(2))
        elevation = dp(18).toFloat()
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }

    private fun badgeText(label: String): TextView = TextView(context).apply {
        text = label
        setTextColor(Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.14f
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(5), dp(12), dp(5))
        background = roundedBg(
            Color.parseColor(OverlayThemeTokens.BADGE_BG_HEX),
            dp(50).toFloat(),
            Color.parseColor(OverlayThemeTokens.CARD_BORDER_HEX),
            dp(1)
        )
    }

    private fun createBreathingCircle(): View = View(context).apply {
        background = roundedBg(
            Color.parseColor(OverlayThemeTokens.BREATHING_RING_FILL_HEX),
            dp(48).toFloat(),
            Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX),
            dp(3)
        )
        layoutParams = LinearLayout.LayoutParams(dp(68), dp(68)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }
    }

    private fun startBreathingAnimation(view: View) {
        view.animate().scaleX(1.24f).scaleY(1.24f).alpha(0.78f).setDuration(4000L).withEndAction {
            view.animate().scaleX(0.92f).scaleY(0.92f).alpha(1f).setDuration(4000L).start()
        }.start()
    }

    private fun primaryGreenButton(label: String, onClick: () -> Unit): Button = Button(context).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.parseColor(OverlayThemeTokens.PRIMARY_BUTTON_TEXT_HEX))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.DEFAULT_BOLD
        background = roundedBg(Color.parseColor(OverlayThemeTokens.PRIMARY_BUTTON_HEX), dp(16).toFloat())
        setPadding(dp(18), dp(13), dp(18), dp(13))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        setOnClickListener { onClick() }
    }

    private fun secondaryGreenButton(label: String, enabled: Boolean = true): Button = Button(context).apply {
        text = label
        isAllCaps = false
        isEnabled = enabled
        setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        background = roundedBg(
            Color.parseColor(OverlayThemeTokens.SECONDARY_BUTTON_HEX),
            dp(14).toFloat(),
            Color.parseColor(OverlayThemeTokens.SECONDARY_BUTTON_BORDER_HEX),
            dp(1)
        )
        setPadding(dp(16), dp(11), dp(16), dp(11))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }

    private fun greenInfoCard(label: String, title: String, body: String): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = roundedBg(
                Color.parseColor(OverlayThemeTokens.CARD_INNER_HEX),
                dp(16).toFloat(),
                Color.parseColor(OverlayThemeTokens.CARD_BORDER_HEX),
                dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            addView(TextView(context).apply {
                text = label
                setTextColor(Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.1f
            })
            addView(spacer(dp(3)))
            addView(TextView(context).apply {
                text = title
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
            })
            if (body.isNotBlank()) {
                addView(spacer(dp(2)))
                addView(TextView(context).apply {
                    text = body
                    setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    maxLines = 3
                })
            }
        }
    }

    private fun greenCardBg(radiusPx: Float, strokeWidthPx: Int): GradientDrawable =
        roundedBg(
            Color.parseColor(OverlayThemeTokens.CARD_SURFACE_HEX),
            radiusPx,
            Color.parseColor(OverlayThemeTokens.CARD_BORDER_HEX),
            strokeWidthPx
        )

    private fun scheduleAutoDismiss(delayMillis: Long) {
        val runnable = Runnable { dismissInternal() }
        autoDismissRunnable = runnable
        mainHandler.postDelayed(runnable, delayMillis)
    }

    private fun dismissInternal() {
        activeTimer?.cancel()
        activeTimer = null
        autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        autoDismissRunnable = null
        currentView?.let { view ->
            if (view.isAttachedToWindow) {
                runCatching { windowManager.removeView(view) }
            }
        }
        currentView = null
        isDistractionOverlayShowing = false
        val cb = onOverlayDismissed
        onOverlayDismissed = null
        cb?.invoke()
    }

    private fun dismissTintInternal() {
        tintDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        tintDismissRunnable = null
        currentTintView?.let { view ->
            if (view.isAttachedToWindow) {
                runCatching { windowManager.removeView(view) }
            }
        }
        currentTintView = null
    }

    private fun addViewSafely(view: View, params: WindowManager.LayoutParams) {
        if (!canDraw()) return
        runCatching {
            windowManager.addView(view, params)
            currentView = view
        }
    }

    private fun topBannerParams(focusable: Boolean, yOffsetDp: Int) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        (if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        y = dp(yOffsetDp)
        horizontalMargin = 0.04f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun fullScreenParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.CENTER
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun roundedBg(
        fillColor: Int,
        radiusPx: Float,
        strokeColor: Int? = null,
        strokeWidthPx: Int = 0
    ) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        setColor(fillColor)
        if (strokeColor != null && strokeWidthPx > 0) {
            setStroke(strokeWidthPx, strokeColor)
        }
    }

    private fun spacer(heightPx: Int) = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(1, heightPx)
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        context.resources.displayMetrics
    ).toInt()
}
