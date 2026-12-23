# FocusGuard

> A calm, 100% offline Android anti-doomscrolling, doctor-backed screen & ear health, and study companion app.

![Version](https://img.shields.io/badge/version-4.0.0-72B0FF?style=flat-square)
![Platform](https://img.shields.io/badge/Android-API%2026--35-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.20-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square)
![Privacy](https://img.shields.io/badge/Privacy-Local--First%20%7C%20Optional%20BYO%20Gemini-0E3326?style=flat-square)
[![Build APK](https://github.com/CodeSmithBS-404/FocusGuard/actions/workflows/build-apk.yml/badge.svg)](https://github.com/CodeSmithBS-404/FocusGuard/actions/workflows/build-apk.yml)

---

## What FocusGuard Does

FocusGuard protects you from mindless scrolling on social apps (Instagram, YouTube, Snapchat, Reddit, X, TikTok, and any app you choose), enforces doctor-recommended eye and headphone safety habits, and pulls your attention back to your study tasks and pinned focus note — **100% on-device with zero internet access**.

---

## Core Features

### Anti-Doomscroll Engine, Over-App Pop-Ups & Force-Exit
- **Stateful Live Detection:** Battery-efficient `UsageStatsManager` service (`specialUse`) with 2-hour startup lookback, 10s neutral polling (`30s` with Instant Guard, `3s` on active distraction apps), 2-minute batched Room writes, and zero polling when screen is off.
- **Over-App Intervention Sheets:** Floating Soft Nudge pill and dark neutral glass full-screen Mindful Intervention with calm Emerald Green accents, animated breathing circle, **Next Study Reminder**, and **Pinned Study Note**.
- **Normal Mode Force-Exit Toggle:** Choose *Manual Force Exit* (`"Force Exit & Study"` + 10s breathing countdown before *"Snooze 5 mins"*) or *Auto Force-Exit* (5s countdown above Instagram → automatic redirect into FocusGuard).
- **Task Due Pop-Up & Intentional Launch Check-In:** High-priority alert over distraction apps when a scheduled reminder triggers, plus optional `5m / 10m / 15m` check-in.

### Doctor-Recommended Screen & Ear Health
- **20-20-20 Eye Strain Rule:** Tracks active continuous screen-on time (resetting after genuine ≥60s screen-off breaks) with an animated 20-second rest timer.
- **Daily Recreational Budget & Bedtime Wind-Down:** Separate recreational cap (default 75 min/day) + strict bedtime guard 60 minutes before sleep.
- **WHO 60/60 Headphone & Ear Health Guard:** Callback-driven `AudioDeviceCallback` + `AudioPlaybackCallback` + volume `ContentObserver` (zero polling when silent; works with screen off) featuring a live arc gauge (**Safe ≤60%**, **Caution 61–79%**, **Danger ≥80%**), optional **Auto-Safe Volume Limiter**, and **10-Min Ear Rest Cutoff**.

### Extreme Measures Mode (Opt-In Power-User Toolkit)
- **Zero-Snooze Hard App Lock** (`30m` / `1h` / `2h` / `3h`) with Phone dialer, Contacts, SMS, Clock, and user-chosen Study Apps always whitelisted.
- **Multi-Layer Audio Kill Switch (No Root):** Exclusive `AudioFocusRequest` + `STREAM_MUSIC` clamp to `0` (re-clamped on Volume Up) + volume restore + 1-tap *Bluetooth Settings*.
- **Opt-In Instant Guard & Anti-Bypass (`FocusAccessibilityService`):** Strictly `typeWindowStateChanged` with `canRetrieveWindowContent="false"` (never reads screen text/passwords). Enables ~0.1s detection, instant `GLOBAL_ACTION_HOME` exit, and Extreme-only App Info / Force Stop shielding.
- **Opt-In Uninstall Lock (`FocusDeviceAdminReceiver`):** Prevents impulsive uninstall while Extreme Mode is active, with a 1-tap *Disable Uninstall Lock* button when inactive.
- **Unlock Friction Options:** *Pure Timer Lock*, *Pledge Challenge* (120 chars, paste disabled + 30s cooldown), *Study Quiz* (3 recall questions from your Room Notes), and buried *Emergency Escape Valve* (60s hold + 2m wait).

### Study Hub & 90/10 Neutral-Canvas UI
- **Home Dashboard:** Split concentric **Screen + Ear Health** ring, 1-tap **Smart Modes** (*Deep Study*, *Exam Crunch*, *Safe Listening*, *Sleep Shield*), **Earned Break Balance**, isolated 1s **Quick Focus** card, animated 20-20-20 card, Pinned Note, and next reminders.
- **Study Hub:** Animated **Pomodoro Timer** (`25/5`, `50/10`, custom), offline synthesized **Study Soundscape** (*Soft Brown Noise* & *Gentle Rain*, ≤50% safe gain), and **Reminders** with swipe-to-complete and `AlarmManager` scheduling.
- **Notes:** CRUD, search, tag filters, inline checklists, custom empty-state art, and glowing **PINNED TO POP-UP** focus indicator.
- **Guard:** Singleton `AppIconCache` (`LruCache(120)`), **Installed Apps First** with collapsed *Not installed* group, live **Headphone 60/60 Meter**, Normal Mode Force-Exit, and **Extreme Mode Control Deck**.
- **Insights & Today's Activity:** Digital Wellbeing-style **Today's Activity** backed by Room `v5` past-day caching + incremental delta scanning — same-time-of-day vs. yesterday delta (`↓ 6h 14m vs yesterday`), unlocks, accurate app opens, hourly bar chart, used apps w/ 1-tap quick daily timer, and merged timeline — plus 7-day Scroll vs. Focus chart, 30-day Study Heatmap, Reclaimed Time, Peak Hour, and WHO Volume Risk bars.
- **Lock-Screen Desk Clock (`FocusClockActivity`):** Full-screen zen Pomodoro clock over the lock screen (`setShowWhenLocked` / `setTurnScreenOn`) with balanced 4-button controls, OLED auto-dim + 3dp pixel shift, lock-screen chronometer countdown notification (with API 36+ Live Updates guard), and strict `FLAG_KEEP_SCREEN_ON` cleanup.
- **Theme Studio & Live Diagnostics:** **90/10 Neutral-Canvas** dark design (`#0B0C0F` base, `#14161B` cards, `#262A34` borders) with **10 curated accent palettes** (*Glacier Cobalt* default, *Midnight Indigo*, *Warm Amber*, *Oceanic Teal*, *Botanical Sage*, *Sunset Coral*, *Amethyst Dusk*, *Monochrome Minimal*, *Rose Champagne*, *Material You*), **4 Surface Modes** (*System / Light / Dark / AMOLED Black*), **Offline JSON Backup & Restore**, **Daily Study Goal & Weekly Streak Freeze**, live permission status pills, Call-Safe audio readout, and `FocusGuard v3.3.0 (Build 7)`.
- **Quick Settings Tile, Home Widget & App Shortcuts:** Long-press the botanical focus-lens icon for *Start 25m Focus*, *Today's Activity*, and *Quick Note*.

---

## Privacy & Security

- **Zero `INTERNET` Permission** — Notes, tasks, routines, and usage history never leave your phone.
- **No Cloud Backups:** `android:allowBackup="false"` with explicit `data_extraction_rules.xml` & `backup_rules.xml`. Use local `.json` Export/Import anytime via Android SAF.
- **Call-Safe Audio Guard:** Strictly checks `audioManager.mode` and `activePlaybackConfigurations` before pausing media so phone/VoIP calls and ringtones are never touched.
- **Android 13+ Restricted Settings Tip:** Because sideloaded APKs restrict Accessibility / Device Admin switches by default, open **App Info → three dots (⋮) → Allow restricted settings** (also shown inline inside FocusGuard!).
- **Permanent Signing Keystore:** `app/signing/focusguard-dev.jks` guarantees the exact same SHA-256 certificate (`30:16:79:C0:...2E`) across builds for seamless **in-place updates with zero uninstalls**. Supports automatic GitHub Secrets override (`ANDROID_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).

---

## Download, Install & Releases

- **Latest Release (R8-Optimized Signed Release APK):** [GitHub Releases](https://github.com/CodeSmithBS-404/FocusGuard/releases) → download `FocusGuard-v3.4.0-b8.apk`
- **CI Builds (7-day artifacts):** [GitHub Actions](https://github.com/CodeSmithBS-404/FocusGuard/actions) — runs unit tests + Android Lint + R8 `assembleRelease` and prints the SHA-256 signing fingerprint on every build.
- **Versioning:** Centralized in [`version.properties`](version.properties) (`MAJOR.MINOR.PATCH` + strictly increasing `VERSION_CODE`). Pushing a `v*` tag auto-publishes a GitHub Release with notes from [`CHANGELOG.md`](CHANGELOG.md).
