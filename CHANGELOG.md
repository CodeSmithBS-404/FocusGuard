# Changelog

All notable changes to **FocusGuard** are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html) (`MAJOR.MINOR.PATCH`) managed centrally in [`version.properties`](version.properties).

---

## [4.2.0] - 2026-12-24

### Added
- **Full `+ Add Apps` Picker & Study App Whitelist (`AppPickerBottomSheet`):**
  - Searchable, categorized installed-app picker (*All · Most Used · Social & Video · Games · Browsers*) with cached icons and today's usage right in **Guard > Tracked Apps**.
  - Dedicated **Always Allowed (Study Apps)** whitelist picker so study tools are never blocked during Focus Lock, Extreme Mode, or Bedtime.
- **App Groups (Shared Daily Budgets, Room v9 `MIGRATION_8_9`):** Group apps (e.g., Instagram + X + Reddit) under one shared daily budget so switching apps can't bypass limits.
- **Quick "Block Now" Focus Shield:** 1-tap `15m · 30m · 1h` instant lock inside **Home** and **Guard** with automatic expiry.
- **Impulse-Burst Guardian (Engine v2):** Detects rapid phone checking (4+ unlocks or switching across 2+ distraction apps in 10 minutes) and feeds live signals into the Neural Brain.
- **Weekly Progress Report Card (Activity Tab):** Shows hours reclaimed, focus hours, urges beaten, ear safety %, and top app at a glance.
- **System Self-Check (`FullSelfCheckCard`):** 1-tap live checklist in **Settings** verifying permissions, live volume cap readout, and background monitor heartbeat.
- **Unit Tests:** Added `V42CoreEnginesTest` and expanded `VolumeGuardPolicyTest` covering speaker + headphone `shouldClampNow`, `700ms` guard, `45s` rate limit, App Groups, Impulse Burst, and Neural training.

### Fixed
- **Volume Limiter & Strict Volume Lock (Headphones + Speaker):**
  - Fixed the `connected &&` bug that blocked **Apply Cap to Built-in Speaker** and fixed `shouldInterceptVolumeUpKey` so **Strict Volume Lock** intercepts Volume-Up on speaker too when enabled.
  - Added unified `VolumeCeilingMath.shouldClampNow(...)` used by BOTH `HeadphoneMonitor` and `FocusAccessibilityService`, live DataStore collection inside `FocusAccessibilityService.onServiceConnected()`, `ContentObserver` silent fallback for OEMs that delay `VOLUME_CHANGED_ACTION`, `180ms` Bluetooth Absolute Volume verification recheck, `700ms` self-clamp guard, `45s` feedback rate limit, and a live **Output / Media Vol + Test Cap** button inside **Guard > Ear Health**.
- **Real Detox Baselines & Uninstalled Apps:** Stopped fabricating `90m / 12 opens` baselines and excluded uninstalled apps (showing honest `"Collecting data (Day X/7)"` until 2+ real days exist).
- **Neural Brain Live Training:** Wired online SGD training + weight persistence directly into Pomodoro completions and rapid re-entry blocks (in addition to interventions/snoozes).

### Changed
- **Unified `FocusSwitch` & Flagship Logo:** Replaced all remaining raw Material `Switch` calls across the app with one spring-animated **`FocusSwitch` (`46×26dp`)**.
- **Brand-New Lens-Shield F-Prism App Logo:** Updated adaptive foreground, deep obsidian-to-indigo gradient background, and Android 13+ monochrome icon.
- **Obsidian & Electric Slate-Teal Default Theme:** Upgraded default dark tokens (`#0A0B0E` base, `#14171E` matte cards, `#232834` borders, `#4F8CFF` / `#38BDF8` accents) while keeping all 12 palettes and 4 Surface Modes intact.

---

## [4.1.0] - 2026-12-23

### Changed
- **Simplified 4-Tab Navigation (`Home · Focus · Guard · Activity`):**
  - **Home:** Streamlined into a calm **3-card Daily Cockpit** (*Today Overview*, *Quick Focus* with `25m`/`50m` buttons + compact **Pause Guard (30m)** toggle, and *Up Next* combining your Pinned Note + next tasks). Removed `"events synced"` dev text and excess card clutter.
  - **Focus:** Reordered into **`Timer` | `Habits` | `Notes & Goals`** — Pomodoro + Desk Clock + 4-track Soundscape + quick *Urge Reset* & *20-20-20 Rest* actions live in `Timer`, Habits in `Habits`, and full Pinned Notes CRUD + Goals & Tasks in `Notes & Goals`.
  - **Guard:** Added top-level **Pause All Pop-Ups** switch (2h mute) and grouped controls into **4 neat collapsible cards** (*Tracked Apps & Limits*, *Adaptive Detox & Schedules*, *Ear Health (60/60)* auto-expanding only when headphones connect, and *Extreme Mode & Focus Pass* with quick 15m Study Pass).
  - **Activity:** Renamed *Insights* header to *Activity* with a calm `"Screen time & daily patterns"` subtitle.
