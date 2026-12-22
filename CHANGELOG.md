# Changelog

All notable changes to **FocusGuard** are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html) (`MAJOR.MINOR.PATCH`) managed centrally in [`version.properties`](version.properties).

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
