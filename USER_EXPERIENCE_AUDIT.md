# YearOS — Deep Real-World User Experience & Hidden Bug Audit

**Audit Date:** 2026-12-06  
**Application:** YearOS (`com.yearos.android`, v1.0.0)  
**Scope:** Full static source code, configuration, resource, and existing test coverage audit across all 12 real-world user perspectives.

---

## 1. Executive Summary & Coverage

### Coverage Summary
- **Screens Investigated (21 / 21):**
  - `OnboardingScreen.kt`
  - `TodayDashboardScreen.kt`
  - `GoalsScreen.kt`
  - `GoalDetailsScreen.kt`
  - `HabitTrackerScreen.kt`
  - `HabitEditorScreen.kt`
  - `DailyPlannerScreen.kt`
  - `TaskEditorScreen.kt`
  - `DeepFocusScreen.kt`
  - `YearInPixelsScreen.kt`
  - `InsightsScreen.kt`
  - `LifeBalanceScreen.kt`
  - `PersonalJournalScreen.kt`
  - `VisionBoardScreen.kt`
  - `NinetyDayResetScreen.kt`
  - `ComebackModeScreen.kt`
  - `FutureSelfScreen.kt`
  - `YearWrappedScreen.kt`
  - `ProfileSettingsScreen.kt`
  - `NotificationPreferencesScreen.kt`
  - `PrivacyDataScreen.kt`
- **Core Infrastructure Investigated:**
  - `MainActivity.kt`, `YearOsApplication.kt`, `YearOsNavigation.kt`
  - `ui/components/YearOsComponents.kt`, `ui/theme/{Color,Type,Shape,Theme}.kt`
  - `ui/viewmodel/{YearOsUiModels,YearOsViewModel}.kt`
  - `data/local/{Entities,YearOsDao,YearOsDatabase}.kt`
  - `data/preferences/UserPreferencesRepository.kt`
  - `data/repository/YearOsRepository.kt`
  - `domain/{CalendarEngine,AnalyticsEngine}.kt`
  - `worker/ReminderWorkers.kt`, `util/BiometricHelper.kt`
  - `AndroidManifest.xml`, `res/xml/{backup_rules,data_extraction_rules}.xml`, `res/values/{strings,colors,themes}.xml`, `app/build.gradle.kts`
- **Testing & Environment Limitations:**
  - **Executed prior JVM/Robolectric tests (`gradle :app:testDebugUnitTest`):** Verified basic `CalendarEngine` leap-year/recurrence calculations, `AnalyticsEngine` happy paths, `YearOsRepository` backup round-trip, `OnboardingScreen`, and `TodayDashboardScreen` empty-state rendering. Those tests did **not** cover recurring task per-date completion, WorkManager background focus termination, biometric background relock, Android Auto Backup rules, or large-font/keyboard layout occlusion.
  - **Environment limitations:** No live Android emulator/device or ADB was available; hardware biometrics, Android 13+ runtime permission prompts, WorkManager Doze delays, soft-keyboard IME overlap, and multi-app Recents thumbnail privacy remain **Confirmed through source code evidence** or **Suspected and requiring runtime verification** as noted per issue.

### Severity Summary (24 Total Issues)
| Severity | Count | Issue IDs |
| --- | --- | --- |
| **Critical** | 4 | `AUDIT-001`, `AUDIT-002`, `AUDIT-003`, `AUDIT-004` |
| **High** | 10 | `AUDIT-005` – `AUDIT-014` |
| **Medium** | 9 | `AUDIT-015` – `AUDIT-023` |
| **Low** | 1 | `AUDIT-024` |

---

## 2. Detailed Issue Inventory

### AUDIT-001 — Recurring tasks share a single `isCompleted` flag across all dates and vanish from future days in Year in Pixels
- **Affected screen or feature:** `TodayDashboardScreen`, `DailyPlannerScreen`, `TaskEditorScreen`, `YearInPixelsScreen` (`DailyTaskEntity`, `YearOsRepository`, `AnalyticsEngine`)
- **User perspective:** Everyday User, Long-Term User, Cross-Feature Interaction, Data Reliability
- **Severity:** Critical
- **Triggering conditions:** Creating any task with `recurrence` set to `Daily`, `Weekdays`, `Weekly`, or `Monthly` and toggling its completion checkbox.
- **Reproduction steps:**
  1. Create a task `"Review inbox"` starting `2026-12-06` with `Daily` recurrence.
  2. Check it off on `2026-12-06`.
  3. Switch `DailyPlannerScreen` to `2026-12-07` (or cross midnight), then uncheck it on `2026-12-07` and return to `2026-12-06`.
  4. Open `Year` (`YearInPixelsScreen`) and inspect `2026-12-07`.