- **Redesigned Compact Over-App Pop-Up Sheet:** Shows at most **ONE** concise context line (Pinned Note if set, else next task/habit), primary **Close & Study** button, and compact secondary row (**Just Close** | **+10m More** or **+15m Study Pass**).
- **Calm Default Limits:** Soft Reminder `20m` · Pop-Up Limit `30m` · Daily Cap `90m` · Cooldown `5m` · Min Gap Between Pop-Ups `15m`; Bedtime Wind-Down, Auto-Safe Volume Limiter, Pre-Open Speed Bump, and Dim Veil now default to **OFF**.

### Fixed
- **Killed Looping `"Safe Ear Cap · 60% Max"` Toast:** Strictly filtered `VOLUME_CHANGED_ACTION` to `AudioManager.STREAM_MUSIC` (dropping `-1` and non-music streams), removed generic `TYPE_USB_DEVICE` from headphone routing, rejected `TYPE_BUILTIN_EARPIECE`/`TYPE_BUILTIN_SPEAKER`, kept `ContentObserver` strictly passive (zero background toasts), raised self-clamp suppression to `1,000ms`, and enforced a **60-second** toast cooldown.
- **Stopped Automatic Screen Brightness Dimming:** Disabled the passive low-stimulation dimming veil, enforced `WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE` on every overlay window, and switched overlay cleanup to synchronous `removeViewImmediate()`.
- **Stopped Double Alerts & Contradictory Headers:** Each trigger now fires **one** clean signal (overlay if permitted, otherwise notification — never both), enforced `minPopupGapMinutes` + full snooze/study-pass suppression in `SessionTracker`, and dynamically matched overlay badges (`BEDTIME WIND-DOWN` with **Pause Bedtime Tonight**, `STUDY LOCK`, `HABIT GATE`, `EXTREME LOCK`, or `30M ON YOUTUBE`).
- **Fixed `0/100` Health Scores & Inflated Opens:** Wired `HealthScoreCalculator` (smooth floor `15`, Ear Health defaults to `100` inside safe limits) into `HomeViewModel`, and hardened `TodayActivityAggregator` to deduplicate overlapping delta scans and ignore transient overlay/own-package bounces.
- **Unit Tests:** Updated `VolumeGuardPolicyTest` and added `HealthAndPopupRulesTest`.

---

## [4.0.0] - 2026-12-23

### Added
- **On-Device Neural Adaptive Engine (`NeuralAdaptiveEngine`, <50 KB, 100% Local):**
  - Pure-Kotlin 2-layer feed-forward network (11 normalized input features → 12 ReLU hidden neurons → 5 sigmoid output heads) trained online with bounded SGD + L2 regularization and strict NaN/explosion clamping.
  - Predicts **Live Relapse Risk (0–100%)** (proactively raising speed-bump pause from 3s → 7s at ≥75% risk), runs a contextual bandit across 4 intervention strategies (*Breathing Pause*, *Habit-Swap Prompt*, *Pinned Note Recall*, *Quick Auto-Exit*), and exposes a dynamic **Smart Tapering Multiplier**.
  - Added transparent **Neural Brain** card in **Guard** and **Reset Neural Weights** button in **Settings**.
- **Upgraded Recovery Engine (Habit-Swap & Anchor Gate):**
  - Over-app intervention pop-ups now display your top uncompleted **2-Minute Starter Habit** with a 1-tap **Swap** button directly to Focus.
  - Added **Habit-to-Unlock (Morning Anchor Gate)** toggle locking tracked distraction apps until your Anchor Habit is checked off.
- **New "Focus" Tab (`Habits` | `Pomodoro` | `Goals & Tasks`):**
  - Evolved the **Study** bottom tab into **Focus** with a **4-Step Guided Habit Wizard**, **66-Day Habit Formation Strength (%)**, 7-day interactive dot strip, weekly-freeze-protected streak, **2-Min Starter** vs **Full Done** completion, time-of-day stacks (*Morning*, *Study/Work*, *Evening*, *Anytime*), and structured **Goals & Milestones**.
- **AI Planner Chatbot + 1-Tap Direct Transfer Cards (`AiPlannerSheet`):**
  - Subtle sparkle button in **Home**, **Focus**, and **Notes** headers opening a hybrid AI Planner:
    - **Offline Smart Mode (Default, Zero Internet):** Parses natural study/habit/note/goal prompts offline in Airplane Mode.
    - **Optional Gemini REST Mode (BYO Free-Tier Key):** Lightweight `HttpURLConnection` client (`X-goog-api-key` header) with Android Keystore **AES-256-GCM** encrypted key vault, model presets (`gemini-3.8-flash`, `gemini-4-hydrogen`, `gemini-3.5-flash-lite`), custom model field, and opt-in context toggle (OFF by default).
  - Generates typed **Transfer Cards** (`NOTE`, `GOAL`, `HABIT`, `TASK`) with 1-tap **Transfer**, **Save & Pin**, **Transfer All (N)**, and **Transferred ✓ · View**.
