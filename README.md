# FocusGuard

> A calm, 100% offline Android anti-doomscrolling, doctor-backed screen & ear health, and study companion app.

![Version](https://img.shields.io/badge/version-2.1.0-86C7A3?style=flat-square)
![Platform](https://img.shields.io/badge/Android-API%2026--35-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.20-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square)
![Privacy](https://img.shields.io/badge/Privacy-100%25%20Offline%20%7C%20No%20Internet-1E3E2E?style=flat-square)
[![Build APK](https://github.com/CodeSmithBS-404/FocusGuard/actions/workflows/build-apk.yml/badge.svg)](https://github.com/CodeSmithBS-404/FocusGuard/actions/workflows/build-apk.yml)

---

## What FocusGuard Does

FocusGuard protects you from mindless scrolling on social apps (Instagram, YouTube, Snapchat, Reddit, X, TikTok, and any app you choose), enforces doctor-recommended eye and headphone safety habits, and gently pulls your attention back to your active study tasks and pinned focus note — all **100% on-device with zero internet access**.

---

## Core Features

### Anti-Doomscroll Engine, Over-App Pop-Ups & Force-Exit
- **Stateful Live Detection:** Foreground `UsageStatsManager` service (`specialUse`) with a 2-hour startup lookback and cooldown-aware continuous session tracking so quick app-switching never resets your timer.
- **Escalating `WindowManager` Overlays (Zero Accessibility Needed):**
  - *Soft Nudge (default 10m):* Floating top pill with elapsed time and eye-break reminder.
  - *Normal Mode Intervention (default 15m or Daily Cap):* Full-screen calm overlay showing elapsed time, your **Next Study Reminder**, and your **Pinned Study Note**.
  - *Normal Mode Force-Exit Toggle:* Choose **Manual Force Exit** (default — prominent *"Force Exit & Study"* button + 10s breathing countdown before *"Snooze 5 mins"* unlocks) or **Auto Force-Exit** (5s countdown pop-up, then automatically kicks out into FocusGuard).
  - *Task Due Pop-Up:* Immediately appears over distraction apps when a scheduled reminder triggers.
  - *Intentional Launch Prompt (optional):* Quick 2-tap check-in asking how long you need (`5m` / `10m` / `15m`).

### Doctor-Recommended Screen Health
- **20-20-20 Eye Strain Rule:** Tracks active continuous screen-on time (resetting after a genuine ≥60s screen-off break) and fires high-priority reminders with a 20-second dashboard micro-timer.
- **Daily Recreational Screen Budget:** Tracks recreational/social time separately from total screen time with customizable healthy caps (default 75 min/day).
- **Bedtime Wind-Down Guard:** Automatically activates strict blocking and sends a sleep-hygiene alert 60 minutes before target bedtime.

### WHO 60/60 Headphone & Ear Health Guard
- **Universal Audio Output Detection:** Callback-driven `AudioDeviceCallback` + `AudioPlaybackCallback` + volume `ContentObserver` (works across Spotify, YouTube, Instagram, games, even with the screen off; zero polling when silent).
- **Safe / Caution / Danger Zones:**
  - *Safe (≤60%):* Recommends a 10-minute quiet break after 60 continuous minutes.
  - *Caution (61–79%):* Weighted exposure tracking + amber status.
  - *Danger (≥80%):* High-volume hearing risk warning after 3 minutes (or instant in Extreme Ear Guard).
- **Auto-Safe Volume Limiter (optional):** Gently steps headphone volume back to your safe cap (45–75%).

### Extreme Measures Mode (Explicitly User-Activated)
- **Zero-Snooze Hard App Lock** for `30m` / `1h` / `2h` / `3h Exam`, with Phone dialer, Contacts, SMS, Clock, and user-chosen Study Apps always whitelisted.
- **Multi-Layer Audio Kill Switch (No Root):** Holds exclusive `AudioFocusRequest` to pause media, clamps `STREAM_MUSIC` to `0` (re-clamping on Volume Up), restores volume afterward, and provides a 1-tap *Bluetooth Settings* button.
- **Unlock Friction Options:** *Pure Timer Lock*, *Pledge Challenge* (120-character reflection, paste disabled + 30s cooldown), *Study Quiz* (3 recall questions generated from your Room Notes), plus a buried *Emergency Escape Valve* (60s hold + 2m wait).

### Study Hub
- **Quick Notes & Checklists:** Full CRUD, live search, tag filters, inline checkboxes, and **Pin as Study Focus** (automatically shown inside anti-doomscroll interventions).
- **Study Reminders (`AlarmManager`):** Tasks with priority, subject tag, and recurrence (*Once*, *Daily*, *Weekdays*), exact-alarm check with graceful fallback, and reboot rescheduling.
- **Pomodoro Study Timer:** `25/5`, `50/10`, and custom focus intervals wired to Strict Study Lock, streak tracking, and Study-to-Unlock earning.
- **Offline Study Soundscape:** Programmatically synthesized `AudioTrack` *Soft Brown Noise* & *Gentle Rain* (zero bundled MP3s, zero internet, capped ≤50% headphone level, auto-pauses on Ear Rest breaks).
- **Study-to-Unlock (Dopamine Swap):** Optional mode where social apps stay locked until you earn break minutes from Pomodoro blocks or completed tasks.

### Dashboard, Insights, Tile, Widget & Diagnostics
- **Real 7-Day Android Usage History:** Parses `UsageEvents` directly from local midnight (`00:00`) for exact **Today + 7-Day** stats, Weekly Doomscroll vs. Study bar chart, Estimated Hours Reclaimed, Top Distraction Apps, Peak Distraction Hour, and 7-Day Headphone Volume Risk Breakdown.
- **1-Tap Smart Modes:** *Deep Study*, *Exam Crunch*, *Safe Listening*, and *Sleep Shield*.
- **Quick Settings Tile (`TileService`) & Home Screen Widget:** Toggle Deep Study from the Android shade or launch Pomodoro and inspect Screen/Ear scores and Streak from your home screen.
- **System Health & Live Monitor:** Live green/red status indicators, current detected app & audio device/volume, app version (`FocusGuard v2.1.0 (Build 3)`), and 3 instant live verification buttons (*Test Notification Now & in 10s*, *Test Over-App Pop-Up 5s*, *Test Auto Force-Exit 5s*).

---

## Privacy & Security First

- **Zero `INTERNET` Permission:** Personal study notes, checklists, tasks, and usage history can never leave your device.
- **No Cloud or ADB Backups:** `android:allowBackup="false"` with explicit `data_extraction_rules.xml` and `backup_rules.xml` exclusions.
- **Play-Protect-Clean Permissions:** No Accessibility Service, no Device Admin, no SMS/Contacts read permissions, and `android:testOnly="false"`.
- **Hardened Components:** Explicit `android:exported` flags, `PendingIntent.FLAG_IMMUTABLE` everywhere, `R8`/ProGuard log stripping on release builds.
- **Ultra-Low Battery:** Dynamic `ACTION_SCREEN_OFF` / `ACTION_SCREEN_ON` receiver pauses screen polling completely while locked; adaptive polling (`5s` neutral / `2s` distraction); batched 60s Room DB flushes.

---

## Tech Stack & Project Structure

| Layer | Libraries / APIs |
| :--- | :--- |
| **Language & UI** | Kotlin `2.0.20`, Jetpack Compose (BOM `2024.09.03`), Material 3 (Dark-first) |
| **Persistence** | Room `2.6.1` (KSP, schema v2 + `MIGRATION_1_2`), DataStore Preferences `1.1.1` |
| **Concurrency & Background** | Coroutines/Flow `1.9.0`, WorkManager `2.9.1`, `LifecycleService`, `AlarmManager` |
| **System APIs** | `UsageStatsManager` (`UsageEvents`), `WindowManager` (`TYPE_APPLICATION_OVERLAY`), `AudioManager`, `AudioTrack`, `TileService`, `AppWidgetProvider` |

```text
app/src/main/java/com/focusguard/app/
├── core/         # DI container, ear/headphone monitor, notifications, permissions, prefs, app scanner
├── data/         # Room DB v2, entities, DAOs, repositories, UsageHistoryRepository
├── domain/       # Pure-Kotlin engines (history aggregator, session tracker, WHO 60/60 ear, rewards, extreme, soundscape, alarms, timer, smart modes)
├── overlay/      # Native-View WindowManager overlay & Force-Exit engine
├── service/      # Battery-optimized UsageMonitorService (ForegroundService specialUse)
├── tile/         # Android Quick Settings TileService
├── widget/       # Material 3 Home Screen AppWidgetProvider
├── worker/       # 20-20-20 EyeCareWorker & BedtimeGuardWorker
└── ui/           # Home, Study, Notes, Guard (Diagnostics, Ear Health, Extreme Mode, Test Mode), Onboarding, Theme
```

---

## Download, Install & First-Time Setup

1. **Download the latest APK:**
   - **Tagged Releases / Pre-Release:** [GitHub Releases](https://github.com/CodeSmithBS-404/FocusGuard/releases)
   - **Latest CI Build:** [GitHub Actions](https://github.com/CodeSmithBS-404/FocusGuard/actions) → download `FocusGuard-v<version>-b<code>.apk` *(artifacts retained for 7 days)*
2. **Install / Update on Android:** Tap the `.apk` file and allow installs from your browser/files app. Every GitHub Actions debug build uses the same **dev-only** debug keystore (`app/signing/focusguard-dev.keystore`, **non-production**) so updates install cleanly without losing your Notes or Reminders.
3. **Complete the 4-Step Setup Wizard:**
   - **Usage Access** — live detection & 7-day history sync.
   - **Display Over Other Apps** — over-app pop-ups & Normal Mode Force-Exit.
   - **Notifications** — high-priority heads-up study, scroll, eye & ear alerts.
   - **Exact Alarms & Unrestricted Battery** — keeps reminders & monitoring reliable across Doze/OEM savers.
4. **Verify Live in 10 Seconds:** Open **Guard > System Health & Live Monitor** and tap *Test Notification (Now & in 10s)*, *Test Over-App Pop-Up (5s delay)*, and *Test Auto Force-Exit (5s delay)*.

---

## Versioning & Releases

Versions are centralized in [`version.properties`](version.properties) using Semantic Versioning (`MAJOR.MINOR.PATCH`) and a strictly increasing `VERSION_CODE`:
- `MAJOR`: Major redesigns or milestone releases.
- `MINOR`: New features.
- `PATCH`: Bug fixes, battery, or security tweaks.

Pushing to `main` builds a signed `FocusGuard-v<versionName>-b<versionCode>.apk` artifact and updates the rolling `dev-latest` pre-release. Pushing a tag matching `v*` (e.g., `v2.1.0`) automatically publishes a GitHub Release with notes pulled from [`CHANGELOG.md`](CHANGELOG.md).

---

*Built with care for calm focus, healthy eyes, and safe ears.*