- **Expected behavior:** Each scheduled date tracks its own independent completion status (similar to `HabitLogEntity`), and `YearInPixelsScreen` reflects recurring tasks on every date they are scheduled/completed.
- **Actual or suspected behavior:** `toggleTask` flips a single `DailyTaskEntity.isCompleted` boolean globally. Completing today pre-marks every future date completed; unchecking tomorrow erases yesterday's completion. Meanwhile `AnalyticsEngine.buildYearPixels` filters `tasks.filter { it.dateIso == dateIso }`, ignoring recurring instances on all later dates.
- **User-facing consequences:** Recurring tasks break after Day 1, and Year in Pixels reports inaccurate historical activity.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/data/local/Entities.kt` (lines 83–96); `app/src/main/java/com/yearos/android/data/repository/YearOsRepository.kt` (lines 132–134); `app/src/main/java/com/yearos/android/domain/CalendarEngine.kt` (lines 207–223); `app/src/main/java/com/yearos/android/domain/AnalyticsEngine.kt` (line 125).
- **Root cause:** Missing per-date `TaskLogEntity` join table and `buildYearPixels` matching `task.dateIso == dateIso` instead of recurring dates + per-date logs.
- **Recommended correction:** Add `TaskLogEntity(taskId, dateIso, completed)` with Room v1→v2 migration, update `toggleTask(task, dateIso)`, update `TodayDashboardScreen`, `DailyPlannerScreen`, `AnalyticsEngine.buildYearPixels`, and `YearOsBackupBundle`.
- **Verification method:** Unit test toggling a `Daily` task on Day 1 and verifying Day 2 starts unchecked while Day 1 remains credited in `buildYearPixels`; Robolectric UI test on `DailyPlannerScreen`.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-002 — Android Auto Backup permits silent cloud upload of private local data despite offline-only privacy claims
- **Affected screen or feature:** Application Manifest, Backup Config, `PrivacyDataScreen`
- **User perspective:** Privacy and Trust
- **Severity:** Critical
- **Triggering conditions:** Installing and running YearOS on an Android device with Google Auto Backup enabled.
- **Reproduction steps:**
  1. Open `PrivacyDataScreen` and observe `"Your data stays on your device. No accounts, no cloud sync..."`.
  2. Inspect `AndroidManifest.xml`, `res/xml/backup_rules.xml`, and `res/xml/data_extraction_rules.xml`.
- **Expected behavior:** Android cloud Auto Backup and unencrypted cloud extraction are explicitly disabled (`android:allowBackup="false"` and explicit `<exclude>` rules for Room DB, DataStore, and `files/vision/`).
- **Actual or suspected behavior:** `AndroidManifest.xml` declares `android:allowBackup="true"` with commented-out template `backup_rules.xml` and `data_extraction_rules.xml`, allowing Android OS to back up `yearos.db`, `yearos_preferences.preferences_pb`, and internal photos to cloud backup.
- **User-facing consequences:** Private journal entries, future capsules, and Vision Board photos can be uploaded off-device without user consent, contradicting explicit app privacy claims.
- **Supporting evidence:** `app/src/main/AndroidManifest.xml` (lines 8–10); `app/src/main/res/xml/backup_rules.xml` (lines 8–13); `app/src/main/res/xml/data_extraction_rules.xml` (lines 6–19); `app/src/main/java/com/yearos/android/ui/screens/PrivacyDataScreen.kt` (lines 114–117).
- **Root cause:** Template Auto Backup manifest attributes and empty XML rule files left unmodified.
- **Recommended correction:** Set `android:allowBackup="false"` in `AndroidManifest.xml` and configure `<exclude>` rules in `backup_rules.xml` and `data_extraction_rules.xml` covering `database`, `sharedpref`/`datastore`, and `file` domains.
- **Verification method:** Inspect merged manifest (`processDebugMainManifest`) and XML backup rules in APK/test verification.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-003 — Biometric journal lock does not re-lock on backgrounding, exposes text in Recents, and shows raw cancel errors
- **Affected screen or feature:** `PersonalJournalScreen`, `MainActivity`, `YearOsViewModel`, `BiometricHelper`
- **User perspective:** Privacy and Trust, Unpredictable User, Android Device and Environment
- **Severity:** Critical
- **Triggering conditions:** Enabling `"Biometric & device journal lock"`, unlocking the journal once, then backgrounding/locking the device or canceling the biometric prompt.
- **Reproduction steps:**
  1. Enable Biometric Journal Lock in `PrivacyDataScreen`.
  2. Open `PersonalJournalScreen` and authenticate successfully (`_isJournalUnlocked = true`).
  3. Press Home / lock the screen / switch apps, then return to YearOS from Recents (or view the Recents preview card).
  4. Alternatively, tap Cancel on the biometric prompt.
- **Expected behavior:** Leaving `JournalRoute` or moving the app to background (`ON_STOP`) immediately resets `isJournalUnlocked = false`; `FLAG_SECURE` prevents private journal snapshots in Android Recents when journal lock is active; user cancellation keeps the lock screen calm without displaying a red error.
- **Actual or suspected behavior:** `_isJournalUnlocked` stays `true` in `YearOsViewModel` for the entire process lifetime; no `FLAG_SECURE` window flag is set; `BiometricHelper` routes `ERROR_USER_CANCELED` and `ERROR_NEGATIVE_BUTTON` into `lockError`.
- **User-facing consequences:** Private journal entries remain readable after app switching or in Recents thumbnails; canceling biometric auth presents an alarmist error state.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/viewmodel/YearOsViewModel.kt` (line 57); `app/src/main/java/com/yearos/android/ui/screens/PersonalJournalScreen.kt` (lines 71, 134–144); `app/src/main/java/com/yearos/android/util/BiometricHelper.kt` (lines 37–40); `app/src/main/java/com/yearos/android/MainActivity.kt`.
- **Root cause:** Unlock flag held in ViewModel without `Lifecycle.Event.ON_STOP` / route-exit invalidation, missing `FLAG_SECURE` toggle, and unfiltered error callback codes.
- **Recommended correction:** Relock `_isJournalUnlocked` on `ON_STOP` and upon leaving `JournalRoute`; apply `FLAG_SECURE` on `Window` while viewing protected journal content when lock is enabled; suppress `ERROR_USER_CANCELED` / `ERROR_NEGATIVE_BUTTON` / `ERROR_CANCELED` error text in `BiometricHelper`.
- **Verification method:** Robolectric lifecycle test dispatching `ON_STOP` and verifying `isJournalUnlocked == false`; unit check on `BiometricHelper` error-code filtering; runtime device verification for `FLAG_SECURE`.
- **Testing status:** Confirmed through source code evidence; Recents thumbnail masking requires runtime verification.

---

### AUDIT-004 — Deep Focus timer loses completed sessions if process is killed in background, logs wrong date on late resume, and writes DataStore every 1s
- **Affected screen or feature:** `DeepFocusScreen`, `YearOsViewModel`, `FocusTimerWorker`
- **User perspective:** Everyday User, Android Device and Environment, Data Reliability, Long-Term User
- **Severity:** Critical
- **Triggering conditions:** Running a 25m/50m Deep Focus timer while the app is killed by Android or kept running across midnight/clock changes.
- **Reproduction steps:**
  1. Start a 25m Pomodoro on `DeepFocusScreen`.
  2. Background or force-stop/kill the app process until `FocusTimerWorker` fires `"Focus session complete"`.
  3. Inspect `InsightsScreen` or `TodayDashboardScreen` (or reopen the app the following day).
- **Expected behavior:** `FocusTimerWorker` idempotently logs the completed `FocusSessionEntity` (using the completion date) and resets `FocusTimerPersistedState` in DataStore even if the UI process died; active countdown updates remaining seconds in memory without writing DataStore to flash every second.
- **Actual or suspected behavior:**
  1. `FocusTimerWorker` only displays a notification and never writes to Room or resets `FocusTimerPersistedState`.
  2. If the app reopens the next day after process death, `YearOsViewModel.tickFocusTimerIfRunning()` logs the session under `CalendarEngine.todayIso()` (wrong date).
  3. While running in foreground, `tickFocusTimerIfRunning()` persists `FocusTimerPersistedState` to DataStore **every 1 second** (up to 3,000 disk writes per 50-minute session).
  4. Countdown target uses `System.currentTimeMillis()`, making active timers drift if timezone/manual clock changes occur.
- **User-facing consequences:** Lost focus sessions when OS reclaims memory, wrong-day statistics after overnight completion, unnecessary battery drain and flash writes.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/viewmodel/YearOsViewModel.kt` (lines 167–201, 459); `app/src/main/java/com/yearos/android/worker/ReminderWorkers.kt` (lines 160–176).
- **Root cause:** Session logging performed only inside UI `ViewModel` polling loop, while DataStore was used as a 1-second tick store.
- **Recommended correction:** Make `FocusTimerWorker` persist completion idempotently (keyed by `targetEndEpochMillis` / session completion token to prevent double logging if ViewModel is also alive), compute live remaining seconds in memory from `targetEndEpochMillis` (only persisting start/pause/reset/completion to DataStore), and log the session using the target completion date.
- **Verification method:** Robolectric Worker test (`TestListenableWorkerBuilder<FocusTimerWorker>`) asserting Room row creation + DataStore reset; ViewModel test verifying no per-second DataStore writes while ticking.
- **Testing status:** Confirmed through source code evidence; OS background kill behavior requires runtime verification.

---

### AUDIT-005 — Vision Board leaks internal image files on delete/wipe and renders blank gaps after backup restore
- **Affected screen or feature:** `VisionBoardScreen`, `YearOsRepository`
- **User perspective:** Data Reliability, Android Device and Environment (limited storage), Long-Term User
- **Severity:** High
- **Triggering conditions:** Deleting a photo card on Vision Board, running `"Delete all local data"`, or restoring a JSON backup onto a fresh install/different device.
- **Reproduction steps:**
  1. Add a Vision Board card with a local photo (copied to `filesDir/vision/vision_<uuid>.jpg`).
  2. Delete the card or wipe all local data, or export JSON backup -> uninstall/reinstall -> restore backup.
- **Expected behavior:** Deleting a Vision Board item or wiping local data removes its `.jpg` file from `filesDir/vision/`; restoring a backup when local files are absent displays a clear `"Local photo unavailable — tap to re-select"` fallback instead of a blank space.
- **Actual or suspected behavior:** `deleteVisionItem()` and `deleteAllLocalData()` leave `.jpg` files behind in internal storage forever; `AsyncImage` silently fails on missing restored file paths.
- **User-facing consequences:** Unbounded internal storage accumulation over time and broken blank Vision Board cards after restoring from backup.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/screens/VisionBoardScreen.kt` (lines 169–177, 341–350); `app/src/main/java/com/yearos/android/data/repository/YearOsRepository.kt` (lines 153, 285–290).
- **Root cause:** Internal file lifecycle not tied to Room deletion/wipe, and no file-existence guard/fallback in UI.
- **Recommended correction:** Delete referenced internal `filesDir/vision/` file on `deleteVisionItem`, delete `filesDir/vision/` directory on `deleteAllLocalData`, and render a missing-photo fallback + re-pick affordance when a restored `file://` URI does not exist on disk.
- **Verification method:** Robolectric test checking `filesDir/vision/` deletion on `deleteVisionItem` and `deleteAllLocalData`, plus UI fallback test for missing URI.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-006 — Unsaved text edits are overwritten by Room Flow updates (`LaunchedEffect` race) and lost on rotation
- **Affected screen or feature:** `GoalDetailsScreen`, `DailyPlannerScreen`, `TodayDashboardScreen`, `HabitEditorScreen`, `TaskEditorScreen`
- **User perspective:** Unpredictable and Impatient User, Everyday User, Android Device and Environment (configuration changes)
- **Severity:** High
- **Triggering conditions:** Editing text/date fields and toggling a sibling state (`Milestone`, `Rest Day`), clearing `Why this matters`, or rotating the device.
- **Reproduction steps:**
  1. Open `GoalDetailsScreen`, change `"Target date"` or erase `"Why this matters"`, then check off a milestone before tapping `"Save changes"`.
  2. Open `DailyPlannerScreen`, type a note into `"Quick scratchpad"`, then tap `"Mark rest day"` before tapping `"Save note"`.
  3. Rotate the device while editing `HabitEditorScreen` or `TaskEditorScreen`.