- **Upgraded 4-Track Offline Soundscape Player:**
  - Zero-asset synthesized **Warm Brown**, **Gentle Rain**, **Soft Pink**, and **Deep Study Hum** with animated equalizer bars and a live safe-volume slider (capped ≤50%).
- **Room Database v8 (`MIGRATION_7_8`):** Safe in-place migration adding `habits`, `habit_logs`, `goals`, `goal_milestones`, `neural_feedback`, and `ai_chat_messages`.
- **Unit Tests:** Added `ForegroundAppCoordinatorTest`, `VolumeGuardPolicyTest`, `NeuralAdaptiveEngineTest`, and `HabitAndAiPlannerTest`.

### Fixed
- **Over-App Exit Loop Eliminated:** Added synchronized `ForegroundAppCoordinator` with a 4-second exit grace window, 1.5s overlay trigger debounce, genuine away confirmation before Bounce-Back Re-Entry cooldown, single-execution exit pipeline, Accessibility/polling arbitration, and PiP non-fullscreen safety.
- **"Safe Ear Cap · 60% Max" Loop & Disconnected-Headphone Bug Eliminated:** Added `VolumeGuardPolicy` + strict live media routing check (`getAudioDevicesForAttributes` on API 33+), `ACTION_AUDIO_BECOMING_NOISY` / `ACTION_HEADSET_PLUG` / `BluetoothA2dp` disconnect receivers, `600ms` self-clamp suppression, `flags = 0` on background clamps, and 5-second toast rate limiter with active Toast cancellation.
- **Guard UI Polish:** Added sleek `CompactSwitch` (`Auto Force-Exit` toggle cleanly aligned), flush `SegmentedPillBar` for *Pine / Soft Dim / Amber*, slim circular-thumb `SlimPercentSlider` with live `%` pill, tactile overlay haptics + fade/scale enter animations + top handle pill, and switched to `Icons.AutoMirrored.Rounded.VolumeDown`/`VolumeOff`.

---

## [3.5.0] - 2026-12-22

### Added
- **Visible Adaptive Detox Plan Card in Guard (`AdaptiveDetoxPlanCard`):**
  - Added a prominent **Adaptive Detox Plan** deck right at the top of the **Guard** tab featuring a master active/pause toggle + stage/pace badge, visual **5-Stage Toughness Ladder** (`1 Aware · 2 Pause · 3 Traffic · 4 Rewire · 5 Master`), single-line **Pace Picker** chips (*Gentle -8%*, *Balanced -12%*, *Focused -18%*), real **7-Day Baseline & Live Tapering Summary** with a **Recalculate** button, and 4 integrated friction toggles (*Pre-Open Speed Bump*, *Daily Open / Traffic Caps*, *Low-Stimulation Dim Veil*, *Intention & Trigger Check*).
- **Compact Detox Progress Card on Home:**
  - Shows current Recovery Stage, `% reduction vs. baseline` (time & opens), and clean-day streak right above **Surf an Urge**, tapping directly into the Guard tab.
- **Live Friction Toggle Wiring (`UsageMonitorService` + DataStore):**
  - Wired the new DataStore toggles cleanly into the background service to gate Pre-Open Speed Bumps, Daily Open Traffic Caps, Intention Trigger logging, and the ≥70% Dopamine-Drain Veil without modifying the Room v7 schema.

### Fixed
- **Huge Empty Bottom Scroll Gap Across All Tabs:**
  - Removed doubled `104.dp` bottom padding inside `Home`, `Guard`, `Insights`, `Notes`, and `Study` Tasks (root `Scaffold` already supplies `innerPadding`) and set `contentWindowInsets = WindowInsets(0, 0, 0, 0)` on nested `Scaffold`s (`Study`, `Notes`). Every tab now scrolls cleanly ~`20.dp` above the bottom navigation bar.
- **Guard > Scheduled Focus Routines (`+ Add` Button):**
  - Weighted the title row and applied single-line `contentPadding` on `+ Add` so it never stacks vertically.
- **Guard > Normal Mode Backdrop Selector Chips:**
  - Shortened labels to crisp centered pills (**Pine**, **Soft Dim**, **Amber**) with `12.sp`, `maxLines = 1`, `softWrap = false` and zero clipping on narrow phones.
- **Guard > Tracked Apps Subtitle & Header:**
  - Reformatted app row subtitles to a compact single line (`10m / 15m · Cap 30m · 5m lock`) with `12.sp`, `maxLines = 1`, and `TextOverflow.Ellipsis` to eliminate orphan `"5m"` wraps; added clean top breathing space to the `Tracked Apps` / `Scan Apps` header.
