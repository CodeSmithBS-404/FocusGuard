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
import android.widget.LinearLayout
import android.widget.TextView
import com.focusguard.app.MainActivity
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.core.permissions.PermissionHelper

/**
 * Lightweight native-View WindowManager overlay engine.
 * - Avoids ComposeView-in-Service ViewTreeLifecycleOwner crashes completely.
 * - Always executes WindowManager add/remove calls on the Main thread.
 * - Uses SYSTEM_ALERT_WINDOW to reliably float above Instagram/YouTube and force-exit to FocusGuard.
 */
class OverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null
    private var activeTimer: CountDownTimer? = null
    private var autoDismissRunnable: Runnable? = null

    private fun canDraw(): Boolean = Settings.canDrawOverlays(context)

    fun dismiss() {
        mainHandler.post { dismissInternal() }
    }

    /**
     * Kicks the user out of the current distraction app directly into FocusGuard.
     * Falls back to launching the Android Home screen if activity launch fails.
     */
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

    fun showSoftNudge(appName: String, elapsedMinutes: Int) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            val container = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), dp(12), dp(18), dp(12))
                background = roundedBg(
                    Color.parseColor("#EE1C262B"),
                    dp(28).toFloat(),
                    Color.parseColor("#E8B86D"),
                    dp(1)
                )
                elevation = dp(12).toFloat()
            }

            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(context).apply {
                text = "$appName · ${elapsedMinutes}m scrolling"
                setTextColor(Color.parseColor("#E8B86D"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
            })
            textCol.addView(TextView(context).apply {
                text = "Time for a quick eye break? Tap to dismiss."
                setTextColor(Color.parseColor("#E8EEF1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
            container.addView(textCol)
            container.setOnClickListener { dismiss() }

            val params = topBannerParams(focusable = false, yOffsetDp = 48)
            addViewSafely(container, params)
            scheduleAutoDismiss(8_000L)
        }
    }

    fun showMindfulIntervention(
        appName: String,
        elapsedMinutes: Int,
        reasonLabel: String,
        nextTaskTitle: String,
        pinnedNoteTitle: String,
        pinnedNoteBody: String,
        allowSnooze: Boolean = true,
        onSnooze: () -> Unit = {}
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()

            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(42), dp(24), dp(32))
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        Color.parseColor("#FA0E2620"),
                        Color.parseColor("#FC0B0F14"),
                        Color.parseColor("#FC090D12")
                    )
                )
            }

            root.addView(TextView(context).apply {
                text = if (allowSnooze) "MINDFUL PAUSE" else "EXTREME FOCUS SHIELD"
                setTextColor(Color.parseColor(if (allowSnooze) "#34D399" else "#FB7185"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.16f
                gravity = Gravity.CENTER
            })
            root.addView(spacer(dp(10)))

            if (allowSnooze) {
                val breathCircle = View(context).apply {
                    background = roundedBg(Color.parseColor("#2A34D399"), dp(48).toFloat(), Color.parseColor("#6634D399"), dp(2))
                    layoutParams = LinearLayout.LayoutParams(dp(72), dp(72)).apply {
                        gravity = Gravity.CENTER_HORIZONTAL
                    }
                }
                root.addView(breathCircle)
                breathCircle.animate().scaleX(1.26f).scaleY(1.26f).alpha(0.75f).setDuration(4200L).withEndAction {
                    breathCircle.animate().scaleX(0.9f).scaleY(0.9f).alpha(1f).setDuration(4200L).start()
                }.start()
                root.addView(spacer(dp(14)))
            }

            root.addView(TextView(context).apply {
                text = "$elapsedMinutes min on $appName"
                setTextColor(Color.parseColor("#F1F5F9"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            root.addView(TextView(context).apply {
                text = reasonLabel
                setTextColor(Color.parseColor("#94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                gravity = Gravity.CENTER
            })

            root.addView(spacer(dp(20)))

            root.addView(infoCard("NEXT STUDY REMINDER", "#FBBF24", nextTaskTitle, ""))
            root.addView(spacer(dp(10)))
            root.addView(infoCard("PINNED STUDY NOTE", "#34D399", pinnedNoteTitle, pinnedNoteBody))

            root.addView(spacer(dp(20)))

            val breathLabel = TextView(context).apply {
                text = if (allowSnooze) {
                    "Take a slow breath… Inhale (10s)"
                } else {
                    "Zero-bypass lock active. Return to your study focus."
                }
                setTextColor(Color.parseColor("#38BDF8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            root.addView(breathLabel)
            root.addView(spacer(dp(18)))

            val primaryBtn = Button(context).apply {
                text = "Force Exit & Study"
                isAllCaps = false
                setTextColor(Color.parseColor("#042619"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.DEFAULT_BOLD
                background = roundedBg(Color.parseColor("#34D399"), dp(18).toFloat())
                setPadding(dp(20), dp(14), dp(20), dp(14))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    dismissInternal()
                    forceExitToFocusGuard("study")
                }
            }
            root.addView(primaryBtn)

            if (allowSnooze) {
                root.addView(spacer(dp(10)))
                val snoozeBtn = Button(context).apply {
                    text = "Snooze 5 mins (10s)"
                    isAllCaps = false
                    isEnabled = false
                    alpha = 0.55f
                    setTextColor(Color.parseColor("#E8EEF1"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    background = roundedBg(
                        Color.parseColor("#1F2A31"),
                        dp(14).toFloat(),
                        Color.parseColor("#34434D"),
                        dp(1)
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    setOnClickListener {
                        onSnooze()
                        dismissInternal()
                    }
                }
                root.addView(snoozeBtn)

                activeTimer = object : CountDownTimer(10_000L, 1_000L) {
                    override fun onTick(millisUntilFinished: Long) {
                        val secs = ((millisUntilFinished + 999) / 1000).toInt().coerceAtLeast(1)
                        val cue = if (secs > 5) {
                            "Inhale slowly through your nose…"
                        } else {
                            "Exhale gently and relax your eyes…"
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

            addViewSafely(root, fullScreenParams())
        }
    }

    /**
     * Strict Normal Mode: displays a 5-second countdown directly above the distraction app,
     * then automatically force-exits into FocusGuard when the countdown hits 0.
     */
    fun showAutoForceExitCountdown(
        appName: String,
        reasonLabel: String,
        nextTaskTitle: String,
        pinnedNoteTitle: String,
        countdownSeconds: Int = 5
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()
            val safeSecs = countdownSeconds.coerceIn(3, 15)

            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(26), dp(42), dp(26), dp(36))
                setBackgroundColor(Color.parseColor("#FC0F1417"))
            }

            root.addView(TextView(context).apply {
                text = "AUTO FORCE-EXIT"
                setTextColor(Color.parseColor("#E5857B"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.14f
                gravity = Gravity.CENTER
            })
            root.addView(spacer(dp(12)))

            val countdownText = TextView(context).apply {
                text = "${safeSecs}"
                setTextColor(Color.parseColor("#E8B86D"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 64f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            root.addView(countdownText)

            val subtitleText = TextView(context).apply {
                text = "Exiting $appName in ${safeSecs}s…"
                setTextColor(Color.parseColor("#E8EEF1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            root.addView(subtitleText)

            root.addView(spacer(dp(6)))
            root.addView(TextView(context).apply {
                text = reasonLabel
                setTextColor(Color.parseColor("#9BAAB3"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                gravity = Gravity.CENTER
            })

            root.addView(spacer(dp(20)))
            root.addView(infoCard("NEXT TASK", "#E8B86D", nextTaskTitle, ""))
            root.addView(spacer(dp(10)))
            root.addView(infoCard("PINNED NOTE", "#86C7A3", pinnedNoteTitle, ""))
            root.addView(spacer(dp(22)))

            root.addView(Button(context).apply {
                text = "Force Exit Now"
                isAllCaps = false
                setTextColor(Color.parseColor("#0B291C"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.DEFAULT_BOLD
                background = roundedBg(Color.parseColor("#86C7A3"), dp(16).toFloat())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    dismissInternal()
                    forceExitToFocusGuard("study")
                }
            })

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

    fun showTaskDueOverlay(taskTitle: String, subject: String) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(16), dp(20), dp(16))
                background = roundedBg(
                    Color.parseColor("#F7171F24"),
                    dp(22).toFloat(),
                    Color.parseColor("#E5857B"),
                    dp(2)
                )
                elevation = dp(14).toFloat()
            }

            card.addView(TextView(context).apply {
                text = "TASK DUE NOW"
                setTextColor(Color.parseColor("#E5857B"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.12f
            })
            card.addView(spacer(dp(4)))
            card.addView(TextView(context).apply {
                text = taskTitle
                setTextColor(Color.parseColor("#E8EEF1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
            })
            if (subject.isNotBlank()) {
                card.addView(TextView(context).apply {
                    text = subject
                    setTextColor(Color.parseColor("#9BAAB3"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                })
            }

            card.addView(spacer(dp(12)))

            val btnRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            btnRow.addView(Button(context).apply {
                text = "Later"
                isAllCaps = false
                setTextColor(Color.parseColor("#9BAAB3"))
                background = roundedBg(Color.parseColor("#1F2A31"), dp(12).toFloat())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f).apply {
                    rightMargin = dp(8)
                }
                setOnClickListener { dismissInternal() }
            })
            btnRow.addView(Button(context).apply {
                text = "Force Exit & Study"
                isAllCaps = false
                setTextColor(Color.parseColor("#0B291C"))
                typeface = Typeface.DEFAULT_BOLD
                background = roundedBg(Color.parseColor("#86C7A3"), dp(12).toFloat())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f)
                setOnClickListener {
                    dismissInternal()
                    forceExitToFocusGuard("study")
                }
            })
            card.addView(btnRow)

            addViewSafely(card, topBannerParams(focusable = true, yOffsetDp = 56))
        }
    }

    fun showStrictStudyBlock(
        appName: String,
        reason: String,
        allowSnooze: Boolean = false,
        isExtreme: Boolean = false,
        remainingLabel: String? = null,
        pinnedNoteTitle: String? = null,
        pinnedNoteBody: String? = null
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()

            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(26), dp(42), dp(26), dp(42))
                setBackgroundColor(Color.parseColor("#FC0F1417"))
            }

            root.addView(TextView(context).apply {
                text = if (isExtreme) "EXTREME FOCUS SHIELD" else "STRICT GUARD ACTIVE"
                setTextColor(Color.parseColor(if (isExtreme) "#E5857B" else "#86C7A3"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.14f
                gravity = Gravity.CENTER
            })
            root.addView(spacer(dp(12)))
            root.addView(TextView(context).apply {
                text = "$appName is locked"
                setTextColor(Color.parseColor("#E8EEF1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            if (!remainingLabel.isNullOrBlank()) {
                root.addView(spacer(dp(6)))
                root.addView(TextView(context).apply {
                    text = remainingLabel
                    setTextColor(Color.parseColor("#E8B86D"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                })
            }
            root.addView(spacer(dp(8)))
            root.addView(TextView(context).apply {
                text = reason
                setTextColor(Color.parseColor("#9BAAB3"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                gravity = Gravity.CENTER
            })

            if (!pinnedNoteTitle.isNullOrBlank()) {
                root.addView(spacer(dp(18)))
                root.addView(infoCard("PINNED STUDY NOTE", "#86C7A3", pinnedNoteTitle, pinnedNoteBody.orEmpty()))
            }

            root.addView(spacer(dp(24)))

            root.addView(Button(context).apply {
                text = "Force Exit to FocusGuard"
                isAllCaps = false
                setTextColor(Color.parseColor("#0B291C"))
                typeface = Typeface.DEFAULT_BOLD
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                background = roundedBg(Color.parseColor("#86C7A3"), dp(16).toFloat())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    dismissInternal()
                    forceExitToFocusGuard("study")
                }
            })

            if (allowSnooze && !isExtreme) {
                root.addView(spacer(dp(10)))
                root.addView(Button(context).apply {
                    text = "Dismiss"
                    isAllCaps = false
                    setTextColor(Color.parseColor("#9BAAB3"))
                    background = roundedBg(Color.parseColor("#1F2A31"), dp(14).toFloat())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    setOnClickListener { dismissInternal() }
                })
            }

            addViewSafely(root, fullScreenParams())
        }
    }

    fun showEarSafetyOverlay(
        title: String,
        message: String,
        isDanger: Boolean,
        showBluetoothDisconnect: Boolean = true
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()

            val accentHex = if (isDanger) "#E5857B" else "#E8B86D"
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(18), dp(20), dp(18))
                background = roundedBg(Color.parseColor("#F7171F24"), dp(22).toFloat(), Color.parseColor(accentHex), dp(2))
                elevation = dp(12).toFloat()
            }

            card.addView(TextView(context).apply {
                text = if (isDanger) "HEARING RISK WARNING" else "WHO 60/60 EAR REST"
                setTextColor(Color.parseColor(accentHex))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.12f
            })
            card.addView(spacer(dp(6)))
            card.addView(TextView(context).apply {
                text = title
                setTextColor(Color.parseColor("#E8EEF1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
            })
            card.addView(spacer(dp(4)))
            card.addView(TextView(context).apply {
                text = message
                setTextColor(Color.parseColor("#9BAAB3"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            })
            card.addView(spacer(dp(14)))

            val btnRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            if (showBluetoothDisconnect) {
                btnRow.addView(Button(context).apply {
                    text = "Bluetooth Settings"
                    isAllCaps = false
                    setTextColor(Color.parseColor("#E8EEF1"))
                    background = roundedBg(Color.parseColor("#1F2A31"), dp(12).toFloat())
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply {
                        rightMargin = dp(8)
                    }
                    setOnClickListener {
                        dismissInternal()
                        PermissionHelper.launchSafely(context, PermissionHelper.bluetoothSettingsIntent())
                    }
                })
            }
            btnRow.addView(Button(context).apply {
                text = "Got it"
                isAllCaps = false
                setTextColor(Color.parseColor("#0B291C"))
                typeface = Typeface.DEFAULT_BOLD
                background = roundedBg(Color.parseColor("#86C7A3"), dp(12).toFloat())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f)
                setOnClickListener { dismissInternal() }
            })
            card.addView(btnRow)

            addViewSafely(card, topBannerParams(focusable = true, yOffsetDp = 56))
        }
    }

    fun showIntentionalLaunchPrompt(
        appName: String,
        onDurationPicked: (Int) -> Unit
    ) {
        if (!canDraw()) return
        mainHandler.post {
            dismissInternal()

            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(36), dp(24), dp(36))
                setBackgroundColor(Color.parseColor("#EB0F1417"))
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(22), dp(22), dp(22), dp(22))
                background = roundedBg(Color.parseColor("#171F24"), dp(24).toFloat(), Color.parseColor("#34434D"), dp(1))
            }

            card.addView(TextView(context).apply {
                text = "INTENTIONAL CHECK-IN"
                setTextColor(Color.parseColor("#7FB6C4"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.12f
            })
            card.addView(spacer(dp(6)))
            card.addView(TextView(context).apply {
                text = "How long do you need on $appName?"
                setTextColor(Color.parseColor("#E8EEF1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                typeface = Typeface.DEFAULT_BOLD
            })
            card.addView(spacer(dp(16)))

            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(5, 10, 15).forEachIndexed { idx, mins ->
                row.addView(Button(context).apply {
                    text = "${mins}m"
                    isAllCaps = false
                    setTextColor(Color.parseColor("#0B291C"))
                    typeface = Typeface.DEFAULT_BOLD
                    background = roundedBg(Color.parseColor("#86C7A3"), dp(14).toFloat())
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < 2) rightMargin = dp(8)
                    }
                    setOnClickListener {
                        onDurationPicked(mins)
                        dismissInternal()
                    }
                })
            }
            card.addView(row)
            card.addView(spacer(dp(10)))

            card.addView(Button(context).apply {
                text = "Nevermind — Open FocusGuard"
                isAllCaps = false
                setTextColor(Color.parseColor("#E8EEF1"))
                background = roundedBg(Color.parseColor("#1F2A31"), dp(14).toFloat())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    dismissInternal()
                    forceExitToFocusGuard("home")
                }
            })
            root.addView(card)

            addViewSafely(root, fullScreenParams())
        }
    }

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

    private fun infoCard(label: String, labelColor: String, title: String, body: String): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = roundedBg(Color.parseColor("#171F24"), dp(16).toFloat(), Color.parseColor("#243038"), dp(1))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            addView(TextView(context).apply {
                text = label
                setTextColor(Color.parseColor(labelColor))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.1f
            })
            addView(spacer(dp(4)))
            addView(TextView(context).apply {
                text = title
                setTextColor(Color.parseColor("#E8EEF1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
            })
            if (body.isNotBlank()) {
                addView(spacer(dp(3)))
                addView(TextView(context).apply {
                    text = body
                    setTextColor(Color.parseColor("#9BAAB3"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    maxLines = 3
                })
            }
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

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
}