- **Expected behavior:** Unsaved user edits survive sibling Flow updates, clearing a field remains blank, and `rememberSaveable` preserves drafts across configuration changes.
- **Actual or suspected behavior:** `GoalDetailsScreen` `LaunchedEffect` overwrites `dueDraft` whenever `goal` updates and refills `whyDraft` if cleared to blank; `DailyPlannerScreen` `LaunchedEffect` overwrites `quickNoteDraft` when `dayNote` updates (e.g. toggling Rest Day); editor drafts use `remember` instead of `rememberSaveable`.
- **User-facing consequences:** Unexpected silent loss of typed notes, target dates, and form edits.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/screens/GoalDetailsScreen.kt` (lines 79–91); `app/src/main/java/com/yearos/android/ui/screens/DailyPlannerScreen.kt` (lines 84–89); `app/src/main/java/com/yearos/android/ui/screens/TodayDashboardScreen.kt` (lines 140–147); `app/src/main/java/com/yearos/android/ui/screens/HabitEditorScreen.kt` (lines 58–83); `app/src/main/java/com/yearos/android/ui/screens/TaskEditorScreen.kt` (lines 58–84).
- **Root cause:** Re-hydrating draft state on every Room Flow re-emission without `initialized` / `isDirty` tracking and using `remember` instead of `rememberSaveable`.
- **Recommended correction:** Hydrate form state once per entity/date load (`rememberSaveable` + `initializedKey` + `isDirty` guard), allow clearing optional fields cleanly, and warn or auto-persist dirty drafts on navigation.
- **Verification method:** Robolectric Compose test editing `quickNoteDraft`, toggling Rest Day, and asserting typed text remains intact; same for `GoalDetailsScreen` milestone toggle.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-007 — `DailyPlannerScreen` `+` button ignores selected date, and `TodayDashboardScreen` priorities cannot be edited directly
- **Affected screen or feature:** `DailyPlannerScreen`, `TaskEditorScreen`, `TodayDashboardScreen`, `YearOsNavigation`
- **User perspective:** Everyday User, First-Time User, User Retention
- **Severity:** High
- **Triggering conditions:** Viewing a future/past date in `DailyPlannerScreen` and tapping `+`, or trying to edit a priority directly from `TodayDashboardScreen`.
- **Reproduction steps:**
  1. Open `DailyPlannerScreen`, tap Next Day (`2026-12-07`), then tap `+`.
  2. Inspect `TaskEditorScreen` `"Date"` field -> defaults to `2026-12-06` (`state.todayIso`).
  3. On `TodayDashboardScreen`, try to edit a priority row's title or start time.
- **Expected behavior:** Creating a task from `DailyPlannerScreen` pre-fills the currently selected planner date; `TodayDashboardScreen` priority rows let users toggle completion via checkbox AND edit the task via row/edit icon tap.
- **Actual or suspected behavior:** `TaskEditorRoute` lacks `initialDateIso`, forcing manual date re-typing; `TodayDashboardScreen` priority rows only toggle completion on tap with no shortcut to `TaskEditorRoute(task.id)`.
- **User-facing consequences:** Tasks intended for tomorrow get saved to today by mistake, and editing tasks from Today requires extra navigation hops.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/navigation/YearOsNavigation.kt` (line 67); `app/src/main/java/com/yearos/android/ui/screens/DailyPlannerScreen.kt` (line 116); `app/src/main/java/com/yearos/android/ui/screens/TodayDashboardScreen.kt` (lines 401–435).
- **Root cause:** Missing `initialDateIso` nav parameter and missing row-edit affordance on `TodayDashboardScreen`.
- **Recommended correction:** Add `initialDateIso: String? = null` to `TaskEditorRoute` and pass `selectedDateIso` from `DailyPlannerScreen`; separate checkbox toggle from row/edit-icon navigation to `TaskEditorRoute(task.id)` on `TodayDashboardScreen`.
- **Verification method:** Robolectric Compose/navigation test advancing `DailyPlannerScreen` to tomorrow, tapping `+`, and verifying `TaskEditorScreen` displays tomorrow's date.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-008 — `YearInPixelsScreen` 12-column grid mismatches `J F M A M J J A S O N D` month headers and hides years older than 3
- **Affected screen or feature:** `YearInPixelsScreen`
- **User perspective:** Everyday User, Long-Term User, Visual and Interaction Quality, Non-Technical User
- **Severity:** High
- **Triggering conditions:** Viewing the `Year` pixel grid or accumulating 4+ years of history.
- **Reproduction steps:**
  1. Open `YearInPixelsScreen`.
  2. Look at the header `J F M A M J J A S O N D` and tap Row 1, Column 12 (under `"D"`).
  3. Inspect `selectedDay`: it shows **Jan 12 · Day 12**, not December.
  4. Accumulate records across 4 years (2026–2029): `years.takeLast(3)` hides 2026.