- **Guard > Headphone 60/60 Card:**
  - Replaced all 6 repeated headphone icons with distinct Material Rounded icons (`Timer`, `VolumeDown`, `Lock`, `Speaker`, `WarningAmber`, `VolumeOff`).
  - Removed the stray right-end Material 3 stop indicator dot on both the headphone volume cap and daily recreational budget sliders (`drawStopIndicator = {}`, `thumbTrackGapSize = 0.dp`).
- **Home > Surf an Urge Card:**
  - Tightened subtitle to `"4-7-8 breathing to outlast cravings"` (`maxLines = 2`) with zero mid-word clipping.
- **Guard > Extreme Mode Toolkit Buttons:**
  - Polished single-line labels and padding so *Instant Guard* and *Uninstall Lock* / *Disable Lock* never wrap awkwardly.

---

## [3.4.0] - 2026-12-22

### Fixed
- **Midnight Rollover Bug ("1m on Instagram" firing "Daily cap reached"):**
  - Tracked `currentTrackingDate: LocalDate` in both `UsageMonitorService` and `UsageHistoryRepository`, registered `ACTION_DATE_CHANGED`, `ACTION_TIME_CHANGED`, and `ACTION_TIMEZONE_CHANGED`, and added `SessionTracker.resetAllDailyState()`.
  - Tagged `SyncedUsageSnapshot` with `dateKey` and added `getTodayAppSecondsStrictlyForToday()` so stale yesterday totals can NEVER leak into a new day's daily cap.
- **BAL-Safe "Close & Study Now" & App-Exit Pipeline (Android 14–16 / ColorOS / Realme Safe):**
  - Removed all 13 premature `dismissInternal()` calls before `startActivity()` so the overlay stays visible during launch.
  - Wired `ActivityOptions.makeBasic()` + `MODE_BACKGROUND_ACTIVITY_START_ALLOWED` `PendingIntent` fallback (API 34+), `EXTRA_OPEN_TAB` / `EXTRA_AUTO_START_POMODORO` handling in both `onCreate` and `onNewIntent`, and `OverlayManager.notifyMainActivityResumed()` in `MainActivity.onResume()`.
  - Added 700ms exit verification with an inline OEM restriction tip + 1-tap **App Info** shortcut.
- **Real-Time Headphone Volume Cap (Zero Delay):**
  - Added `BroadcastReceiver` for `android.media.VOLUME_CHANGED_ACTION` alongside `Settings.System.CONTENT_URI` `ContentObserver`, exact integer floor math (`VolumeCeilingMath`), `FLAG_SHOW_UI`, and a 150ms re-check to defeat Bluetooth Absolute Volume lag.
  - Added opt-in hardware `KEYCODE_VOLUME_UP` intercept in `FocusAccessibilityService` (`canRequestFilterKeyEvents="true"`) with a sleek `"Safe Ear Cap · 60% Max"` floating pill (strictly headphones only, never touches calls).
- **Flagship Over-App Sheet Redesign (Zero Wireframe Neon Boxes):**
  - Deep opaque frosted scrim (`#F20B0D12` + Android 12+ `FLAG_BLUR_BEHIND`), dark neutral glass card (`#151820`, `28.dp` radius, subtle `1.dp` `#22FFFFFF` sheen), custom `BreathingCountdownRingView` radial arc & glow, borderless tonal context rows (`#1E222C`), optional **Flash-Recall** checklist snippet, and multi-function Exit buttons (**Close & Study Now**, **Close & Open Note**, **Close & Eye Rest**, **Just Close**).
- **Foreground Battery Drain:** Removed continuous `rememberInfiniteTransition` GPU animations in `Illustrations.kt` and added a 15s sync throttle on non-forced tab-switch refreshes.

### Added
- **Natural Screen Addiction Recovery & Gradual Tapering Engine (`AddictionRecoveryEngine`, Room v7 `MIGRATION_6_7`):**
  - 7-day baseline calculation (daily minutes, opens, session length, peak hours, severity), achievable Week-1 start at 90% of baseline, automatic weekly / 3-clean-day step-down, relapse-safe plateauing after 2 missed days, and 5-Stage Toughness Ladder.
  - **Pre-Open Speed Bump** (with 1-tap craving trigger chips), **Low-Stimulation Dopamine-Drain Veil** (at ≥70% cap), **60s "Urge Surfing" Panic Reset** (4-7-8 breathing on Home), **Detox Progress & Top Scroll Triggers** cards in Insights, and **Bounce-Back Re-Entry Cooldown Lock** (`2m / 5m / 10m / 15m`).
