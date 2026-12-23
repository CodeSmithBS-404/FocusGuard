package com.focusguard.app.overlay

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.focusguard.app.MainActivity
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.core.prefs.OverlayBackdropStyle
import com.focusguard.app.service.FocusAccessibilityService

enum class ExitActionMode {
    STUDY_NOW,
    OPEN_NOTE,
    EYE_REST,
    JUST_CLOSE
}

/**
 * Custom Canvas view rendering a smooth filled radial breathing & countdown ring
 * with soft inner emerald glow and bold tabular seconds (never a hollow empty circle).
 */
private class BreathingCountdownRingView(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f * density
        color = Color.parseColor(OverlayThemeTokens.BREATHING_RING_TRACK_HEX)
        strokeCap = Paint.Cap.ROUND
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f * density
        color = Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX)
        strokeCap = Paint.Cap.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 28f, context.resources.displayMetrics)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        fontFeatureSettings = "tnum"
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, context.resources.displayMetrics)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }
    private val oval = RectF()
    private var progressFraction: Float = 1f
    private var centerText: String = "10s"
    private var subText: String = "Breathe"

    fun update(progress: Float, centerLabel: String, subLabel: String) {
        progressFraction = progress.coerceIn(0f, 1f)
        centerText = centerLabel
        subText = subLabel
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = (minOf(width, height) / 2f) - (10f * density)
        if (radius <= 0f) return

        glowPaint.shader = RadialGradient(
            cx, cy, radius * (0.85f + 0.12f * progressFraction),
            Color.parseColor(OverlayThemeTokens.BREATHING_RING_FILL_HEX),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius * 0.96f, glowPaint)

        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(oval, -90f, 360f, false, trackPaint)
        canvas.drawArc(oval, -90f, 360f * progressFraction, false, arcPaint)

        val numOffset = (numberPaint.descent() + numberPaint.ascent()) / 2f
        canvas.drawText(centerText, cx, cy - numOffset - (6f * density), numberPaint)
        canvas.drawText(subText, cx, cy + (18f * density), subPaint)
    }
}

/**
 * Flagship native-View WindowManager overlay engine:
 * - Zero wireframe neon boxes (dark neutral glass `#161920`, subtle `1dp` sheen `#26FFFFFF`,
 *   borderless tonal context rows `#1F242E`, surgical Emerald accent `#22C55E`).
 * - Real frosted scrim (`#F00A0C10`) + Android 12+ `FLAG_BLUR_BEHIND` window blur.
 * - Multi-step Exit Pipeline: pauseMediaSafely -> HOME kickout -> route to Study/Note/EyeRest/Home.
 */
class OverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null
    private var currentTintView: View? = null
    private var currentVeilView: View? = null
    private var activeTimer: CountDownTimer? = null
    private var autoDismissRunnable: Runnable? = null
    private var tintDismissRunnable: Runnable? = null
    private var pendingLaunchDismissRunnable: Runnable? = null
    private var onOverlayDismissed: (() -> Unit)? = null
    @Volatile
    private var waitingForMainActivityResume: Boolean = false

    @Volatile
    var isDistractionOverlayShowing: Boolean = false
        private set

    private fun canDraw(): Boolean = Settings.canDrawOverlays(context)

    /**
     * Called from MainActivity.onResume() so overlays dismiss ONLY AFTER FocusGuard is
     * visibly in the foreground (preventing Android 14–16 BAL launch cancellations).
     */
    fun notifyMainActivityResumed() {
        mainHandler.post {
            if (waitingForMainActivityResume) {
                waitingForMainActivityResume = false
                pendingLaunchDismissRunnable?.let { mainHandler.removeCallbacks(it) }
                pendingLaunchDismissRunnable = null
                dismissInternal()
                dismissTintInternal()
                dismissVeilInternal()
            }
        }
    }

    fun dismiss() {
        mainHandler.post {
            waitingForMainActivityResume = false
            pendingLaunchDismissRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingLaunchDismissRunnable = null
            dismissInternal()
            dismissTintInternal()
        }
    }

    fun dismissDistractionOverlay() {
        mainHandler.post {
            if (!waitingForMainActivityResume &&
                (isDistractionOverlayShowing || currentTintView != null || currentVeilView != null)
            ) {
                dismissInternal()
                dismissTintInternal()
                dismissVeilInternal()
            }
        }
    }

    /**
     * Builds BAL-safe ActivityOptions for Android 14–16 (API 34–36) PendingIntent launches.
     */
    private fun balSafeOptionsBundle(): android.os.Bundle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        val opts = android.app.ActivityOptions.makeBasic()
        opts.setPendingIntentCreatorBackgroundActivityStartMode(
            android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
        )
        return opts.toBundle()
    }

    private fun launchIntentBalSafe(intent: Intent, requestCode: Int) {
        val opts = balSafeOptionsBundle()
        val launchedDirect = runCatching {
            if (opts != null) {
                context.startActivity(intent, opts)
            } else {
                context.startActivity(intent)
            }
            true
        }.getOrDefault(false)

        if (!launchedDirect || Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                val pi = android.app.PendingIntent.getActivity(
                    context,
                    requestCode,
                    intent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                )
                if (opts != null) {
                    pi.send(context, 0, null, null, null, null, opts)
                } else {
                    pi.send()
                }
            }
        }
    }

    /**
     * BAL-Safe "Close & Study Now" / "Close & Open Note" pipeline:
     * 1. Keep overlay ATTACHED & VISIBLE while firing launch (never dismiss before startActivity!)
     * 2. If Accessibility active, kick distraction app out via GLOBAL_ACTION_HOME.
     * 3. Launch MainActivity directly to destination via Intent + BAL-safe PendingIntent fallback.
     * 4. Dismiss overlay strictly after MainActivity.onResume() fires (450ms safety fallback).
     */
    fun forceExitToFocusGuard(
        destination: String = "study",
        autoStartPomodoro: Boolean = false,
        verifyStillOpen: (() -> Boolean)? = null
    ) {
        mainHandler.post {
            // Atomic 4-second exit grace lock eliminates infinite re-triggering exit loops
            com.focusguard.app.domain.monitor.LiveMonitorBridge.beginExit(
                packageName = com.focusguard.app.domain.monitor.LiveMonitorBridge.state.value.activeDistractionPackage
            )
            waitingForMainActivityResume = true
            FocusAccessibilityService.sendUserHome()

            val focusIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                putExtra(NotificationHelper.EXTRA_NAV_DESTINATION, destination)
                putExtra(MainActivity.EXTRA_OPEN_TAB, destination)
                putExtra(MainActivity.EXTRA_AUTO_START_POMODORO, autoStartPomodoro)
            }
            launchIntentBalSafe(focusIntent, requestCode = 7701)

            // Safety fallback: dismiss after 350ms ONLY if MainActivity hasn't resumed yet
            pendingLaunchDismissRunnable?.let { mainHandler.removeCallbacks(it) }
            val fallback = Runnable {
                waitingForMainActivityResume = false
                dismissInternal()
                dismissTintInternal()
                dismissVeilInternal()
            }
            pendingLaunchDismissRunnable = fallback
            mainHandler.postDelayed(fallback, 450L)
        }
    }

    /**
     * BAL-Safe "Just Close": sets 4s exit grace lock, pushes distraction app to Home once,
     * waits 350ms, then removes overlay. Zero retry loops.
     */
    fun forceExitToHome() {
        mainHandler.post {
            com.focusguard.app.domain.monitor.LiveMonitorBridge.beginExit(
                packageName = com.focusguard.app.domain.monitor.LiveMonitorBridge.state.value.activeDistractionPackage
            )
            val sentViaA11y = FocusAccessibilityService.sendUserHome()
            if (!sentViaA11y) {
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                launchIntentBalSafe(homeIntent, requestCode = 7702)
            }
            mainHandler.postDelayed({
                dismissInternal()
                dismissTintInternal()
                dismissVeilInternal()
            }, 350L)
        }
    }

    private fun showOemExitBlockedTip() {
        if (!canDraw()) return
        dismissInternal()
        val root = createBackdropRoot(OverlayBackdropStyle.SOFT_DARK_DIM)
        val card = createGlassModalCard()
        card.addView(compactPillBadge("OEM RESTRICTION DETECTED"))
        card.addView(spacer(dp(10)))
        card.addView(TextView(context).apply {
            text = "Background launch was blocked"
            setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        card.addView(spacer(dp(6)))
        card.addView(TextView(context).apply {
            text = "Your phone blocked auto-closing the app. In App Info, enable Allow background activity & Auto-launch (or turn on Instant Guard Accessibility)."
            setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            gravity = Gravity.CENTER
        })
        card.addView(spacer(dp(16)))
        card.addView(primaryEmeraldButton("Open App Info") {
            dismissInternal()
            PermissionHelper.launchSafely(context, PermissionHelper.appInfoIntent(context))
        })
        card.addView(spacer(dp(8)))
        card.addView(secondaryTonalButton("Dismiss") { dismissInternal() })
        root.addView(card, centeredCardParams())
        addViewSafely(root, fullScreenParams(focusable = true))
    }

    /**
     * Low-Stimulation Dopamine-Drain Veil (non-touch-blocking cool dim veil at >=70% cap).
     * Auto-dismissed instantly the millisecond the user exits the distraction app.
     */
    fun showDopamineDrainVeil() {
        if (!canDraw()) return
        mainHandler.post {
            if (currentVeilView != null) return@post
            val veil = View(context).apply {
                setBackgroundColor(Color.parseColor("#610C0E12")) // rgba(12,14,18,0.38)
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
                windowManager.addView(veil, params)
                currentVeilView = veil
            }
        }
    }

    fun dismissDopamineDrainVeil() {
        mainHandler.post { dismissVeilInternal() }
    }

    private fun dismissVeilInternal() {
        currentVeilView?.let { v ->
            if (v.isAttachedToWindow) runCatching { windowManager.removeView(v) }
        }
        currentVeilView = null
    }

    /**
     * Sleek 1-second floating pill shown when hardware Volume-Up is intercepted at the safe ear cap.
     */
    fun showSafeVolumeCapPill(capPercent: Int) {
        if (!canDraw()) return
        mainHandler.post {
            // Do not stomp over a full-screen intervention modal
            if (isDistractionOverlayShowing && currentView != null) return@post
            dismissInternal()
            val pill = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), dp(10), dp(18), dp(10))
                background = glassCardBg(dp(50).toFloat())
                elevation = dp(12).toFloat()
            }
            pill.addView(accentDot(dp(7), OverlayThemeTokens.BREATHING_RING_HEX))
            pill.addView(spacerW(dp(8)))
            pill.addView(TextView(context).apply {
                text = "Safe Ear Cap · $capPercent% Max"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
            })
            addViewSafely(pill, wrapTopBannerParams(yOffsetDp = 52))
            scheduleAutoDismiss(1_400L)
        }
    }

    /**
     * Subtle non-blocking 10-second pre-shield tint border warning right before full shield drops.
     */
    fun showSoftRedWarningTint(durationMillis: Long = 10_000L) {
        if (!canDraw()) return
        mainHandler.post {
            dismissTintInternal()
            val frame = FrameLayout(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(Color.parseColor(OverlayThemeTokens.SOFT_PRE_WARN_FILL_HEX))
                    setStroke(dp(5), Color.parseColor(OverlayThemeTokens.SOFT_PRE_WARN_BORDER_HEX))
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

    fun showSoftNudge(appName: String, elapsedMinutes: Int) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            isDistractionOverlayShowing = true
            val pill = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), dp(14), dp(18), dp(14))
                background = glassCardBg(dp(24).toFloat())
                elevation = dp(14).toFloat()
            }
            pill.addView(accentDot(dp(8), OverlayThemeTokens.BREATHING_RING_HEX))
            pill.addView(spacerW(dp(12)))

            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(context).apply {
                text = "$appName · ${elapsedMinutes}m scrolling"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
            })
            col.addView(TextView(context).apply {
                text = "Time for a quick eye break? Tap to dismiss."
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
            pill.addView(col)
            pill.setOnClickListener { dismiss() }

            addViewSafely(pill, topBannerParams(focusable = false, yOffsetDp = 48))
            scheduleAutoDismiss(8_000L)
        }
    }

    fun showPomodoroCompleteBanner(title: String, message: String) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            isDistractionOverlayShowing = false
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(16), dp(20), dp(16))
                background = glassCardBg(dp(22).toFloat())
                elevation = dp(14).toFloat()
            }
            card.addView(compactPillBadge("POMODORO COMPLETE"))
            card.addView(spacer(dp(8)))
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
     * Flagship Redesigned Mindful Intervention Sheet:
     * - No wireframe neon boxes
     * - Rich frosted charcoal scrim (+ Android 12+ blur)
     * - Live Breathing & Countdown Ring with radial arc & glow
     * - Clean borderless tonal rows for Next Reminder + Pinned Note (+ optional Flash-Recall snippet)
     * - Multi-function exit stack: Close & Study Now / Close & Open Note / Close & Eye Rest / Just Close
     */
    fun showMindfulIntervention(
        appName: String,
        elapsedMinutes: Int,
        reasonLabel: String,
        nextTaskTitle: String,
        pinnedNoteTitle: String,
        pinnedNoteBody: String,
        backdropStyle: OverlayBackdropStyle = OverlayBackdropStyle.SOFT_DARK_DIM,
        allowSnooze: Boolean = true,
        isDistractionScoped: Boolean = true,
        countdownSeconds: Int = 10,
        flashRecallSnippet: String? = null,
        habitSwapTitle: String? = null,
        onHabitSwap: (() -> Unit)? = null,
        onFlashRecallReviewed: (() -> Unit)? = null,
        onExitAction: ((ExitActionMode) -> Unit)? = null,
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
            val card = createGlassModalCard()

            // Crisp top handle pill
            card.addView(View(context).apply {
                background = roundedBg(Color.parseColor("#38FFFFFF"), dp(4).toFloat())
                layoutParams = LinearLayout.LayoutParams(dp(38), dp(4)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = dp(10)
                }
            })

            // Top compact pill badge
            card.addView(
                compactPillBadge(
                    if (allowSnooze) "$elapsedMinutes M ON ${appName.uppercase()} · LIMIT"
                    else "$elapsedMinutes M ON ${appName.uppercase()} · LOCKED"
                )
            )
            card.addView(spacer(dp(12)))

            // Title & concise subtitle
            card.addView(TextView(context).apply {
                text = "Pause & reset your focus"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(2)))
            card.addView(TextView(context).apply {
                text = reasonLabel
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(14)))

            // Live Breathing & Countdown Ring
            val safeCountdown = countdownSeconds.coerceIn(3, 30)
            val ringView = BreathingCountdownRingView(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(116), dp(116)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            }
            ringView.update(1f, "${safeCountdown}s", "Exhale")
            card.addView(ringView)
            card.addView(spacer(dp(4)))
            card.addView(TextView(context).apply {
                text = "Look 20 ft away · Relax your shoulders"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(12)))

            // Clean Borderless Tonal Context Strip (Reminder + Pinned Note + Habit Swap)
            val contextBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = roundedBg(Color.parseColor(OverlayThemeTokens.CARD_INNER_HEX), dp(16).toFloat())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            contextBox.addView(tonalContextRow("NEXT UP", nextTaskTitle))
            contextBox.addView(hairlineDivider())
            contextBox.addView(
                tonalContextRow(
                    "PINNED NOTE",
                    pinnedNoteTitle,
                    pinnedNoteBody.takeIf { it.isNotBlank() }?.take(88)
                )
            )

            // Habit-Swap Loop Breaking ("Replace, Don't Just Block")
            if (!habitSwapTitle.isNullOrBlank()) {
                contextBox.addView(hairlineDivider())
                val swapRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(4), 0, 0)
                }
                val swapCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                swapCol.addView(TextView(context).apply {
                    text = "2-MIN HABIT SWAP"
                    setTextColor(Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    letterSpacing = 0.08f
                })
                swapCol.addView(TextView(context).apply {
                    text = habitSwapTitle
                    setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                })
                swapRow.addView(swapCol)
                swapRow.addView(spacerW(dp(8)))
                swapRow.addView(TextView(context).apply {
                    text = "Swap"
                    setTextColor(Color.parseColor(OverlayThemeTokens.PRIMARY_BUTTON_TEXT_HEX))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(12), dp(7), dp(12), dp(7))
                    background = roundedBg(Color.parseColor(OverlayThemeTokens.PRIMARY_BUTTON_HEX), dp(10).toFloat())
                    setOnClickListener {
                        it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                        onHabitSwap?.invoke()
                        onExitAction?.invoke(ExitActionMode.STUDY_NOW)
                        forceExitToFocusGuard(destination = "focus", autoStartPomodoro = false)
                    }
                })
                contextBox.addView(swapRow)
            }

            // Optional Quick Note Flash-Recall snippet with 1-tap "Reviewed ✓"
            if (!flashRecallSnippet.isNullOrBlank()) {
                contextBox.addView(hairlineDivider())
                val recallRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(4), 0, 0)
                }
                val recallCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                recallCol.addView(TextView(context).apply {
                    text = "FLASH RECALL"
                    setTextColor(Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    letterSpacing = 0.08f
                })
                recallCol.addView(TextView(context).apply {
                    text = flashRecallSnippet
                    setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                })
                recallRow.addView(recallCol)
                val reviewedBtn = TextView(context).apply {
                    text = "Reviewed ✓"
                    setTextColor(Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    background = roundedBg(Color.parseColor("#1D3326"), dp(10).toFloat())
                    setOnClickListener {
                        text = "Checked"
                        alpha = 0.6f
                        isEnabled = false
                        onFlashRecallReviewed?.invoke()
                    }
                }
                recallRow.addView(spacerW(dp(8)))
                recallRow.addView(reviewedBtn)
                contextBox.addView(recallRow)
            }
            card.addView(contextBox)
            card.addView(spacer(dp(16)))

            // BAL-Safe Exit Pipeline: NEVER remove the overlay before launching!
            fun dispatchExit(mode: ExitActionMode) {
                onExitAction?.invoke(mode)
                when (mode) {
                    ExitActionMode.STUDY_NOW -> {
                        forceExitToFocusGuard(destination = "study_start", autoStartPomodoro = true)
                    }
                    ExitActionMode.OPEN_NOTE -> {
                        forceExitToFocusGuard(destination = "notes", autoStartPomodoro = false)
                    }
                    ExitActionMode.EYE_REST -> {
                        showEyeRestShield(
                            appName = appName,
                            pinnedNoteTitle = pinnedNoteTitle,
                            backdropStyle = backdropStyle,
                            countdownSeconds = 20,
                            onDismissed = onDismissed
                        )
                    }
                    ExitActionMode.JUST_CLOSE -> {
                        forceExitToHome()
                    }
                }
            }

            // Primary CTA Pill
            val studyBtn = primaryEmeraldButton("Close & Study Now") {
                dispatchExit(ExitActionMode.STUDY_NOW)
            }
            card.addView(studyBtn)
            card.addView(spacer(dp(8)))

            // Clean 2-column secondary tonal row: Close & Eye Rest | Just Close
            val secondaryRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            secondaryRow.addView(
                secondaryTonalButton("Close & Eye Rest") { dispatchExit(ExitActionMode.EYE_REST) }.apply {
                    layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
                }
            )
            secondaryRow.addView(spacerW(dp(8)))
            secondaryRow.addView(
                secondaryTonalButton("Just Close") { dispatchExit(ExitActionMode.JUST_CLOSE) }.apply {
                    layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
                }
            )
            card.addView(secondaryRow)

            // Subtle Close & Open Note pill link
            card.addView(spacer(dp(6)))
            val noteLink = TextView(context).apply {
                text = "Close & Open Pinned Note"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_SUBTLE_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(6))
                setOnClickListener { dispatchExit(ExitActionMode.OPEN_NOTE) }
            }
            card.addView(noteLink)

            if (allowSnooze) {
                val snoozeBtn = TextView(context).apply {
                    text = "Snooze 5 mins (${safeCountdown}s)"
                    setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    gravity = Gravity.CENTER
                    alpha = 0.45f
                    isEnabled = false
                    setPadding(dp(12), dp(4), dp(12), dp(4))
                    setOnClickListener {
                        if (isEnabled) {
                            onSnooze()
                            dismissInternal()
                        }
                    }
                }
                card.addView(snoozeBtn)

                activeTimer = object : CountDownTimer(safeCountdown * 1_000L, 100L) {
                    override fun onTick(millisUntilFinished: Long) {
                        val secsLeft = ((millisUntilFinished + 999L) / 1000L).toInt().coerceAtLeast(1)
                        val frac = millisUntilFinished.toFloat() / (safeCountdown * 1_000f)
                        val phaseCue = if ((secsLeft / 3) % 2 == 0) "Exhale" else "Inhale"
                        ringView.update(frac, "${secsLeft}s", phaseCue)
                        snoozeBtn.text = "Snooze 5 mins (${secsLeft}s)"
                    }

                    override fun onFinish() {
                        ringView.update(0f, "Ready", "Choose")
                        snoozeBtn.isEnabled = true
                        snoozeBtn.alpha = 0.9f
                        snoozeBtn.text = "Snooze 5 mins"
                    }
                }.start()
            } else {
                ringView.update(1f, "Locked", "Focus")
            }

            root.addView(card, centeredCardParams())
            addViewSafely(root, fullScreenParams(focusable = true))
        }
    }

    /**
     * Bounce-Back Re-Entry Cooldown Shield shown when user impulsively re-opens a closed app.
     */
    fun showReentryCooldownShield(
        appName: String,
        remainingSeconds: Long,
        backdropStyle: OverlayBackdropStyle = OverlayBackdropStyle.SOFT_DARK_DIM,
        onExitAction: ((ExitActionMode) -> Unit)? = null,
        onDismissed: () -> Unit = {}
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            dismissTintInternal()
            isDistractionOverlayShowing = true
            onOverlayDismissed = onDismissed

            val root = createBackdropRoot(backdropStyle)
            val card = createGlassModalCard()
            val mins = ((remainingSeconds + 59L) / 60L).coerceAtLeast(1L)

            card.addView(compactPillBadge("RE-ENTRY COOLDOWN · ${mins}M LEFT"))
            card.addView(spacer(dp(12)))
            card.addView(TextView(context).apply {
                text = "Hold on — you just closed $appName"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(6)))
            card.addView(TextView(context).apply {
                text = "Returning to Home in 3 seconds so muscle memory doesn't pull you back in."
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(16)))
            val ringView = BreathingCountdownRingView(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(106), dp(106)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            }
            ringView.update(1f, "3s", "Pause")
            card.addView(ringView)
            card.addView(spacer(dp(16)))

            card.addView(primaryEmeraldButton("Back to Study Now") {
                onExitAction?.invoke(ExitActionMode.STUDY_NOW)
                forceExitToFocusGuard("study_start")
            })
            card.addView(spacer(dp(8)))
            card.addView(secondaryTonalButton("Return Home") {
                onExitAction?.invoke(ExitActionMode.JUST_CLOSE)
                forceExitToHome()
            })

            activeTimer = object : CountDownTimer(3_000L, 100L) {
                override fun onTick(millisUntilFinished: Long) {
                    val s = ((millisUntilFinished + 999L) / 1000L).toInt().coerceAtLeast(1)
                    ringView.update(millisUntilFinished / 3_000f, "${s}s", "Closing")
                }
                override fun onFinish() {
                    onExitAction?.invoke(ExitActionMode.JUST_CLOSE)
                    forceExitToHome()
                }
            }.start()

            root.addView(card, centeredCardParams())
            addViewSafely(root, fullScreenParams(focusable = true))
        }
    }

    /**
     * Calm 20-second Eye Rest Shield (used by 20-20-20 rule and "Close & Eye Rest").
     */
    fun showEyeRestShield(
        appName: String,
        pinnedNoteTitle: String,
        backdropStyle: OverlayBackdropStyle = OverlayBackdropStyle.SOFT_DARK_DIM,
        countdownSeconds: Int = 20,
        onDismissed: () -> Unit = {}
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            dismissTintInternal()
            isDistractionOverlayShowing = true
            onOverlayDismissed = onDismissed

            val root = createBackdropRoot(backdropStyle)
            val card = createGlassModalCard()

            card.addView(compactPillBadge("20-20-20 EYE REST"))
            card.addView(spacer(dp(12)))
            card.addView(TextView(context).apply {
                text = "Look 20 feet away"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(4)))
            card.addView(TextView(context).apply {
                text = "Soften your gaze off $appName and blink gently."
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(16)))

            val safeSecs = countdownSeconds.coerceIn(5, 30)
            val ringView = BreathingCountdownRingView(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(124), dp(124)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            }
            ringView.update(1f, "${safeSecs}s", "Rest Eyes")
            card.addView(ringView)
            card.addView(spacer(dp(16)))

            val focusBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = roundedBg(Color.parseColor(OverlayThemeTokens.CARD_INNER_HEX), dp(14).toFloat())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            focusBox.addView(tonalContextRow("UP NEXT", pinnedNoteTitle))
            card.addView(focusBox)
            card.addView(spacer(dp(16)))

            card.addView(primaryEmeraldButton("Done & Open Study") {
                forceExitToFocusGuard("study")
            })
            card.addView(spacer(dp(8)))
            card.addView(secondaryTonalButton("Done · Go Home") {
                forceExitToHome()
            })

            activeTimer = object : CountDownTimer(safeSecs * 1_000L, 100L) {
                override fun onTick(millisUntilFinished: Long) {
                    val s = ((millisUntilFinished + 999L) / 1000L).toInt().coerceAtLeast(1)
                    ringView.update(millisUntilFinished / (safeSecs * 1_000f), "${s}s", "Rest Eyes")
                }

                override fun onFinish() {
                    ringView.update(0f, "Done", "Refreshed")
                    mainHandler.postDelayed({
                        if (isDistractionOverlayShowing) {
                            forceExitToFocusGuard("home")
                        }
                    }, 600L)
                }
            }.start()

            root.addView(card, centeredCardParams())
            addViewSafely(root, fullScreenParams(focusable = true))
        }
    }

    /**
     * Strict Normal Auto Force-Exit countdown sheet.
     */
    fun showAutoForceExitCountdown(
        appName: String,
        reasonLabel: String,
        nextTaskTitle: String,
        pinnedNoteTitle: String,
        backdropStyle: OverlayBackdropStyle = OverlayBackdropStyle.SOFT_DARK_DIM,
        countdownSeconds: Int = 5,
        onExitAction: ((ExitActionMode) -> Unit)? = null,
        onDismissed: () -> Unit = {}
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            dismissTintInternal()
            isDistractionOverlayShowing = true
            onOverlayDismissed = onDismissed

            val root = createBackdropRoot(backdropStyle)
            val card = createGlassModalCard()
            val safeSecs = countdownSeconds.coerceIn(3, 15)

            card.addView(compactPillBadge("AUTO FORCE-EXIT"))
            card.addView(spacer(dp(12)))
            card.addView(TextView(context).apply {
                text = "Leaving $appName"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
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

            val ringView = BreathingCountdownRingView(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(118), dp(118)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            }
            ringView.update(1f, "${safeSecs}s", "Exiting")
            card.addView(ringView)
            card.addView(spacer(dp(14)))

            val contextBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = roundedBg(Color.parseColor(OverlayThemeTokens.CARD_INNER_HEX), dp(16).toFloat())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            contextBox.addView(tonalContextRow("NEXT UP", nextTaskTitle))
            contextBox.addView(hairlineDivider())
            contextBox.addView(tonalContextRow("PINNED NOTE", pinnedNoteTitle))
            card.addView(contextBox)
            card.addView(spacer(dp(16)))

            card.addView(primaryEmeraldButton("Close & Study Now") {
                onExitAction?.invoke(ExitActionMode.STUDY_NOW)
                forceExitToFocusGuard("study_start")
            })
            card.addView(spacer(dp(8)))
            card.addView(secondaryTonalButton("Just Close") {
                onExitAction?.invoke(ExitActionMode.JUST_CLOSE)
                forceExitToHome()
            })

            activeTimer = object : CountDownTimer(safeSecs * 1_000L, 100L) {
                override fun onTick(millisUntilFinished: Long) {
                    val s = ((millisUntilFinished + 999L) / 1000L).toInt().coerceAtLeast(1)
                    ringView.update(millisUntilFinished / (safeSecs * 1_000f), "${s}s", "Exiting")
                }

                override fun onFinish() {
                    onExitAction?.invoke(ExitActionMode.STUDY_NOW)
                    forceExitToFocusGuard("study")
                }
            }.start()

            root.addView(card, centeredCardParams())
            addViewSafely(root, fullScreenParams(focusable = true))
        }
    }

    fun showStrictStudyBlock(
        appName: String,
        reason: String,
        backdropStyle: OverlayBackdropStyle = OverlayBackdropStyle.SOFT_DARK_DIM,
        allowSnooze: Boolean = false,
        isExtreme: Boolean = false,
        remainingLabel: String? = null,
        pinnedNoteTitle: String? = null,
        pinnedNoteBody: String? = null,
        onExitAction: ((ExitActionMode) -> Unit)? = null,
        onDismissed: () -> Unit = {}
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            dismissTintInternal()
            isDistractionOverlayShowing = true
            onOverlayDismissed = onDismissed

            val root = createBackdropRoot(backdropStyle)
            val card = createGlassModalCard()

            card.addView(compactPillBadge(if (isExtreme) "EXTREME FOCUS SHIELD" else "STUDY LOCK ACTIVE"))
            card.addView(spacer(dp(12)))
            card.addView(TextView(context).apply {
                text = "$appName is paused"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            if (!remainingLabel.isNullOrBlank()) {
                card.addView(spacer(dp(4)))
                card.addView(TextView(context).apply {
                    text = remainingLabel
                    setTextColor(Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                })
            }
            card.addView(spacer(dp(8)))
            card.addView(TextView(context).apply {
                text = reason
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
            })

            if (!pinnedNoteTitle.isNullOrBlank()) {
                card.addView(spacer(dp(14)))
                val box = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = roundedBg(Color.parseColor(OverlayThemeTokens.CARD_INNER_HEX), dp(16).toFloat())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                }
                box.addView(tonalContextRow("PINNED NOTE", pinnedNoteTitle, pinnedNoteBody?.take(90)))
                card.addView(box)
            }

            card.addView(spacer(dp(18)))
            card.addView(primaryEmeraldButton("Close & Study Now") {
                onExitAction?.invoke(ExitActionMode.STUDY_NOW)
                forceExitToFocusGuard("study")
            })
            card.addView(spacer(dp(8)))
            card.addView(secondaryTonalButton("Just Close") {
                onExitAction?.invoke(ExitActionMode.JUST_CLOSE)
                forceExitToHome()
            })
            if (allowSnooze && !isExtreme) {
                card.addView(spacer(dp(6)))
                card.addView(TextView(context).apply {
                    text = "Dismiss"
                    setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(6), dp(12), dp(6))
                    setOnClickListener { dismissInternal() }
                })
            }

            root.addView(card, centeredCardParams())
            addViewSafely(root, fullScreenParams(focusable = true))
        }
    }

    fun showEarSafetyOverlay(
        title: String,
        message: String,
        isDanger: Boolean,
        showBluetoothDisconnect: Boolean,
        onDismissed: () -> Unit = {}
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            isDistractionOverlayShowing = false
            onOverlayDismissed = onDismissed

            val root = createBackdropRoot(OverlayBackdropStyle.SOFT_DARK_DIM)
            val card = createGlassModalCard()

            card.addView(compactPillBadge(if (isDanger) "EAR SAFETY ALERT" else "60/60 EAR REST"))
            card.addView(spacer(dp(12)))
            card.addView(TextView(context).apply {
                text = title
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(8)))
            card.addView(TextView(context).apply {
                text = message
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(18)))

            if (showBluetoothDisconnect) {
                card.addView(primaryEmeraldButton("Open Bluetooth Settings") {
                    dismissInternal()
                    PermissionHelper.launchSafely(context, PermissionHelper.bluetoothSettingsIntent())
                })
                card.addView(spacer(dp(8)))
            }
            card.addView(secondaryTonalButton("Got It") { dismissInternal() })

            root.addView(card, centeredCardParams())
            addViewSafely(root, fullScreenParams(focusable = true))
        }
    }

    fun showTaskDueOverlay(title: String, subject: String) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            isDistractionOverlayShowing = true
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(16), dp(20), dp(16))
                background = glassCardBg(dp(24).toFloat())
                elevation = dp(16).toFloat()
            }
            card.addView(compactPillBadge("TASK DUE NOW"))
            card.addView(spacer(dp(8)))
            card.addView(TextView(context).apply {
                text = title
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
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
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(primaryEmeraldButton("Close & Study") {
                forceExitToFocusGuard("study")
            }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f) })
            row.addView(spacerW(dp(8)))
            row.addView(secondaryTonalButton("Dismiss") {
                dismissInternal()
            }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f) })
            card.addView(row)

            addViewSafely(card, topBannerParams(focusable = true, yOffsetDp = 44))
        }
    }

    fun showIntentionalLaunchPrompt(
        appName: String,
        backdropStyle: OverlayBackdropStyle = OverlayBackdropStyle.SOFT_DARK_DIM,
        onDurationChosen: (Int) -> Unit
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            isDistractionOverlayShowing = true
            val root = createBackdropRoot(backdropStyle)
            val card = createGlassModalCard()

            card.addView(compactPillBadge("INTENTIONAL CHECK-IN"))
            card.addView(spacer(dp(10)))
            card.addView(TextView(context).apply {
                text = "Opening $appName"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(4)))
            card.addView(TextView(context).apply {
                text = "How many minutes do you intentionally need?"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(16)))
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(5, 10, 15).forEachIndexed { idx, mins ->
                if (idx > 0) row.addView(spacerW(dp(8)))
                row.addView(secondaryTonalButton("${mins}m") {
                    onDurationChosen(mins)
                    dismissInternal()
                }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f) })
            }
            card.addView(row)
            card.addView(spacer(dp(10)))
            card.addView(primaryEmeraldButton("Skip & Study Instead") {
                forceExitToFocusGuard("study")
            })

            root.addView(card, centeredCardParams())
            addViewSafely(root, fullScreenParams(focusable = true))
        }
    }

    /**
     * Pre-Open Speed Bump ("Break the Autopilot Reflex"):
     * Shows visit #N of M today, remaining minutes, optional 1-tap trigger chips,
     * instant "Nevermind, Close App" (counts as Urge Defeated), and gated "Continue".
     */
    fun showPreOpenSpeedBump(
        appName: String,
        visitNumber: Int,
        dailyOpensCap: Int,
        remainingMinutes: Int,
        pauseSeconds: Int = 4,
        onNevermindClose: () -> Unit = {},
        onTriggerChosen: (String) -> Unit = {},
        onContinue: () -> Unit = {}
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            isDistractionOverlayShowing = true
            val root = createBackdropRoot(OverlayBackdropStyle.SOFT_DARK_DIM)
            val card = createGlassModalCard()
            val safeSecs = pauseSeconds.coerceIn(3, 10)

            card.addView(compactPillBadge("PRE-OPEN PAUSE · VISIT #$visitNumber/$dailyOpensCap"))
            card.addView(spacer(dp(12)))
            card.addView(TextView(context).apply {
                text = "Opening $appName"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(4)))
            card.addView(TextView(context).apply {
                text = "${remainingMinutes}m left in today's budget. What's pulling you here?"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(12)))

            // 1-tap craving trigger chips
            val chipsRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            listOf("Bored", "Stressed", "Habit", "Quick Task").forEachIndexed { idx, label ->
                if (idx > 0) chipsRow.addView(spacerW(dp(6)))
                val chip = TextView(context).apply {
                    text = label
                    setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_SUBTLE_HEX))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    gravity = Gravity.CENTER
                    setPadding(dp(8), dp(6), dp(8), dp(6))
                    background = roundedBg(Color.parseColor(OverlayThemeTokens.CARD_INNER_HEX), dp(50).toFloat())
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        background = roundedBg(Color.parseColor("#1E3A2B"), dp(50).toFloat())
                        setTextColor(Color.parseColor(OverlayThemeTokens.BREATHING_RING_HEX))
                        onTriggerChosen(label)
                    }
                }
                chipsRow.addView(chip)
            }
            card.addView(chipsRow)
            card.addView(spacer(dp(14)))

            val ringView = BreathingCountdownRingView(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(106), dp(106)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            }
            ringView.update(1f, "${safeSecs}s", "Pause")
            card.addView(ringView)
            card.addView(spacer(dp(14)))

            card.addView(primaryEmeraldButton("Nevermind, Close App") {
                onNevermindClose()
                forceExitToHome()
            })
            card.addView(spacer(dp(8)))
            val continueBtn = secondaryTonalButton("Continue (${safeSecs}s)") {}.apply {
                alpha = 0.45f
                isEnabled = false
                setOnClickListener {
                    if (isEnabled) {
                        dismissInternal()
                        onContinue()
                    }
                }
            }
            card.addView(continueBtn)

            activeTimer = object : CountDownTimer(safeSecs * 1_000L, 100L) {
                override fun onTick(millisUntilFinished: Long) {
                    val s = ((millisUntilFinished + 999L) / 1000L).toInt().coerceAtLeast(1)
                    ringView.update(millisUntilFinished / (safeSecs * 1_000f), "${s}s", "Breathe")
                    continueBtn.text = "Continue (${s}s)"
                }
                override fun onFinish() {
                    ringView.update(0f, "Ready", "Choose")
                    continueBtn.isEnabled = true
                    continueBtn.alpha = 1f
                    continueBtn.text = "Continue to $appName"
                }
            }.start()

            root.addView(card, centeredCardParams())
            addViewSafely(root, fullScreenParams(focusable = true))
        }
    }

    /**
     * 60-Second "Urge Surfing" Panic Reset (guided 4-7-8 breathing visual + pinned note micro-action).
     */
    fun showUrgeSurfingOverlay(
        pinnedMicroAction: String,
        onCompleted: () -> Unit = {}
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            isDistractionOverlayShowing = false
            val root = createBackdropRoot(OverlayBackdropStyle.SOFT_DARK_DIM)
            val card = createGlassModalCard()

            card.addView(compactPillBadge("URGE SURFING · 60S RESET"))
            card.addView(spacer(dp(12)))
            card.addView(TextView(context).apply {
                text = "Ride the craving wave"
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(4)))
            card.addView(TextView(context).apply {
                text = "Dopamine spikes peak & fade inside 60 seconds. Follow the 4-7-8 rhythm."
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
            })
            card.addView(spacer(dp(16)))

            val ringView = BreathingCountdownRingView(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(132), dp(132)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            }
            ringView.update(1f, "60s", "Inhale (4)")
            card.addView(ringView)
            card.addView(spacer(dp(14)))

            val actionBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = roundedBg(Color.parseColor(OverlayThemeTokens.CARD_INNER_HEX), dp(14).toFloat())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            actionBox.addView(tonalContextRow("TINY NEXT STEP", pinnedMicroAction))
            card.addView(actionBox)
            card.addView(spacer(dp(16)))

            card.addView(primaryEmeraldButton("Done & Study Now") {
                onCompleted()
                forceExitToFocusGuard("study_start", autoStartPomodoro = true)
            })
            card.addView(spacer(dp(8)))
            card.addView(secondaryTonalButton("Close") { dismissInternal() })

            activeTimer = object : CountDownTimer(60_000L, 200L) {
                override fun onTick(millisUntilFinished: Long) {
                    val elapsedSec = ((60_000L - millisUntilFinished) / 1000L).toInt()
                    val secsLeft = ((millisUntilFinished + 999L) / 1000L).toInt().coerceAtLeast(1)
                    val cyclePos = elapsedSec % 19 // 4 inhale + 7 hold + 8 exhale
                    val phaseLabel = when {
                        cyclePos < 4 -> "Inhale (4)"
                        cyclePos < 11 -> "Hold (7)"
                        else -> "Exhale (8)"
                    }
                    ringView.update(millisUntilFinished / 60_000f, "${secsLeft}s", phaseLabel)
                }
                override fun onFinish() {
                    ringView.update(0f, "Calm", "Wave passed")
                    onCompleted()
                }
            }.start()

            root.addView(card, centeredCardParams())
            addViewSafely(root, fullScreenParams(focusable = true))
        }
    }

    // ---------- Flagship UI builders ----------

    private fun createBackdropRoot(style: OverlayBackdropStyle): FrameLayout = FrameLayout(context).apply {
        setBackgroundColor(Color.parseColor(OverlayThemeTokens.backdropColorHexFor(style)))
    }

    private fun createGlassModalCard(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(22), dp(22), dp(22), dp(18))
        background = glassCardBg(dp(28).toFloat())
        elevation = dp(24).toFloat()
    }

    private fun glassCardBg(radius: Float): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radius
        setColor(Color.parseColor(OverlayThemeTokens.CARD_SURFACE_HEX))
        setStroke(dp(1), Color.parseColor(OverlayThemeTokens.CARD_BORDER_HEX))
    }

    private fun compactPillBadge(label: String): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(5), dp(12), dp(5))
        background = roundedBg(Color.parseColor(OverlayThemeTokens.BADGE_BG_HEX), dp(50).toFloat())
        addView(accentDot(dp(6), OverlayThemeTokens.BREATHING_RING_HEX))
        addView(spacerW(dp(7)))
        addView(TextView(context).apply {
            text = label
            setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_SUBTLE_HEX))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
    }

    private fun accentDot(sizePx: Int, hex: String): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(hex))
        }
    }

    private fun tonalContextRow(tag: String, title: String, subtitle: String? = null): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply {
                text = tag
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.08f
            })
            addView(spacer(dp(2)))
            addView(TextView(context).apply {
                text = title
                setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            if (!subtitle.isNullOrBlank()) {
                addView(TextView(context).apply {
                    text = subtitle
                    setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_MUTED_HEX))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                })
            }
        }

    private fun hairlineDivider(): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            1
        ).apply {
            topMargin = dp(9)
            bottomMargin = dp(9)
        }
        setBackgroundColor(Color.parseColor("#18FFFFFF"))
    }

    private fun primaryEmeraldButton(label: String, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label
        setTextColor(Color.parseColor(OverlayThemeTokens.PRIMARY_BUTTON_TEXT_HEX))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        background = roundedBg(Color.parseColor(OverlayThemeTokens.PRIMARY_BUTTON_HEX), dp(16).toFloat())
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48))
        setOnClickListener {
            it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            onClick()
        }
    }

    private fun secondaryTonalButton(label: String, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label
        setTextColor(Color.parseColor(OverlayThemeTokens.TEXT_PRIMARY_HEX))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        background = roundedBg(
            Color.parseColor(OverlayThemeTokens.SECONDARY_BUTTON_HEX),
            dp(14).toFloat(),
            Color.parseColor(OverlayThemeTokens.SECONDARY_BUTTON_BORDER_HEX),
            1
        )
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44))
        setOnClickListener {
            it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            onClick()
        }
    }

    private fun roundedBg(fillColor: Int, radius: Float, strokeColor: Int = 0, strokeWidth: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(fillColor)
            if (strokeWidth > 0) setStroke(strokeWidth, strokeColor)
        }

    private fun spacer(h: Int): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, h)
    }

    private fun spacerW(w: Int): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(w, 1)
    }

    private fun centeredCardParams(): FrameLayout.LayoutParams =
        FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ).apply {
            val margin = dp(20)
            setMargins(margin, margin, margin, margin)
        }

    private fun fullScreenParams(focusable: Boolean): WindowManager.LayoutParams {
        val baseFlags = if (focusable) {
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        val blurFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        } else 0
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            baseFlags or blurFlag,
            PixelFormat.TRANSLUCENT
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                blurBehindRadius = 48
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun topBannerParams(focusable: Boolean, yOffsetDp: Int): WindowManager.LayoutParams {
        val flags = if (focusable) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        return WindowManager.LayoutParams(
            context.resources.displayMetrics.widthPixels - dp(28),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(yOffsetDp)
        }
    }

    private fun wrapTopBannerParams(yOffsetDp: Int): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(yOffsetDp)
        }
    }

    fun dismissSafeVolumePill() {
        mainHandler.post {
            if (!isDistractionOverlayShowing) {
                dismissInternal()
            }
        }
    }

    private fun addViewSafely(view: View, params: WindowManager.LayoutParams) {
        if (!canDraw()) return
        runCatching {
            view.alpha = 0f
            view.scaleX = 0.96f
            view.scaleY = 0.96f
            windowManager.addView(view, params)
            currentView = view
            view.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(200L)
                .start()
        }
    }

    private fun scheduleAutoDismiss(delayMillis: Long) {
        autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable { dismissInternal() }
        autoDismissRunnable = r
        mainHandler.postDelayed(r, delayMillis)
    }

    private fun dismissInternal() {
        autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        autoDismissRunnable = null
        activeTimer?.cancel()
        activeTimer = null
        currentView?.let { v ->
            if (v.isAttachedToWindow) {
                runCatching { windowManager.removeView(v) }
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
        currentTintView?.let { v ->
            if (v.isAttachedToWindow) {
                runCatching { windowManager.removeView(v) }
            }
        }
        currentTintView = null
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
}