- **Expected behavior:** Month labels correspond accurately to the dates beneath them (true 12-month blocks or calendar columns), every year in `availableYears` is reachable via scroll, and day pixels provide comfortable touch accessibility.
- **Actual or suspected behavior:** `pixelDays.chunked(12)` puts 12 consecutive days per row under 12 month initials, misaligning every single cell with its column header; `years.takeLast(3)` drops older years permanently; pixel cells are only `14.dp` tall.
- **User-facing consequences:** Visual confusion when inspecting specific months, wrong-day taps, and hidden historical years after multi-year usage.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/screens/YearInPixelsScreen.kt` (lines 159, 242–260, 288).
- **Root cause:** Sequential 12-day chunking paired with month-initial headers and fixed `.takeLast(3)` chip list.
- **Recommended correction:** Render true calendar-aligned month columns/rows (e.g., 12 month sections or horizontal 53-week calendar grid with true month-start headers and larger interactive cells) and make the year selector horizontally scrollable over all `years`.
- **Verification method:** Robolectric Compose test tapping a December cell and verifying `dateIso` starts with `"YYYY-12-"`, plus 4-year scroll test.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-009 — `AnalyticsEngine` penalizes new habits/first-week users with artificially low consistency % and ignores protected rest days
- **Affected screen or feature:** `InsightsScreen`, `HabitTrackerScreen` (`AnalyticsEngine.calculateInsights`)
- **User perspective:** First-Time User, User Retention, Data Reliability
- **Severity:** High
- **Triggering conditions:** Creating a new habit mid-week/mid-month and viewing `Insights` or the 7-day strip on `HabitTrackerScreen`, or marking a Rest Day.
- **Reproduction steps:**
  1. On a Sunday, create a daily habit and check it off once today.
  2. Open `Insights` -> switch between `Week` and `Month`.
  3. Observe `"Habit consistency"`: Week shows `14%` (`1 of 7`) and Month shows `3%` (`1 of 30`).
- **Expected behavior:** Consistency percentages and the 7-day strip count scheduled days only from each habit's creation date (`createdAtMillis` local date) forward, and exclude marked Rest Days when `restDayProtection` is enabled.
- **Actual or suspected behavior:** `calculateInsights` counts all 7/30 past days regardless of when the habit was created and does not exclude rest days; `HabitTrackerScreen` counts pre-creation days as missed (`0`).
- **User-facing consequences:** New users immediately receive discouraging `"3%"` statistics after completing 100% of their first day.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/domain/AnalyticsEngine.kt` (lines 203–217); `app/src/main/java/com/yearos/android/ui/screens/HabitTrackerScreen.kt` (lines 98–112).
- **Root cause:** `habit.createdAtMillis` and `DayNoteEntity.isRestDay` omitted from consistency denominator.
- **Recommended correction:** Derive `habitCreatedDateIso` from `habit.createdAtMillis` and count `date` in `scheduledTotal` only when `date >= habitCreatedDateIso` and `!(habit.restDayProtection && date in restDates && !completed)`. Visually distinguish pre-creation days in `HabitTrackerScreen`.
- **Verification method:** Unit test in `AnalyticsEngineTest` creating a habit on `todayIso`, completing it today, and asserting `habitConsistencyPct == 100`.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-010 — Onboarding categories mismatch `GoalsScreen` filters, priorities cannot be edited post-onboarding, and archived goals are unreachable
- **Affected screen or feature:** `OnboardingScreen`, `GoalsScreen`, `ProfileSettingsScreen`, `GoalDetailsScreen`
- **User perspective:** First-Time User, Cross-Feature Interaction, Everyday User, Mistake Recovery
- **Severity:** High
- **Triggering conditions:** Creating a goal during onboarding and filtering `GoalsScreen`; attempting to edit priorities in `You`; archiving a goal.
- **Reproduction steps:**
  1. Complete onboarding with `"Health & Endurance"` (or `"Creative Writing"`) and a first goal.
  2. Open `Goals` -> tap `"Health"` -> onboarding goal disappears (`"Health & Endurance" != "Health"`).
  3. Open `You` -> tap profile header -> priorities cannot be edited.
  4. Open a goal -> tap Archive -> goal disappears with no `"Archived"` filter or `"Restore"` UI anywhere.
- **Expected behavior:** Onboarding priorities map cleanly to `GoalsScreen` categories; `ProfileSettingsScreen` allows editing both display name and core priorities; `GoalsScreen` includes an `"Archived"` filter pill and `GoalDetailsScreen` lets users unarchive goals.
- **Actual or suspected behavior:** Category names diverge between screens; priorities are write-once in onboarding; archiving a goal hides it permanently from the UI.
- **User-facing consequences:** First goals vanish under category filters, priorities cannot evolve, and accidental archives are unrecoverable in-app.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/screens/OnboardingScreen.kt` (lines 60–67); `app/src/main/java/com/yearos/android/ui/viewmodel/YearOsViewModel.kt` (line 243); `app/src/main/java/com/yearos/android/ui/screens/GoalsScreen.kt` (lines 74, 80); `app/src/main/java/com/yearos/android/ui/screens/ProfileSettingsScreen.kt` (lines 231–261); `app/src/main/java/com/yearos/android/data/local/YearOsDao.kt` (line 14).
- **Root cause:** Divergent category string lists, minimal profile dialog, and missing `isArchived` filter/unarchive action.
- **Recommended correction:** Map onboarding priorities cleanly to canonical Goal categories (and let users pick/edit Goal category on `GoalDetailsScreen`); add priority chip selection to `ProfileSettingsScreen` edit dialog; add an `"Archived"` chip in `GoalsScreen` + `"Unarchive"` in `GoalDetailsScreen`.
- **Verification method:** Robolectric CUJ test verifying onboarding goal appears under its category filter, profile priority editing persists, and archived goal can be viewed and restored.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-011 — Habit reminders ignore per-habit `reminderTime`, `POST_NOTIFICATIONS` isn't prompted on onboarding, and backup restore skips reminder sync
- **Affected screen or feature:** `ReminderWorkers`, `HabitEditorScreen`, `OnboardingScreen`, `PrivacyDataScreen`
- **User perspective:** Everyday User, Android Device and Environment, Cross-Feature Interaction
- **Severity:** High
- **Triggering conditions:** Setting custom per-habit reminder times, completing onboarding on Android 13–16 without opening Notifications Settings, or restoring a backup.
- **Reproduction steps:**
  1. Set a habit reminder to `"07:15"` in `HabitEditorScreen`.
  2. Complete onboarding on Android 13+ -> `POST_NOTIFICATIONS` was never requested.
  3. Restore a JSON backup -> `ReminderScheduler` is not re-synced.
- **Expected behavior:** Android 13+ users receive a polite runtime permission prompt when reminders/focus timers are enabled; habit reminders honor configured reminder times/periods and skip if today's scheduled habits are already done; backup restore re-syncs WorkManager jobs.
- **Actual or suspected behavior:** `ReminderScheduler` ignores `HabitEntity.reminderTime` and hardcodes `"12:30"`; `DailyReminderWorker` fires even if all habits are already done; onboarding never prompts for notification permission; `restoreBackupFromUri` skips `syncRemindersFromPrefs()`.
- **User-facing consequences:** Custom habit times don't work, Android 13+ users silently miss focus/daily notifications, and restored settings don't reschedule reminders.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/worker/ReminderWorkers.kt` (lines 139–147, 190–214); `app/src/main/java/com/yearos/android/ui/viewmodel/YearOsViewModel.kt` (lines 262, 358–364, 734–750); `app/src/main/java/com/yearos/android/ui/screens/NotificationPreferencesScreen.kt` (lines 57–70).
- **Root cause:** Single hardcoded habit worker, isolated permission launcher, and missing post-habit/post-restore scheduler sync.
- **Recommended correction:** Request `POST_NOTIFICATIONS` gracefully on onboarding completion (when reminders are enabled) or Deep Focus start; schedule habit reminders aligned to habit periods/times and query pending habit/task counts inside `DailyReminderWorker` before posting; call `syncRemindersFromPrefs()` after `restoreBackupFromUri`.
- **Verification method:** Unit/Robolectric test verifying `DailyReminderWorker` suppresses habit notification when all today's scheduled habits are completed, and `restoreBackupFromUri` updates WorkManager jobs.
- **Testing status:** Confirmed through source code evidence; Android 13+ OS permission/Doze behavior requires runtime verification.