- **Per-App Custom Rules Sheet** (Soft/Hard/Daily Cap, Session Reset, Re-Entry Lock, Close Behavior: *Pop-Up / Auto-Exit / Lock Only*).
- **12 Curated 92/8 Palettes** (*Obsidian & Ice Blue* new default), new **Aperture/Horizon Prism** adaptive brand logo & PNG mipmaps, **Ear Guard Quick Settings Tile (`EarGuardTileService`)**, **Smart Daily Focus Digest (`DailyDigestWorker`)**, and **OEM Battery Usage** guidance banner.

---

## [3.3.0] - 2026-12-22

### Added
- **90/10 Neutral-Canvas Design System & 10-Palette Theme Studio:**
  - Removed the green-tinted wash from dark surfaces, cards, borders, and secondary text in favor of pure high-craft neutral surfaces (`#0B0C0F` canvas, `#14161B` primary cards, `#1D2028` elevated chips/inputs, `1.dp` `#262A34` hairline borders, `#F5F7FA` crisp primary text, `#9AA2B1` muted text).
  - Expanded Settings **Theme Studio** with **10 curated surgical accent palettes** (dual-tone swatches, instant live switch, DataStore persisted): *Glacier Cobalt* *(New Default)*, *Midnight Indigo*, *Warm Amber & Sand*, *Oceanic Teal*, *Botanical Sage* *(accent only)*, *Sunset Coral*, *Amethyst Dusk*, *Monochrome Minimal*, *Rose Champagne*, and *Dynamic Material You* (Android 12+ mapped onto neutral surfaces).
  - Kept all **4 Surface Modes**: *Follow System / Light / Dark / Pure AMOLED Black*.
  - Refined **over-app alert pop-ups** to dark neutral glass (`#101513` / `#161E1A`) with calm Emerald Green border (`#2ECC71`) and CTA (`#22C55E`).
  - Updated Home Screen Widget to neutral dark `#14161B` with Glacier Cobalt accents.
- **R8-Optimized Signed Release APK Pipeline:**
  - Switched GitHub Actions (`.github/workflows/build-apk.yml`) from unoptimized `assembleDebug` to **R8-optimized, resource-shrunk `assembleRelease`** with hardened `proguard-rules.pro` and the exact same permanent signing keystore (`app/signing/focusguard-dev.jks`) for dramatically smoother Jetpack Compose performance and seamless in-place updates.
- **Room v5 Historical Usage Cache & Incremental Delta Scanner (`MIGRATION_4_5`):**
  - Added `cached_daily_usage` table storing immutable completed past days (`yesterday` through `6 days ago`) so FocusGuard never re-parses 20,000+ raw `UsageEvents` repeatedly.
  - Upgraded `UsageHistoryRepository` and `TodayActivityAggregator` to scan only new delta events (`queryEvents(lastScannedTs, now)`) for Today's Activity.
- **Singleton Async Downsampled `AppIconCache`:**
  - Shared `LruCache<String, ImageBitmap>(120)` loading `96×96px` icons asynchronously on `Dispatchers.IO` with negative caching for missing packages.

### Fixed
- **Full-Screen Desk Clock Controls (`FocusClockActivity`):** Balanced bottom control row (`Pause`/`Resume` pill, `+5m`, `Soundscape`, `Close`/`Exit` `48.dp` buttons) so the Exit button never squeezes into an empty pill.
- **Home Quick Focus Card:** Isolated 1-second timer countdown into a leaf composable (`QuickFocusCard`) with compact buttons and `TextOverflow.Ellipsis` so `"24:21 · 0d streak"` never clips against `Start`/`Open`.
- **Bottom Navigation Clearance:** Applied `104.dp` bottom clearance across `Home`, `Insights`, `Guard`, `Notes`, `Study` Tasks, and `Settings` so bottom cards never slice behind the navigation bar.
- **Accurate Yesterday Comparison & Formatting:** Compares Today against yesterday's **same time-of-day** (via cached hourly buckets) and formats diffs ≥ 60m cleanly as hours + minutes (e.g., `↓ 6h 14m vs yesterday`, never `374m` or `"yest"`).
- **Accurate App Opens Counter:** Stopped inflating `App Opens` from intra-app activity jumps and transient `com.android.systemui` notification shade pulls — now counts only genuine package switches or post-screen-off/unlock resumes.
- **Guard Tracked Apps Sorting:** Sorted **Installed Apps First** and moved uninstalled suggestions into a collapsed `"Not installed (N)"` expandable section.
- **Material 3 Stop-Indicator Dots:** Added `gapSize = 0.dp` and `drawStopIndicator = {}` on `LinearProgressIndicator` across Home, Insights, Onboarding, and Desk Clock.
- **Battery & Recomposition Optimization:** Marked UI state models `@Immutable`, added `contentType` to `LazyColumn`s, backed off neutral `UsageMonitorService` polling to `10s` (`30s` with Instant Guard), active distraction polling to `3s`, and batched Room flushes every `2 minutes` (plus app switch and screen-off).

