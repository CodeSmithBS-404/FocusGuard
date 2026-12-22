# Changelog

All notable changes to **FocusGuard** are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html) (`MAJOR.MINOR.PATCH`) managed centrally in [`version.properties`](version.properties).

---

## [2.1.0] - 2026-12-22

### Added
- **Consistent Dev Signing Keystore** (`app/signing/focusguard-dev.keystore`, non-production) so every GitHub Actions APK installs cleanly as an update without `"App not installed"` signature mismatch errors or data loss.
- **Normal Mode Force-Exit Toggle** in the Guard tab:
  - *Pop-Up + Manual Force Exit (Default)* — over-app intervention with **"Force Exit & Study"** button and 10-second breathing countdown before **"Snooze 5 mins"** unlocks.
  - *Auto Force-Exit (Strict Normal)* — 5-second countdown pop-up above distraction apps, then automatically kicks out into FocusGuard using `SYSTEM_ALERT_WINDOW`.
- **3 Instant Live Verification Buttons** inside **Guard > System Health & Live Monitor**:
  - *Test Notification (Now & in 10s)*
  - *Test Over-App Pop-Up (5s delay)*
  - *Test Auto Force-Exit (5s delay)*
- **In-App Version Display** (`FocusGuard v{VERSION_NAME} (Build {VERSION_CODE})`) in **System Health & Live Monitor**.
- **Centralized Versioning** via `version.properties`, versioned APK naming (`FocusGuard-v<versionName>-b<versionCode>.apk`), 7-day artifact retention, and automated GitHub Releases on `v*` tags.
- Crisp monochrome notification status icon (`ic_stat_focusguard.xml`).

### Fixed
- **Notifications Delivery:** Consolidated into `focus_alerts_high` (`IMPORTANCE_HIGH`, heads-up, sound, vibration, `VISIBILITY_PUBLIC`) and `focus_monitor_ongoing` (`IMPORTANCE_LOW`, silent). Added explicit `POST_NOTIFICATIONS` request button when denied, exact-alarm fallback, and brief 5-second timeout WakeLock strictly while posting reminders.
- **Over-App Overlay Reliability:** Added edge-to-edge cutout support, main-thread execution guarantees, attached-window guards, and `forceExitToFocusGuard()` with Home-screen fallback (works cleanly without Accessibility).
- **Play Protect Installation Compliance:** Explicitly set `android:testOnly="false"` and verified zero duplicate/malformed manifest entries.

### Removed
- Removed `BIND_ACCESSIBILITY_SERVICE` (`FocusAccessibilityService`) and `BIND_DEVICE_ADMIN` (`FocusDeviceAdminReceiver`) along with their UI toggles to ensure smooth Google Play Protect sideloading and stronger privacy hygiene.

---

## [2.0.0] - 2026-12-21

### Added
- **Real Historical Usage Sync (`UsageHistoryRepository`):** Parses Android `UsageEvents` from local midnight (`00:00`) for **Today + past 7 days** with midnight clamping, open-session pairing, launcher/SystemUI filtering, Top Distraction Apps, and Peak Distraction Hour.
- **Headphone & Ear Health Guard (WHO 60/60 Rule):** Callback-driven `AudioDeviceCallback` + `AudioPlaybackCallback` + volume `ContentObserver` tracking Safe (≤60%), Caution (61–79%), and Danger (≥80%) zones, Room DB v2 `EarHealthSummaryEntity` + `MIGRATION_1_2`, optional **Auto-Safe Volume Limiter**, and **10-Min Ear Rest Cutoff**.
- **Extreme Measures Mode:** Opt-in Hard App Lock (zero snooze), always-whitelisted dialer/contacts/SMS/clock/study apps, multi-layer **Audio Kill Switch** (`AUDIOFOCUS_GAIN` + volume clamp to `0` + restore), unlock friction options (*Pure Timer*, *Pledge Challenge*, *Study Quiz* from Notes), and buried *Emergency Escape Valve* (60s hold + 2m wait).
- **Study-to-Unlock (Dopamine Swap):** Earn recreational minutes from Pomodoro sessions and completed study tasks.
- **1-Tap Smart Modes & Quick Settings Tile:** `Deep Study`, `Exam Crunch`, `Safe Listening`, `Sleep Shield`, plus native Android `TileService`.
- **Home Screen Widget:** Material 3 dark widget showing Screen Health Score, Ear Health status, Study Streak, and 1-tap Start Pomodoro.
- **Offline Study Soundscape:** Synthesized `AudioTrack` *Soft Brown Noise* and *Gentle Rain* capped ≤50% headphone level, auto-pausing on Ear Rest breaks.
- **System Health & Live Monitor Diagnostics Card** and 10 JUnit unit tests covering history aggregation, session cooldowns, ear safety, and Study-to-Unlock logic.

### Fixed
- Stateful foreground detection with **2-hour lookback** so already-open distraction apps stay detected continuously.
- Auto-starting `UsageMonitorService` after onboarding, on `onResume`, and on `BOOT_COMPLETED`.
- Battery optimization: dynamic `ACTION_SCREEN_OFF`/`ACTION_SCREEN_ON` receiver pauses screen polling completely while locked, adaptive 2s/5s polling, and batched 60s Room DB flushes.
- Security hardening: `android:allowBackup="false"`, strict `data_extraction_rules.xml` & `backup_rules.xml`, zero `INTERNET` permission, `<queries>` package visibility, `FLAG_IMMUTABLE` on all `PendingIntent`s, and R8/ProGuard rules.

---

## [1.0.0] - 2026-12-21

### Added
- **Phase 1 — Foundation:** Gradle Kotlin DSL + Compose BOM + Room DB (`Tasks`, `Notes`, `AppLimits`, `UsageLogs`) + DataStore prefs + Material 3 dark theme + 4-step Permission Onboarding Wizard + GitHub Actions APK CI.
- **Phase 2 — Study Hub:** Notes CRUD with interactive checklists, search, tagging, and **Pin as Study Focus**; `AlarmManager` study reminders (Once/Daily/Weekdays) with reboot rescheduling; Pomodoro Timer (25/5, 50/10, custom).
- **Phase 3 — Anti-Doomscroll Engine:** `UsageStatsManager` `ForegroundService`, cooldown-aware `SessionTracker`, escalating `WindowManager` overlays, 20-20-20 `EyeCareWorker`, and `BedtimeGuardWorker`.
- **Phase 4 — Dashboard & Insights:** Home Health Score (0–100), circular recreational budget meter, quick-start Pomodoro, 20s eye-break micro-timer, next 3 reminders, pinned note preview, weekly Doomscroll vs. Study bar chart, and Debug/Test Mode.