---

### AUDIT-012 — Backup/Restore lacks FK & version validation, leaves focus timer stale, and Markdown export falsely updates `"Last backup"`
- **Affected screen or feature:** `PrivacyDataScreen`, `YearOsRepository`, `YearOsViewModel`
- **User perspective:** Data Reliability, Non-Technical User, Privacy and Trust
- **Severity:** High
- **Triggering conditions:** Exporting Markdown archive before creating a JSON backup, or importing a malformed/newer-version/orphaned JSON file.
- **Reproduction steps:**
  1. Open `Privacy & Data` and tap `"Export readable Markdown archive"` -> `"Last backup"` updates to today even though no restorable `.json` exists.
  2. Restore a JSON file with `formatVersion > 1` or a milestone referencing a missing `goalId`.
- **Expected behavior:** Only JSON backup export updates `lastBackupAtMillis`; restore validates `formatVersion`, filters/repairs orphaned foreign keys before `withTransaction` inserts, cancels active focus timer state, and shows clear errors without corrupting existing data.
- **Actual or suspected behavior:** `exportMarkdownReport()` invokes `exportBackupBundle()` (which records `lastBackupAtMillis`); `restoreFromBackup()` inserts unvalidated child records that can throw `SQLiteConstraintException` on foreign keys and leaves prior `FocusTimerPersistedState` active.
- **User-facing consequences:** Users think Markdown export is a backup, and partially invalid backup imports fail unpredictably.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/data/repository/YearOsRepository.kt` (lines 207–229, 266–283).
- **Root cause:** Shared `exportBackupBundle()` side effect and absent pre-insert integrity validation.
- **Recommended correction:** Separate `buildBackupBundle(recordTimestamp: Boolean)` so Markdown export does not touch `lastBackupAtMillis`; validate `formatVersion` and filter orphaned child rows before transaction inserts; cancel running focus timer and reset `_isJournalUnlocked` on restore.
- **Verification method:** Unit test verifying `exportMarkdownReport()` preserves `lastBackupAtMillis == 0L`, and `restoreFromBackup()` safely ignores unsupported versions or orphaned child rows.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-013 — Raw `YYYY-MM-DD` and `HH:mm` text inputs reject natural typing (`7:30`, `2027-2-5`) and lack M3 Date/Time Pickers
- **Affected screen or feature:** `GoalsScreen`, `GoalDetailsScreen`, `HabitEditorScreen`, `TaskEditorScreen`, `FutureSelfScreen`, `NotificationPreferencesScreen`
- **User perspective:** Non-Technical User, Unpredictable User, User Retention, Visual and Interaction Quality
- **Severity:** High
- **Triggering conditions:** Picking or typing any date or reminder time across forms.
- **Reproduction steps:** Enter `"7:30"` in `HabitEditorScreen` / `NotificationPreferencesScreen` or `"2027-3-5"` in `TaskEditorScreen` / `GoalsScreen`.
- **Expected behavior:** Tapping date/time fields opens native Material 3 `DatePickerDialog` / `TimePicker`, and typed entries normalize `"7:30"` → `"07:30"` and `"2027-3-5"` → `"2027-03-05"`.
- **Actual or suspected behavior:** Raw `OutlinedTextField` rejects unpadded numbers and requires manual hyphen/colon entry on mobile keyboards.
- **User-facing consequences:** Frequent validation errors and tedious mobile typing friction.
- **Supporting evidence:** `GoalsScreen.kt` (line 420); `GoalDetailsScreen.kt` (lines 213, 462); `HabitEditorScreen.kt` (line 216); `TaskEditorScreen.kt` (lines 163, 178); `FutureSelfScreen.kt` (line 185); `NotificationPreferencesScreen.kt` (lines 147, 181).
- **Root cause:** Raw string inputs used without Material 3 DatePicker/TimePicker dialogs or normalization helpers.
- **Recommended correction:** Add clickable Material 3 `DatePickerDialog` and `TimePicker` dialogs with human-readable display labels alongside normalized canonical parsing.
- **Verification method:** Robolectric Compose test selecting a date/time and verifying valid ISO/24h persistence.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-014 — Rapid double-tapping Save/Delete/Archive causes duplicate records and double `popBackStack()` navigation jumps
- **Affected screen or feature:** `HabitEditorScreen`, `TaskEditorScreen`, `GoalDetailsScreen`, `PersonalJournalScreen`, `FutureSelfScreen`, `PrivacyDataScreen`
- **User perspective:** Unpredictable and Impatient User
- **Severity:** High
- **Triggering conditions:** Double-tapping Save, Seal, Archive, or Delete buttons before the IO coroutine finishes.
- **Reproduction steps:**
  1. Tap `"Save habit"`, `"Save to timeline"`, `"Save entry"`, or `"Seal capsule"` twice rapidly.
  2. Or tap confirm on `"Archive"` / `"Delete"` twice rapidly.
- **Expected behavior:** Primary mutations lock against re-entry until complete (`isSaving` / debounce), and back navigation pops at most once when still on the active destination.
- **Actual or suspected behavior:** Multiple coroutines enqueue duplicate inserts (`id = 0L`) in Journal/Capsules/Habits/Tasks and invoke `navController.popBackStack()` twice, popping two routes back.
- **User-facing consequences:** Duplicate records and disorienting double-back navigation skips.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/viewmodel/YearOsViewModel.kt` (lines 308–314, 358–372, 377–395, 492–510, 580–598); `app/src/main/java/com/yearos/android/navigation/YearOsNavigation.kt` (lines 189–245).
- **Root cause:** Missing re-entrancy/debounce guards and unguarded `popBackStack()` inside async callbacks.
- **Recommended correction:** Disable/guard submit buttons while saving and verify current destination (`currentBackStackEntry?.destination?.hasRoute(...)`) or Lifecycle `RESUMED` state before calling `popBackStack()`.
- **Verification method:** Robolectric Compose test simulating rapid double clicks on Save and verifying single insertion + single back-stack pop.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-015 — `InsightsScreen` tallest focus bar clips its axis label invisible, and Goal Pace prints `"On pace"` even when `0 of N` goals are on track
- **Affected screen or feature:** `InsightsScreen`
- **User perspective:** Visual and Interaction Quality, Data Reliability, Non-Technical User
- **Severity:** Medium
- **Triggering conditions:** Logging any focus session in the current Week/Month, or having active goals with `onTrackGoalsCount == 0`.
- **Reproduction steps:**
  1. Log a 60m focus session on Monday and open `InsightsScreen` -> Monday's bar has `ratio = 1f`.
  2. Create an active goal due tomorrow with 0% progress and view `"goal pace"`.