---

## [3.2.0] - 2026-12-22

### Added
- **Natural Color System & 6 In-App Color Theme Variations:**
  - Retired the crimson/red theme in favor of calm, organic **Botanical Sage** (`#101412` warm deep charcoal-pine base, `#181E1B` elevated cards, `#29332D` hairline borders, `#5FA882`/`#74BC96` Eucalyptus Sage primary, `#D6C6B2` Warm Linen/Sand secondary, `#6CA6B0` Soft River Teal).
  - Visual **Color Theme Variations Picker** in Settings > Appearance (persisted in DataStore, instant live switch): *Botanical Sage* (Default), *Nordic Slate*, *Warm Clay & Sand*, *Forest Moss*, *Twilight Lavender*, and *Material You Dynamic Wallpaper* (Android 12+, gracefully disabled on older versions).
  - **Surface Mode Selector:** *Follow System / Light / Dark / Pure AMOLED Black*.
  - Kept all over-app alert pop-ups **soothing Forest/Emerald Green**, updating the default full-screen blocking backdrop wash to calm **Frosted Pine** (*Frosted Pine / Soft Dark Dim / Warm Amber*).
- **Brand-New Concentric Focus-Lens App Icon:** Minimal geometric outer focus lens + botanical horizon wave + organic leaf-spark strictly within the 66dp safe circle on a deep Pine-to-Slate gradient (`ic_launcher_*.xml`, Android 13+ `<monochrome>`, regenerated `mdpi`–`xxxhdpi` PNG fallbacks, and matching pure-white `ic_notification_status.xml`).
- **Digital Wellbeing-Style "Today's Activity & Recent Usage":**
  - Prominent **Today's Activity** card on Home + dedicated segmented view in Insights (*Today's Activity* | *Weekly & Heatmap*).
  - Real `UsageEvents` parser (`TodayActivityAggregator`) computing Total Screen Time Today with **vs. yesterday delta pill**, **Phone Unlocks** (`KEYGUARD_HIDDEN`), **Total App Opens**, **Hourly Activity Bar Chart** (12 AM → Now), sorted **Used Apps Breakdown** (real icons, opens count, category badges, 1-tap quick dialog to set Daily Timer or track as distraction app), and merged **Chronological Timeline**.
- **Lock-Screen Pomodoro & Full-Screen Desk Clock (`FocusClockActivity`):**
  - Displays directly over the lock screen (`setShowWhenLocked(true)` + `setTurnScreenOn(true)`), supports portrait & landscape, and holds `FLAG_KEEP_SCREEN_ON` **strictly while visible and actively running** (auto-clears on pause, finish, background, or exit).
  - Auto-fading Zen controls (5s timeout, tap to reveal), optional **OLED Auto-Dim** after 30s + gentle **3dp pixel shift every 60s**, and pure `#000000` background in AMOLED Black mode.
  - Lock-screen live **chronometer countdown notification** (`VISIBILITY_PUBLIC`, `setUsesChronometer(true)`, `setChronometerCountDown(true)`, zero per-second battery drain) with Android 16+ (API 36+) Live Updates promotion guard.
- **High-Value Daily-Driver Features:**
  - **Scheduled Focus Routines (Auto-Pilot):** Room `scheduled_routines` table (`MIGRATION_3_4`), `RoutineScheduleMatcher` (supports same-day & overnight windows + weekday bitmasks), and `AlarmManager` triggers.
  - **Local Offline Backup & Restore:** Pure-Kotlin zero-dependency JSON codec (`BackupSerializer`) via Android Storage Access Framework (*Export .json* / *Import .json*) — zero `INTERNET` permission.
  - **Active Break Recharge Prompts:** Rotating calm wellness checklist during Pomodoro Short/Long Breaks (*Sip water · Relax jaw & shoulders · Look 20 ft away*).
  - **App Icon Long-Press Shortcuts (`shortcuts.xml`):** *Start 25m Focus*, *Today's Activity*, and *Quick Note*.
  - **Daily Study Goal & Weekly Streak Freeze:** Configurable daily target (default `60m/day`) with Home progress bar + **1 free Streak Freeze per week**.

### Changed
- Bumped `version.properties` to `3.2.0` (`VERSION_CODE=6`) with permanent JKS signing unchanged for seamless in-place updates.
- Room database upgraded to `v4` (`MIGRATION_3_4`) preserving 100% of existing Notes, Tasks, Presets, and Usage History.

---

## [3.1.0] - 2026-12-22

