# YearOS — Goals & Life Planner

**Design Your Life. Own Your Year.**

YearOS is a 100% free, offline-first personal operating system for Android built natively with Kotlin, Jetpack Compose, and the YearOS Fluid UI design system (**Crystal Glass** light mode, **Obsidian Glass** dark mode, and **Electric Lime** `#C8F76B` accent).

---

## Core Privacy & Business Guarantees
- **100% Free & Unlocked:** No subscriptions, no paywalls, no in-app purchases, and no advertisements.
- **Strictly Offline-First:** No accounts, no login, no Firebase, no external APIs, and no tracking/analytics SDKs.
- **On-Device Storage:** All user records are persisted locally using **Room (SQLite)** and **Jetpack DataStore**.
- **Zero Fabricated Data:** Every progress ring, consistency score, focus chart, Year in Pixels cell, and Year Wrapped card is computed strictly from actual user activity.

---

## Implemented Features
- **Onboarding & Personalization:** Multi-step local setup for name, core priorities, first annual goal, and first daily habit (fully skippable).
- **Today Dashboard:** Dynamic calendar year progress & countdown, Deep Focus quick-start card, Today's 3 Priorities, Habit completion pills, Next Milestone countdown, Focus Today total, Daily Reflection, and automatic Comeback Mode suggestion after 3+ quiet days.
- **Goals & Milestones (Goal-to-Action):** Annual & quarterly goals filtered by category, dynamic milestone checklists, linked daily habits, editable "Why this matters", and archive confirmation.
- **Year in Pixels:** Full dynamic annual grid (handles 365-day years like 2026/2027 and 366-day leap years like 2028+), year selector, rest-day toggling, and shareable annual summary.
- **Habit Tracker & Habit Editor:** Morning / Daytime / Evening buckets, 7-day consistency rhythm, Mon–Sun schedule mask, linked goal, rest-day streak protection, and local reminder times.
- **Daily Planner & Task Editor:** Day switcher, Top 3 Priorities banner, time-blocked schedule, recurring tasks (`None`, `Daily`, `Weekdays`, `Weekly`, `Monthly`), and persistent quick scratchpad.
- **Deep Focus Timer:** 25m Pomodoro, 50m Deep, and 5m Break presets persisted across background/process death via DataStore & WorkManager completion notifications.
- **Personal Journal:** Optional device biometric / screen-lock protection (`BiometricPrompt`), mood tags, guided reflection prompts, gratitude field, search, and deletion.
- **Vision Board:** Device-local photo picker (`PickVisualMedia`) copied safely into app internal storage, target dates, goal links, and guiding quotes.
- **Life Balance:** Interactive 7-axis radar chart (`Canvas`) and historical alignment check-ins.
- **Insights & Analytics:** Weekly/Monthly focus bar charts, peak focus window, habit consistency %, and correlation observations.
- **Comeback Mode & 90-Day Reset:** Gentle 2-minute restart steps with 3-day soft ramp, plus quarterly calibration (`Q1`–`Q4`).
- **Future Self & Year Wrapped:** Date-locked time capsules and dynamic annual Year Wrapped poster with Android Share Sheet integration.
- **Notifications, Backup & Data Control:** WorkManager local daily notifications (with `POST_NOTIFICATIONS` permission flow on Android 13+), SAF JSON backup/restore, readable Markdown export, and full local wipe.
- **Themes & Accessibility:** Light, Dark, and System Default themes, Manrope + JetBrains Mono (`tabular-nums`) local fonts, `reduced-motion` support, edge-to-edge window insets, and 48dp+ touch targets.

---

## Architecture
- **UI Layer:** Jetpack Compose + Material 3 + Navigation Compose (`@Serializable` type-safe routes).
- **State Management:** `YearOsViewModel` exposing `StateFlow<YearOsMainState>` collected via `collectAsStateWithLifecycle()`.
- **Domain Layer:** `CalendarEngine` (API 24+ `GregorianCalendar` leap-year/recurrence/quarter calculations) and `AnalyticsEngine` (real metric aggregation).
- **Data Layer:** `YearOsDatabase` (Room 2.7 + KSP), `UserPreferencesRepository` (DataStore), and `YearOsRepository` (backup/restore/export).
- **Background:** `ReminderScheduler`, `DailyReminderWorker`, and `FocusTimerWorker` (WorkManager).

---

## Build & Verification Commands

### Prerequisites
- JDK 11+ (bundled Android Studio JBR or OpenJDK 17 recommended)
- Android SDK (compileSdk 36, minSdk 24, targetSdk 36)

### Clean & Debug Build
```bash
./gradlew clean
./gradlew assembleDebug
```

### Run Unit & Robolectric Tests
```bash
./gradlew :app:testDebugUnitTest
```

### Release Bundle (`bundleRelease`)
Release signing uses external environment variables configured in `app/build.gradle.kts` (never commit keystores or secrets):
```bash
export KEYSTORE_PATH=/path/to/upload-keystore.jks
export STORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password
./gradlew bundleRelease
```
*(In container environments without `./gradlew`, use `gradle assembleDebug` and `gradle :app:testDebugUnitTest`.)*