- **Expected behavior:** Bar chart reserves dedicated space for x-axis labels below the bar plot area so `M..S` / `W1..W4` never clip; goal pace label accurately reads `"On pace"`, `"Mixed pace"`, or `"Needs focus"` based on `onTrackGoalsCount`.
- **Actual or suspected behavior:** `Box(Modifier.fillMaxHeight(1f))` consumes the full `120.dp` `Column`, squeezing `Spacer` and `Text(label)` out; line 306 always displays `"On pace"` whenever `activeGoalsCount > 0`.
- **User-facing consequences:** Missing chart label on the peak day/week and misleading `"On pace"` badge when behind schedule.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/screens/InsightsScreen.kt` (lines 225–245, 306).
- **Root cause:** Fractional `fillMaxHeight` placed directly inside a `Column` alongside fixed sibling `Text` rather than inside a `weight(1f)` wrapper `Box`, plus hardcoded `"On pace"` branch.
- **Recommended correction:** Wrap the bar `Box` in `Box(Modifier.weight(1f), contentAlignment = Alignment.BottomCenter)` above the label `Text`, and compute pace text dynamically from `onTrackGoalsCount` vs `activeGoalsCount`.
- **Verification method:** Robolectric Compose bounds assertion confirming tallest bar label height > 0, and assertion on goal pace label when `onTrackGoalsCount == 0`.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-016 — `DeepFocusScreen` counts `5m Break` completions as Deep Focus hours and resets active timer without confirmation
- **Affected screen or feature:** `DeepFocusScreen`, `YearOsViewModel`, `AnalyticsEngine`, `TodayDashboardScreen`, `InsightsScreen`, `YearWrappedScreen`
- **User perspective:** Everyday User, Impatient User, Data Reliability
- **Severity:** Medium
- **Triggering conditions:** Completing a `5m Break` session, or tapping a preset chip while a timer is running.
- **Reproduction steps:**
  1. Complete a `5m Break` -> `FocusSessionEntity(modeLabel = "Break")` is logged and summed into `"Focus today"`, `"Deep focus trend"`, and `"Year Wrapped"`.
  2. Start a 50m Deep session and tap `"25m Pomodoro"` -> timer resets immediately with no confirmation.
- **Expected behavior:** Break intervals do not inflate Deep Focus totals; switching presets while `timer.isRunning` asks confirmation via `YearOsConfirmationDialog`.
- **Actual or suspected behavior:** All `FocusSessionEntity` rows sum into Deep Focus stats regardless of `modeLabel`, and preset taps immediately abort active sessions.
- **User-facing consequences:** Inflated focus analytics and accidental loss of running sessions.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/viewmodel/YearOsViewModel.kt` (lines 184–189, 416–430); `app/src/main/java/com/yearos/android/domain/AnalyticsEngine.kt` (lines 122, 173, 271); `app/src/main/java/com/yearos/android/ui/screens/TodayDashboardScreen.kt` (line 123).
- **Root cause:** Absence of `modeLabel != "Break"` filter in focus aggregations and missing confirmation guard in `DeepFocusScreen`.
- **Recommended correction:** Exclude `modeLabel == "Break"` from Deep Focus totals/charts (still visible in session history with `"Break"` badge) and prompt confirmation before switching presets mid-session.
- **Verification method:** Unit test verifying `Break` sessions do not increment `totalPeriodFocusMinutes` or `YearWrappedStats.totalFocusMinutes`.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-017 — `LifeBalanceScreen` 7-axis radar chart renders without axis labels
- **Affected screen or feature:** `LifeBalanceScreen`
- **User perspective:** Visual and Interaction Quality, Non-Technical User
- **Severity:** Medium
- **Triggering conditions:** Viewing `LifeBalanceScreen`.
- **Reproduction steps:** Open `Insights` -> `Life Balance check-in` and examine the radar polygon `Canvas`.
- **Expected behavior:** All 7 spokes (`Health`, `Career`, `Finances`, `Relationships`, `Growth`, `Well-being`, `Recreation`) display readable labels around the perimeter.
- **Actual or suspected behavior:** `Canvas` draws concentric heptagons and data polygon with zero text labels.
- **User-facing consequences:** Radar polygon spikes cannot be identified visually without guessing spoke order.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/screens/LifeBalanceScreen.kt` (lines 110–159).
- **Root cause:** `TextMeasurer` / `drawText` vertex labels omitted from `Canvas`.
- **Recommended correction:** Measure and draw all 7 domain labels outside `maxRadius` using `rememberTextMeasurer()`.
- **Verification method:** Robolectric Compose render check confirming labels render without overlap.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-018 — `YearOsViewModel` polls every 1s continuously even when idle (battery drain) and uses wall-clock `System.currentTimeMillis()` for countdowns
- **Affected screen or feature:** `YearOsViewModel`
- **User perspective:** Android Device and Environment (battery, clock/timezone transitions)
- **Severity:** Medium
- **Triggering conditions:** Normal idle app usage or wall-clock/timezone changes during an active Deep Focus timer.
- **Reproduction steps:** Inspect `YearOsViewModel.init` (lines 165–177) and `toggleFocusStartPause` (line 459).
- **Expected behavior:** Midnight rollover updates via lifecycle `ON_RESUME` + targeted delay to next midnight; countdown ticker runs ONLY while `focusTimer.isRunning == true`.
- **Actual or suspected behavior:** `while (true) { ... delay(1_000L) }` allocates a `GregorianCalendar` and checks date/timer every 1 second indefinitely while the ViewModel is alive.
- **User-facing consequences:** Unnecessary CPU wakeups/battery drain during idle sessions and active timer skew on wall-clock adjustments.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/viewmodel/YearOsViewModel.kt` (lines 165–201, 459).
- **Root cause:** Unconditional 1-second infinite loop in `ViewModel.init`.
- **Recommended correction:** Trigger `refreshDate()` on activity `ON_RESUME` + single-shot midnight delay, and run the 1-second countdown flow via `prefsRepo.focusTimerFlow.map { it.isRunning }.distinctUntilChanged().collectLatest` only when running.
- **Verification method:** Coroutine test verifying idle ViewModel executes zero 1s ticks when timer is paused/stopped.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-019 — Missing `imePadding()` causes soft keyboard obstruction on forms, and fixed heights clip nav/chip labels at large font scales
- **Affected screen or feature:** Form screens (`TodayDashboardScreen`, `GoalDetailsScreen`, `HabitEditorScreen`, `TaskEditorScreen`, `PersonalJournalScreen`, `FutureSelfScreen`, `DailyPlannerScreen`), `YearOsComponents` (`YearOsFloatingNavBar`, `YearOsPillChip`), `YearInPixelsScreen`, `InsightsScreen`
- **User perspective:** Visual and Interaction Quality, Android Device and Environment (large font sizes, small screens)
- **Severity:** Medium
- **Triggering conditions:** Opening soft keyboard on lower form inputs under `enableEdgeToEdge()`, or enabling `1.5x–2.0x` system font scaling.
- **Reproduction steps:**
  1. Tap `"Daily reflection"` on `TodayDashboardScreen` or `"Unlock date"` on `FutureSelfScreen` on a mobile screen.
  2. Set system Font Scale to `1.5x` and inspect `YearOsPillChip` (`height(40.dp)`), `YearOsFloatingNavBar` (`height(52.dp)`), `YearInPixelsScreen` year pills, and `InsightsScreen` Week/Month chips.