### Added
- **Color System Split (Crimson Main App UI + Strictly GREEN Alert Pop-Ups):**
  - Switched the main app UI (Home, Study, Notes, Guard, Insights, Settings, Widget, and Adaptive Launcher Icon + PNG fallbacks) to a refined **Crimson / Ruby Red Dark Theme** (`#0D090A` background, `#1C1215` cards, `#3A1F26` borders, `#FF4554` / `#E53935` accents) with an optional Theme Accent selector in Settings (*Crimson Red* default).
  - Enforced a **strictly calming Emerald / Forest Green theme** (`#0D261B` / `#123524` surface, `#2ECC71` border, `#F0FDF4` text, `#22C55E` action button with `#052E16` text, `#4ADE80` breathing ring) on **ALL alert pop-up windows**, floating nudge pills, Task Due pop-ups, 20-20-20 Eye Rest modals, Headphone alerts, and Doomscroll interventions.
  - Added 1-tap **Backdrop Style** selector in Guard (*Red Stop Wash* default `rgba(165, 10, 20, 0.90)` / *Calming Green Wash* / *Dark Blur*) plus an optional 10-second non-blocking red warning tint before the full shield drops.
- **Full Pomodoro Technique Engine (Zero Drift):**
  - Complete **Focus → Short Break → Focus → ... → Long Break** state machine with configurable rounds (default `4`), phase pills (`Focus 2/4`, `Short Break`, `Long Break`), and independent *Auto-start Breaks* / *Auto-start Next Focus* toggles.
  - **Manual Time Setup** dialog (from `Custom` chip or Tune icon) with `- / +` steppers, quick chips, direct numeric keyboard entry, strict min/max validation (`Focus 1–180m`, `Short Break 1–60m`, `Long Break 5–90m`, `Rounds 2–8`), and **Save/Delete named custom presets** in Room DB.
  - Drift-free background countdown using `SystemClock.elapsedRealtime()` end-timestamps synced by `UsageMonitorService`, plus live ongoing **Pomodoro Notification** with working **Pause / Resume**, **+5 Min**, and **Skip** actions.
- **High-Impact Productivity Features:**
  - **Task-Linked Pomodoro** selector pill that auto-increments `completedPomodoros` on the linked task (`2/4 sessions`).
  - **+5 Min Flow Extension** button, **Smart Lock & Audio Sync** (auto-relax or keep breaks locked), **Urges Defeated** counter, opt-in **Focus DND** (`ACCESS_NOTIFICATION_POLICY`, calls still ring), 1-tap **Post-Session Micro-Reflection** (*Deep / Good / Distracted*), and **30-Day Study Consistency Heatmap** in Insights.
- **Call-Safe Media Auto-Pause:** Pauses Spotify/YouTube/Reels via `AUDIOFOCUS_GAIN_TRANSIENT` (`USAGE_MEDIA`), strictly aborting and releasing focus whenever `audioManager.mode` is `MODE_IN_CALL`, `MODE_IN_COMMUNICATION`, `MODE_RINGTONE`, or `MODE_CALL_SCREENING` (or voice-comm playback configs are active), plus `OnModeChangedListener` on API 31+ and a **"Test Red Screen + Media Pause (5s delay)"** diagnostic button.
- **Room Database v3 (`MIGRATION_2_3`):** Safe in-place migration adding `targetPomodoros`/`completedPomodoros` to `study_tasks`, plus `pomodoro_presets` and `focus_sessions` tables (zero data loss on upgrade).

### Fixed
- **Home Health Score Card:** Fixed `73/100` and `53/75m` wrapping onto two lines using a balanced `118.dp` ring, `Modifier.weight(1f)` right column, `maxLines = 1`, `softWrap = false`, and tabular numerals (`tnum`).
- **Status Bar Overlap on Scroll:** Added `WindowInsets.safeDrawing`, `clipToBounds()`, and opaque pinned top headers across screens so scrolling cards never bleed under the clock/battery status bar.
- **Header & Quick Focus Polish:** Replaced redundant subtitle with `"Guard Active · 22,509 events synced"` (comma-formatted) and kept `"Quick Focus"` cleanly on one line.
- **Study Hub Controls & Scroll:** Fixed Skip icon size to `24.dp` matching Reset and ensured **Offline Focus Soundscape** scrolls cleanly with bottom padding.
- **App-Specific Notifications Only:** Scoped `EyeCareWorker` and `UsageMonitorService` alerts strictly to tracked distraction apps (ignoring launchers, SystemUI, Settings, dialer, and FocusGuard itself), added *"Eye Rest: Tracked Apps & Study Only"* toggle (default on), and auto-dismissed overlays the instant the user leaves a distraction app.

---

## [3.0.0] - 2026-12-22

