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
- **Goals & Milestones (Goal-to-Action):** Annual & quarterly goals in a virtualized `LazyColumn` with search, sorting, strict quarterly momentum calculation, overdue banner, milestone-vs-goal deadline checks, linked daily habits, editable "Why this matters", and archive/restore flows.
- **Year in Pixels:** Full dynamic annual grid (365/366-day leap years), multi-source historical year selector, accessible **Month Zoom** (`>=48dp` day tiles), rest-day toggling, and shareable annual summary.
- **Habit Tracker & Habit Editor:** Morning / Daytime / Evening buckets, Active vs Paused habit management, `startDateIso`-aware 7-day consistency rhythm, missed-day date selector, Mon–Sun schedule mask, linked goal, rest-day streak protection, and local reminder times.
- **Daily Planner & Task Editor:** Day switcher, live `NOW` time indicator (including overnight tasks & overlap warnings), Top Priorities banner, recurring tasks (`None`, `Daily`, `Weekdays`, `Weekly`, `Monthly`) with independent per-date completion logs, and DataStore-backed per-date scratchpad drafts.
- **Deep Focus Timer:** 25m Pomodoro, 50m Deep, and 5m Break presets (breaks tracked separately from Deep Focus totals), quick task picker, and crash-resilient idempotent Room completion via WorkManager & unique `sessionId`.
- **Personal Journal:** Optional biometric/device-credential lock (authenticated disable, `ON_STOP` & route-exit relock, `FLAG_SECURE`), protected DataStore drafts, entry editing, undo deletion, mood tags, guided reflection prompts, gratitude field, and search.
- **Vision Board:** Device-local photo picker (`PickVisualMedia`) bounded/validated into internal storage, searchable goal selector (supporting archived links), target dates, guiding quotes, and missing-photo recovery fallback.
- **Life Balance:** Interactive 7-axis radar chart (`Canvas`) with persistent saved vs unsaved check-in state and historical alignment tracking.
- **Insights & Analytics:** Exact-sum Weekly/Monthly focus bar charts, elapsed-pace goal status (`Completed`, `Overdue`, `On Track`, `At Risk`), peak focus window, habit consistency %, and correlation observations.
- **Comeback Mode & 90-Day Reset:** Gentle 2-minute restart steps with explicit 3-day habit-reminder pause dates, plus quarter-keyed `Q1`–`Q4` calibration drafts.
- **Future Self & Year Wrapped:** Date-locked time capsules with protected drafts & local-clock disclosures, plus dynamic annual Year Wrapped poster with Android Share Sheet integration.
- **Guided Experience & Universal Quick Add:** Replayable skippable Spotlight Coach Tour (`You -> Replay Quick Tour`) and Universal Quick Add sheet respecting journal lock protection.
- **Notifications, Backup & Data Control:** Contextual WorkManager reminders (Android 13+ permission flow), SAF JSON **v2** backup (with bounded embedded vision images, pre-restore validation preview, and atomic rollback), readable Markdown export, and full local wipe.
- **Themes & Accessibility:** Light, Dark, and System Default themes with WCAG-verified contrast pairings, Manrope + JetBrains Mono (`tabular-nums`) local fonts, `ON_RESUME`-synced `reduced-motion` support, `imePadding()`, edge-to-edge window insets, and 48dp+ touch targets.

---

## Architecture
- **UI Layer:** Jetpack Compose + Material 3 + Navigation Compose (`@Serializable` type-safe routes).
- **State Management:** `YearOsViewModel` exposing `StateFlow<YearOsMainState>` via `collectAsStateWithLifecycle()`, with per-key `Mutex` serialization and `runCatching` failure boundaries.
- **Domain Layer:** `CalendarEngine` (API 24+ `GregorianCalendar` leap-year/recurrence/interval/quarter calculations) and `AnalyticsEngine` (exact period buckets & elapsed-pace classification).
- **Data Layer:** `YearOsDatabase` (Room 2.7 + KSP, **v3** with exported schema JSON and `MIGRATION_1_2` / `MIGRATION_2_3`), `UserPreferencesRepository` (DataStore), and `YearOsRepository` (transactional backup v2 & rollback).
- **Background:** `ReminderScheduler`, `DailyReminderWorker`, and `FocusTimerWorker` (WorkManager).

---

## Build & Verification Commands

### Prerequisites
- JDK 11+ (JDK 17+ recommended)
- Android SDK (compileSdk 36, minSdk 24, targetSdk 36)

### Debug & Lint Checks
```bash
./gradlew assembleDebug
./gradlew lintDebug
```

### Run Unit & Robolectric Tests (60 / 60 passing in offline test mode)
```bash
./gradlew :app:testDebugUnitTest
```
*(In container environments without `./gradlew` or internet access, pass Robolectric's offline cache via `JAVA_TOOL_OPTIONS="-Drobolectric.offline=true -Drobolectric.dependency.dir=..." gradle :app:testDebugUnitTest`.)*

### Release Verification (`compileReleaseKotlin`, `minifyReleaseWithR8`, `bundleRelease`)
Release signing uses external environment variables configured in `app/build.gradle.kts` (never commit keystores or secrets):
```bash
export KEYSTORE_PATH=/path/to/upload-keystore.jks
export STORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password
./gradlew bundleRelease
```
See `YEAROS_MASTER_ISSUE_REGISTER.md` and `YEAROS_RELEASE_VERIFICATION.md` for full audit coverage, executed checks, and remaining physical-device verification gates.