- **Expected behavior:** Scrollable forms include `Modifier.imePadding()`; interactive chips and nav items use `heightIn(min = 48.dp)` and scale smoothly without clipping or falling below 48dp touch targets.
- **Actual or suspected behavior:** `imePadding()` is missing on all form containers; fixed `.height(40.dp)` / `.height(52.dp)` and tight `vertical = 4.dp` / `6.dp` chip paddings clip scaled fonts and produce `< 48dp` touch targets.
- **User-facing consequences:** Keyboard covers lower text inputs, and accessibility large-font users experience clipped text and cramped tap targets.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/components/YearOsComponents.kt` (lines 273, 399); `TodayDashboardScreen.kt` (line 163); `YearInPixelsScreen.kt` (line 166); `InsightsScreen.kt` (lines 151, 165).
- **Root cause:** Edge-to-edge layout without `imePadding()` and fixed-height modifiers instead of minimum-height constraints.
- **Recommended correction:** Apply `Modifier.imePadding()` to scrollable form screens, replace fixed heights on chips/nav items with `heightIn(min = 48.dp)`, and expand year/week-month toggle touch targets to `>= 48dp`.
- **Verification method:** Robolectric Compose test with `fontScale = 1.5f` asserting touch bounds `>= 48.dp` and no text clipping; runtime emulator check for IME scrolling.
- **Testing status:** Confirmed through source code evidence (layout/heights); runtime IME occlusion requires runtime verification.

---

### AUDIT-020 — `NinetyDayResetScreen` counts all-time wins as "past 90 days" and inserts duplicate quarter rows on re-save
- **Affected screen or feature:** `NinetyDayResetScreen`, `YearOsRepository`
- **User perspective:** Long-Term User, Data Reliability, Everyday User
- **Severity:** Medium
- **Triggering conditions:** Having completed goals/milestones older than 90 days, or updating a locked quarterly reset plan.
- **Reproduction steps:**
  1. Complete goals/milestones in Q1, then open `90-Day Reset` in Q3 -> Step 1 displays all-time counts under `"from the past 90 days"`.
  2. Lock the quarter plan, edit a note, and tap `"Lock plan"` again -> creates a second DB row for the same `quarterKey`.
- **Expected behavior:** Step 1 filters completions within `[todayIso - 90 days, todayIso]`; saving a reset for an existing `quarterKey` updates that record cleanly.
- **Actual or suspected behavior:** Counts all-time rows and inserts a new row (`id = 0L`) on every save.
- **User-facing consequences:** Misleading quarterly win counts and duplicate quarterly reset entries in database/backups.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/screens/NinetyDayResetScreen.kt` (lines 48–49); `app/src/main/java/com/yearos/android/data/repository/YearOsRepository.kt` (line 169).
- **Root cause:** Missing 90-day date filter and missing `existingReset?.id ?: 0L` reuse on upsert.
- **Recommended correction:** Filter `completedDateIso` to the last 90 days in `NinetyDayResetScreen` and reuse `existingReset?.id ?: 0L` when saving `QuarterlyResetEntity`.
- **Verification method:** Unit test re-saving a `QuarterlyResetEntity` for the same `quarterKey` and verifying row count remains 1.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-021 — `ComebackModeScreen` duplicates restart tasks on repeated use, and `FutureSelfScreen` allows past unlock dates without delete support
- **Affected screen or feature:** `ComebackModeScreen`, `FutureSelfScreen`, `YearOsViewModel`
- **User perspective:** Unpredictable User, Everyday User, Mistake Recovery
- **Severity:** Medium
- **Triggering conditions:** Activating Comeback Mode more than once on the same day, entering today/past date in `FutureSelfScreen`, or trying to delete a sealed capsule typo.
- **Reproduction steps:**
  1. Open `ComebackModeScreen` and tap `"Start gentle restart"` twice in the same day -> duplicate tasks appear in Today.
  2. Open `FutureSelfScreen` -> enter `todayIso` or yesterday -> seals as an already-unlocked `"Future"` capsule; no delete action exists.
- **Expected behavior:** `activateComebackRestart` skips micro-steps already scheduled for `todayIso`; `FutureSelfScreen` enforces `unlockDateIso > state.todayIso` and provides confirmation-guarded capsule deletion.
- **Actual or suspected behavior:** Duplicate tasks are inserted and past-dated capsules seal without validation or delete recovery.
- **User-facing consequences:** Cluttered Today list and unremovable mistaken capsules.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/viewmodel/YearOsViewModel.kt` (lines 625–647); `app/src/main/java/com/yearos/android/ui/screens/FutureSelfScreen.kt` (lines 193–211, 224–265).
- **Root cause:** Missing today-task deduplication, missing future-date comparison, and missing `deleteCapsule` flow.
- **Recommended correction:** Deduplicate tasks by title on `todayIso` in `activateComebackRestart`; validate `unlockDateIso > state.todayIso`; add `deleteCapsule` with `YearOsConfirmationDialog`.
- **Verification method:** Unit/Robolectric test verifying idempotent Comeback restart and rejection of `unlockDateIso <= todayIso`.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-022 — `TodayDashboardScreen` hides Rest Day state, has a dead `"Add a goal milestone"` tap, and silently truncates >6 habits
- **Affected screen or feature:** `TodayDashboardScreen`
- **User perspective:** Everyday User, First-Time User, Cross-Feature Interaction
- **Severity:** Medium
- **Triggering conditions:** Marking Today as a Rest Day, having 0 active milestones, or scheduling 7+ habits today.
- **Reproduction steps:**
  1. Mark Today as a Rest Day -> return to `Today` -> no Rest Day indicator appears.
  2. With 0 milestones, tap `"Next milestone / Add a goal milestone"` card -> nothing happens.
  3. Create 7 daily habits -> 7th habit does not appear on `Today` and no `"+1 more"` cue is shown.
- **Expected behavior:** `TodayDashboardScreen` displays a calm Rest Day indicator when active, routes `"Add a goal milestone"` tap to `GoalsRoute`, and shows a `"+N more"` chip linking to `HabitTrackerRoute` when >6 habits exist.
- **Actual or suspected behavior:** No Rest Day badge, `onClick` does nothing when `nextMilestone == null`, and `.take(6)` silently truncates habits.
- **User-facing consequences:** Confusing dead-end card and apparent disappearance of habits beyond 6.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/screens/TodayDashboardScreen.kt` (lines 494, 524–569).
- **Root cause:** Missing `onOpenGoals` fallback callback, missing Rest Day banner pill, and silent `.take(6)`.
- **Recommended correction:** Add `onOpenGoals` navigation for empty `"Next milestone"` card, display `"Rest day active"` pill when `existingDayNote?.isRestDay == true`, and display `"View all N habits"` pill when `todayHabits.size > 6`.
- **Verification method:** Robolectric Compose test clicking empty `"Next milestone"` card and verifying `onOpenGoals` triggers, plus 7-habit cue check.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-023 — First-time discoverability friction: hidden tools under `You`, unexplained `"P1"` badge, and misleading 3-dot onboarding progress bar
- **Affected screen or feature:** `OnboardingScreen`, `TodayDashboardScreen`, `DailyPlannerScreen`, `ProfileSettingsScreen`
- **User perspective:** First-Time User, Non-Technical User, User Retention
- **Severity:** Medium
- **Triggering conditions:** First-time exploration without prior knowledge of the app.
- **Reproduction steps:**
  1. Launch `OnboardingScreen`: top-left shows 3 step segments (`[active, inactive, inactive]`), yet everything is on one static scrolling page where segments 2 and 3 never fill.
  2. Explore bottom tabs (`Today`, `Goals`, `Year`, `Insights`, `You`): `Personal Journal`, `Vision Board`, `Future Self`, `90-Day Reset`, and `Comeback Mode` are hidden inside `You`; `"Timeline"` / `"P1"` lack plain-language clarity for non-technical users.