### Added
- **Permanent In-Place APK Signing (`app/signing/focusguard-dev.jks`):** Single persistent keystore keeping the exact same SHA-256 certificate (`30:16:79:C0:...2E`) across builds so updates install cleanly without uninstalling or losing Notes/Reminders. Supports automatic GitHub Secrets override (`ANDROID_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) and prints the APK's SHA-256 fingerprint in every GitHub Actions run.
- **Complete Material 3 Expressive UI/UX Overhaul (Dark-First + Light Mode Toggle):**
  - New **Obsidian Dark** (`#0B0F14` base, `#141A22` tonal cards, 1dp hairline borders, Mint `#34D399`, Sky `#38BDF8`, Amber `#FBBF24`, Coral `#FB7185`) plus clean **Light Mode** toggle in Settings.
  - Tabular numerals (`fontFeatureSettings = "tnum"`) across all timers, counters, and metrics to eliminate jitter.
  - **5-Tab Navigation** (*Home*, *Study*, *Notes*, *Guard*, *Insights*) + dedicated **Settings & Diagnostics** screen.
  - **Home Dashboard:** Split concentric **Screen + Ear Health ring**, Smart Modes strip, Earned Break Balance pill, animated 20-20-20 Eye Rest card, Pinned Note preview, and next reminders.
  - **Insights Screen:** Interactive 7-day Doomscroll vs. Focus chart (tap days to inspect), Reclaimed Time hero card, Peak Distraction Hour pill, WHO Headphone Volume Risk bars, and Top Distraction Apps with **real `PackageManager` app icons**.
  - **Guard Screen:** Real `PackageManager` app icons, live **`HeadphoneSafeMeter` arc gauge**, Normal Mode Force-Exit controls, and bold **Extreme Mode Control Deck**.
  - **Study & Notes Polish:** Swipe-to-complete reminders (`SwipeToDismissBox`), glowing *"PINNED TO POP-UP"* note badge, and custom Compose Canvas illustrations (*Onboarding Hero*, *Empty Notes*, *Empty Tasks*, *Eye Rest*, *Extreme Shield*).
  - **Redesigned Over-App Pop-Up Overlays:** Obsidian-to-emerald gradient backdrop with an animated breathing circle during the 10-second pause.
- **Adaptive Launcher Icon & PNG Fallbacks:** Radial emerald-to-obsidian gradient background, safe-66dp geometric shield+eye foreground, Android 13+ `<monochrome>` layer, PNG mipmap fallbacks (`mdpi`–`xxxhdpi`), and pure white silhouette `ic_notification_status.xml`.
- **Restored Opt-In Extreme Mode Toolkit (100% Privacy-First):**
  - Opt-in `FocusAccessibilityService` (`typeWindowStateChanged` only, `canRetrieveWindowContent="false"`) for ~0.1s detection, instant `GLOBAL_ACTION_HOME` exit, and Extreme-only Anti-Bypass Settings Shield.
  - Opt-in `FocusDeviceAdminReceiver` (*Uninstall Lock During Extreme Mode*) with 1-tap *Disable Uninstall Lock* when inactive.
  - Inline **Android 13+ Restricted Settings** 3-step visual guide (*App Info → three dots ⋮ → Allow restricted settings*).

### Changed
- Bumped `version.properties` to `3.0.0` (`VERSION_CODE=4`) while keeping `applicationId` permanently locked to `com.focusguard.app` and preserving Room schema `v2` (`MIGRATION_1_2`).

---

## [2.1.0] - 2026-12-22

### Added
- Consistent dev signing keystore, Normal Mode Auto Force-Exit toggle (5s countdown), 3 live verification buttons in System Diagnostics, centralized `version.properties`, versioned APK naming, 7-day CI artifact retention, `README.md`, and `CHANGELOG.md`.

### Fixed
- Consolidated notification channels into `focus_alerts_high` (`IMPORTANCE_HIGH`, heads-up, sound, vibration, `VISIBILITY_PUBLIC`) and `focus_monitor_ongoing` (`IMPORTANCE_LOW`, silent).
- Exact-alarm check with graceful fallback, brief 5-second timeout WakeLock in `TaskReminderReceiver`, edge-to-edge overlay cutout flags, and `android:testOnly="false"`.

---

## [2.0.0] - 2026-12-21

### Added
- Real Android `UsageEvents` historical usage sync (Today + past 7 days), WHO 60/60 Headphone & Ear Health Guard, Extreme Measures Mode + Audio Kill Switch, Study-to-Unlock (Dopamine Swap), 1-Tap Smart Modes, Quick Settings Tile, Home Screen Widget, Offline Study Soundscape, and 10 JUnit unit tests.

### Fixed
- Stateful 2-hour lookback foreground detection, dynamic screen-off zero-polling receiver, batched 60s Room flushes, `allowBackup="false"`, and zero `INTERNET` permission.

---

## [1.0.0] - 2026-12-21

### Added
- Initial Phases 1–4 release: Material 3 scaffold, Room DB (`Tasks`, `Notes`, `AppLimits`, `UsageLogs`), Permission Setup Wizard, Study Hub, Anti-Doomscroll Engine, Dashboard, Weekly Bar Chart, and Debug/Test Mode.