- **Expected behavior:** Onboarding header matches its single-screen quick setup (or uses a true 3-step flow); plain language (`"Top Priority"` instead of `"P1"`, `"Planner"` instead of `"Timeline"`, plus a `"Open full journal"` shortcut on `Daily reflection`) improves discoverability without cluttering UI.
- **Actual or suspected behavior:** Static 3-segment indicator never advances; cryptic `"P1"` abbreviation; key reflection tools buried only under `You`.
- **User-facing consequences:** First-time/non-technical users miss core features or assume onboarding is stuck on Step 1 of 3.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/screens/OnboardingScreen.kt` (lines 102–124); `app/src/main/java/com/yearos/android/ui/screens/DailyPlannerScreen.kt` (line 284); `app/src/main/java/com/yearos/android/ui/screens/TodayDashboardScreen.kt` (line 351).
- **Root cause:** Static step-bar relic, abbreviated label `"P1"`, and missing reflection shortcut from `TodayDashboardScreen`.
- **Recommended correction:** Replace the misleading 3-segment bar in `OnboardingScreen` with a single `"Quick Setup"` pill (or 3 real interactive steps); replace `"P1"` with `"Priority"`; add `"Full journal"` link on Today's `"Daily reflection"` card.
- **Verification method:** Compose UI test verifying `"Priority"` badge and `"Full journal"` navigation.
- **Testing status:** Confirmed through source code evidence.

---

### AUDIT-024 — Banner timeout race on repeated identical messages, year-chip overflow in `YearWrappedScreen`, and deprecated `EventNote` icon warning
- **Affected screen or feature:** `YearOsViewModel`, `YearWrappedScreen`, `DailyPlannerScreen`
- **User perspective:** Impatient User, Long-Term User (5+ years), Code Quality
- **Severity:** Low
- **Triggering conditions:** Triggering two identical `showBanner` messages within 3.5s, accumulating 5+ years in `YearWrappedScreen`, or compiling `DailyPlannerScreen`.
- **Reproduction steps:**
  1. Toggle Rest Day twice within 2 seconds -> first timeout clears the second banner early.
  2. Open `YearWrappedScreen` with 5+ active years -> unscrollable `Row` crowds year chips.
- **Expected behavior:** `showBanner` cancels any prior dismiss `Job`; `YearWrappedScreen` year chips scroll horizontally; `Icons.AutoMirrored.Rounded.EventNote` is used.
- **Actual or suspected behavior:** Competing 3.5s coroutines collide on identical strings; non-scrollable year `Row`; deprecation warning at compile time.
- **User-facing consequences:** Premature banner dismissal on rapid actions and cramped chips after 5+ years.
- **Supporting evidence:** `app/src/main/java/com/yearos/android/ui/viewmodel/YearOsViewModel.kt` (lines 203–211); `app/src/main/java/com/yearos/android/ui/screens/YearWrappedScreen.kt` (line 125); `app/src/main/java/com/yearos/android/ui/screens/DailyPlannerScreen.kt` (line 235).
- **Root cause:** Unmanaged timeout coroutine, non-scrollable `Row`, and deprecated icon import.
- **Recommended correction:** Track and cancel `bannerJob` in `YearOsViewModel`, add `horizontalScroll(rememberScrollState())` to `YearWrappedScreen` year chips, and switch to `Icons.AutoMirrored.Rounded.EventNote`.
- **Verification method:** Unit test for `bannerJob` replacement + zero deprecation warning on compile.
- **Testing status:** Confirmed through source code evidence.

---

## 3. Prioritized Correction Plan

1. **Batch 1 — Critical Data Integrity, Privacy & Background Timer Fixes**
   - `AUDIT-001`: Add `TaskLogEntity` + Room v1→v2 migration for per-date recurring task completions and accurate Year in Pixels tracking.
   - `AUDIT-002`: Disable Android cloud Auto Backup (`allowBackup="false"` + explicit exclusions in `backup_rules.xml` & `data_extraction_rules.xml`).
   - `AUDIT-003`: Relock Private Journal on `ON_STOP` / route exit, enable `FLAG_SECURE` when protected journal is open, and handle biometric cancellation cleanly.
   - `AUDIT-004`, `AUDIT-016` & `AUDIT-018`: Make `FocusTimerWorker` persist non-Break completions idempotently, remove 1s DataStore disk writes, stop idle 1s ViewModel polling, and confirm before switching active presets.

2. **Batch 2 — Cross-Feature Consistency, File Lifecycle & Form Reliability**
   - `AUDIT-005` & `AUDIT-012`: Delete orphaned Vision Board image files on delete/wipe, render missing-file fallback after restore, fix Markdown export backup timestamp inflation, validate backup schema/FK integrity, and sync reminders on restore.
   - `AUDIT-006` & `AUDIT-007`: Prevent Flow re-emissions from overwriting unsaved drafts, migrate editor drafts to `rememberSaveable`, pass `selectedDateIso` from `DailyPlannerScreen` to `TaskEditorScreen`, and add direct priority editing on `TodayDashboardScreen`.
   - `AUDIT-009`, `AUDIT-010`, `AUDIT-011` & `AUDIT-014`: Exclude pre-creation & protected rest days from Insights consistency, align Onboarding/Goals categories, add Priority editing & Archived goals view/restore, request `POST_NOTIFICATIONS` smoothly + respect habit reminder schedules, and guard all forms/actions against double-tap duplicates & double-`popBackStack()`.

3. **Batch 3 — Visual Quality, Accessibility, Pickers & Edge-Case Polish**
   - `AUDIT-008`, `AUDIT-015` & `AUDIT-017`: Fix `YearInPixelsScreen` true calendar month layout & scrollable years, fix `InsightsScreen` tallest bar label clipping & goal-pace status, and add 7-axis labels to `LifeBalanceScreen` radar chart.
   - `AUDIT-013` & `AUDIT-019`: Add Material 3 `DatePickerDialog`/`TimePicker` dialogs with permissive normalization, add `imePadding()` to scrollable forms, and enforce `>= 48.dp` touch targets/scaled-font safety across chips & floating nav bar.
   - `AUDIT-020` – `AUDIT-024`: Fix 90-day reset window & duplicate quarter rows, deduplicate Comeback restart tasks, validate future capsule unlock dates + add delete, improve Today Rest Day/empty milestone/>6 habits/journal discoverability, fix Onboarding step indicator & `"P1"` jargon, and resolve banner job & icon deprecation.

4. **Batch 4 — Regression Tests & Final Verification**
   - Add automated unit and Robolectric tests covering every corrected bug (`TaskLogEntity` recurrence, Room v1→v2 migration, `FocusTimerWorker` completion, `Insights` Day-1 consistency, backup orphan safety, biometric `ON_STOP` relock, large font scale, and double-tap guards) and run `compile_applet`, `:app:testDebugUnitTest`, `:app:assembleDebug`, and `:app:minifyReleaseWithR8`.

---

## 4. Resolution & Verification Status Addendum (2026-12-07)

All historical findings (`AUDIT-001`–`AUDIT-024`) were reconciled with `YearOS_MASTER_FIX_AND_UX_AUDIT.md` (`LOG-01`–`LOG-06`, `UX-01`–`UX-38`, `NEW-01`–`NEW-10`) in `YEAROS_MASTER_ISSUE_REGISTER.md` and `YEAROS_RELEASE_VERIFICATION.md`:
- **Implemented & Verified via Automated JVM/Robolectric Suite (`60 / 60` passing), `:app:lintDebug` (0 errors), `:app:assembleDebug`, and `:app:minifyReleaseWithR8`:** Room v3 (`MIGRATION_2_3`, exported `3.json`), transactional focus timer & toggles, v2 backup with bounded portable vision images & rollback, preview confirmation, authenticated journal lock disable, DataStore drafts, WCAG Light/Dark contrast tokens & `Surface` root scoping, Month Zoom `>=48dp` grid, Spotlight Coach Marks, Universal Quick Add, and Goals/Planner/Habits search/sort/pause refinements.
- **Remaining NOT VERIFIED (No Physical Device / Emulator or Upload Keystore in Container):** Real device TalkBack, hardware `BiometricPrompt` & `FLAG_SECURE` Recents check, live Android 13–16 notification shade / Doze delivery, physical IME keyboard scrolling, 60/90/120Hz frame timing, and signed Play AAB packaging.
