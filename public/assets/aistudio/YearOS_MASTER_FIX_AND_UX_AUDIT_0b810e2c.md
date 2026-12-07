# YearOS | Master Correction & Release Quality Specification

**Target:** Existing Android application, `com.yearos.android`  
**Repository:** https://github.com/NiranjanYadavIN/YearOS  
**Baseline reviewed:** main tree `5ff11c0c1d87a56ec2084ee9d6fb79ee54d817ba`  
**Purpose:** Repair, refine, verify and prepare the existing application for release. This is not a new-app PRD.

## 1. Non-negotiable execution contract

Act as a senior Android engineer, UX researcher, accessibility specialist and QA engineer. Inspect the current repository and existing `USER_EXPERIENCE_AUDIT.md` before editing. Reconcile previous fixes with the current implementation; do not blindly reapply stale findings. Preserve Kotlin, Compose, Material 3, Room, DataStore, Navigation Compose, WorkManager, package identity, existing user data, all existing features and the YearOS visual identity. Keep the app free, offline-first, English (US), without login, ads, subscriptions, Firebase, mandatory backend or tracking. Preserve min SDK 24 and compile/target SDK 36 unless a documented compatibility issue requires explicit approval. Do not reset the database, use destructive migration, replace the app with a prototype, or silently remove functionality.

Scan the entire repository first, including all screens, shared components, navigation, lifecycle, repositories, DAO, migrations, calendar and analytics engines, workers, backup utilities, resources, build configuration and tests. Create a consolidated issue register before batch corrections. Continue through the full scope rather than stopping after each bug. Make focused, reviewable changes. Do not claim completion based on compilation alone. Do not invent test results. If an emulator/device or build dependency is unavailable, document the blocker and the exact remaining verification.

### Evidence and priority rules

The 44 entries below are historical audit findings, not 44 independently reproduced runtime defects. **C** = source-observed behavior requiring verification against intended behavior; **R** = plausible risk requiring reproduction or deeper inspection; **U** = usability gap/proposed correction; **D** = user-reported device defect. P0 = data loss/security or unusable core flow; P1 = major incorrect behavior; P2 = significant usability/accessibility; P3 = polish. Priorities are proposed and must be reconciled after reproduction. Preserve IDs, merge duplicate root causes without losing coverage, and mark false positives with evidence. Line numbers refer to the reviewed baseline and may drift.

## 2. Mandatory issue register: backend and business logic

| ID | Priority / evidence | Source and problem | Required correction and acceptance |
|---|---|---|---|
| LOG-01 | P0/R | `YearOsRepository.kt` 202–218: focus completion claimed in preferences before Room insert; interruption can lose a session. | Persist a stable session identifier and enforce idempotent durable completion; reconcile interrupted operations. Test process death between steps and concurrent worker/UI completion: exactly one session survives. |
| LOG-02 | P1/C | `ReminderWorkers.kt` 307–347: completion result ignored before notification. | Notify only for the intended valid completion, with deduplication; cancelled, stale and already completed sessions must not generate misleading alerts. |
| LOG-03 | P1/C | `AnalyticsEngine.kt` 190–200: monthly chart uses `chunked(7).takeLast(4)`, potentially excluding days included in total. | Define period boundaries, include every date exactly once, label partial buckets, and verify chart sums equal the displayed total. Test 28–31 days and year boundaries. |
| LOG-04 | P1/C | `AnalyticsEngine.kt` 254–259: progress >= 50% OR days left >= 14 can classify overdue goals as on track. | Explicitly classify overdue, completed, archived, on-track and at-risk goals; define expected pace using dates and progress. Test overdue 90% goal and distant low-progress goal. |
| LOG-05 | P0/R | `YearOsRepository.kt` 452–471: restore DB, files, timer and preferences span separate operations. | Stage and validate entire backup before mutation; use transactional DB changes and recoverable file/preferences coordination. Simulate failures at every boundary; preserve or recover previous data. |
| LOG-06 | P1/R | `YearOsRepository.kt` 158–180: task toggle uses separate read/write operations. | Serialize or transact state changes, enforce unique completion records and deterministic rapid-tap behavior. Test concurrent toggles and recurring task isolation. |

## 3. Mandatory issue register: UI and UX

| ID | Priority / evidence | Source / observed problem | Required correction and acceptance |
|---|---|---|---|
| UX-01 | P0/R | PersonalJournalScreen 100–106: draft uses remember. | Preserve unsaved text, mood, gratitude and prompt across rotation, navigation and process recreation; protect private drafts. |
| UX-02 | P0/C | PersonalJournalScreen 298–312: clears draft immediately after callback. | Clear only after durable success; on failure keep text and offer retry without duplicate entries. |
| UX-03 | P2/U | PersonalJournalScreen 341–378: history lacks editing. | Provide edit flow preserving identity/date and explicit save/cancel; respect journal lock. |
| UX-04 | P2/R | YearInPixelsScreen 283–329: 16dp cells, dense grid. | Preserve annual overview but provide accessible date selection, zoom/month detail or equivalent large-target alternative; TalkBack announces full date/status. |
| UX-05 | P1/C | DailyPlannerScreen 105–107, 282–284: remembered hour and hour-only comparison. | Refresh with lifecycle/time changes; compare full start/end times and selected date. Test 10:05 vs 10:55, midnight and timezone changes. |
| UX-06 | P0/R | FutureSelfScreen 70–77, 208–229: volatile letter draft and premature clearing. | Persist private draft; clear only after successful seal; prevent duplicate capsules. |
| UX-07 | P2/C | OnboardingScreen 61–74: preselected priorities and volatile list. | Make defaults explicit or start unselected; preserve selections; skip must not create unintended data. |
| UX-08 | P2/R | YearOsComponents 493–516: fixed 52dp primary button. | Use minimum rather than rigid height, allow wrapping/scaling; test 200% font and narrow screens. |
| UX-09 | P2/R | YearOsComponents 335–373: equal-weight single-line navigation labels. | Keep all destinations understandable at large font/display sizes; accessible selected semantics and safe insets. |
| UX-10 | P2/R | Journal and planner non-lazy lists. | Use lazy rendering, stable keys, efficient queries and preserved scroll where appropriate; benchmark large datasets. |
| UX-11 | P1/R | GoalsScreen 400–408: volatile new-goal draft. | Preserve fields and date picker state; warn before intentional discard; retain on save failure. |
| UX-12 | P1/C | VisionBoardScreen 305–323: chips with empty onClick. | Implement intended filter/action or render as clearly noninteractive labels; no deceptive controls. |
| UX-13 | P1/C | VisionBoardScreen 443: goals.take(4). | Searchable selector for every eligible goal, with clear selected state and unlink option. |
| UX-14 | P1/R | VisionBoardScreen 344–350: image copy failure becomes empty string. | Show actionable error; retain previous image/draft; handle cancelled picker, revoked URI, corrupt image and low storage. |
| UX-15 | P1/C | VisionBoardScreen 471–480: dialog closes before async save completes. | Await durable save, show progress/error, retain draft and prevent duplicate submissions. |
| UX-16 | P1/C | GoalDetailsScreen 427–438: immediate milestone deletion. | Provide undo or confirmation appropriate to irreversible consequences; update linked progress consistently. |
| UX-17 | P1/R | HabitEditorScreen 358: isActive=true on save. | Preserve existing active/paused status unless user explicitly changes it; verify whether inactive habits are reachable. |
| UX-18 | P1/R | NinetyDayResetScreen 75–79: volatile notes/pillars. | Persist drafts per quarter and prevent accidental cross-quarter overwrites. |
| UX-19 | P1/R | LifeBalanceScreen 74–80: volatile scores. | Preserve all seven scores and distinguish unsaved from saved assessment. |
| UX-20 | P1/C | GoalDetailsScreen 549–553: dirty flag cleared before save result. | Clear dirty state only on success; retain edits on failure and handle concurrent updates. |
| UX-21 | P2/R | TaskEditor/HabitEditor goal chips scale poorly. | Searchable accessible selector with none option and archived-goal handling; test hundreds of goals. |
| UX-22 | P2/R | YearWrappedScreen 68: selected year in remember. | Preserve year across recreation and navigation; do not silently switch report. |
| UX-23 | P0/R | YearOsViewModel 903–908: disabling journal lock sets unlocked without authentication in this method. | Verify all call paths; require biometric/device credential before disabling protection or accessing locked content; fail closed. |
| UX-24 | P0/R | PrivacyDataScreen 90 / ViewModel 946–965: restore picker directly initiates restore. | Validate and preview backup, explicitly confirm replacement and offer pre-restore backup; cancellation leaves data unchanged. |
| UX-25 | P1/R | ViewModel 950–954: backup readText loads whole file. | Bound input size and decoded image sizes; stream/stage where practical; reject malformed or oversized data gracefully. |
| UX-26 | P2/C | ViewModel 961–962: generic Invalid backup file for different failures. | Distinguish format/version, permission, storage, IO and post-restore scheduling errors; report actual outcome. |
| UX-27 | P1/R | ViewModel 520–527: habit saved before reminder sync. | Separate durable save success from reminder status; retry scheduling without creating another habit. |
| UX-28 | P1/R | ViewModel 506–515, 549–550, 561–562: operations lack local error handling. | Audit coroutine exception boundaries; surface actionable failures without crashing or falsely reporting success. |
| UX-29 | P1/D | Insights dark mode: user reports text blending into background on actual APK. | Identify exact affected component using screenshot/device; audit effective composited colors across every screen. Do not assume palette alone fixes it. |
| UX-30 | P1/C | GoalsScreen 94–99: quarterly momentum averages current goals without explicit quarter filtering. | Define quarterly metric and filter accordingly or rename honestly; test goals spanning quarters. |
| UX-31 | P1/C | YearInPixelsScreen 75–82: year selector excludes task logs and day notes. | Derive available years from all relevant activity sources; test a historical year with only planner activity. |
| UX-32 | P1/C | DailyPlannerScreen 89–103: changing date resets unsaved scratchpad. | Persist drafts keyed by date; switching dates and returning restores exact text. |
| UX-33 | P2/C | TodayDashboardScreen 890–897: blank reflection cannot be saved. | Allow intentional clearing of existing reflection, distinguish empty new entry from deletion. |
| UX-34 | P1/C | ComebackModeScreen 226–239: immediately navigates back after restart callback. | Navigate after confirmed success; retain selected steps on failure; prevent duplicate restart tasks. |
| UX-35 | P2/R | ProfileSettingsScreen 284–286, 345–347: volatile edits and immediate close. | Preserve edits and await success; handle blank names and priority limits consistently. |
| UX-36 | P2/C | TodayDashboardScreen 137–140 vs DailyPlannerScreen 88: fallback tasks called priorities only on Today. | Use consistent priority semantics; label suggested tasks separately; expose all priorities via clear navigation. |
| UX-37 | P2/R | GoalsScreen 230–241: eager list and repeated filtering. | Lazy list and pre-grouped relationships; benchmark large lists and preserve scroll/filter state. |
| UX-38 | P2/R | InsightsScreen 60: Week/Month selection uses remember. | Preserve selection across recreation and intended navigation; verify data matches selected period. |

## 4. Feature-by-feature user journey acceptance specification

For every flow below, test fresh install, normal use, empty state, invalid input, rapid interaction, interrupted save, back navigation, process recreation and a populated database. Record actual results, not just code inspection.

| Feature | Required real-user behavior and edge cases |
|---|---|
| Onboarding | Explain value in plain language; optional name, priorities, first goal/habit; skip without side effects; no forced permissions. Show useful next action after setup; prevent double submission. |
| Today | Make next action obvious above fold; distinguish actual priorities from suggestions; show completed state and overdue items clearly; avoid redundant cards; all overflow links work; preserve reflection; refresh after midnight/resume. |
| Goals | Create, edit, complete, archive, restore and delete with clear consequences; search/filter/sort; validate deadlines; show overdue separately; preserve historical goals; explain progress formula. |
| Goal details | Milestones and linked habits remain consistent; create linked item with goal preselected; verify progress after edits/deletion; warn about deadline conflicts rather than silently changing dates. |
| Habit editor/tracker | Daily/custom weekday schedules, start date, reminders, pause/resume, rest-day protection; do not silently rewrite history when schedule changes. Verify off-schedule toggles, missed-day correction, streak definition and inactive habits. |
| Daily planner/task editor | Date navigation, recurring tasks, completion per occurrence, editing scope (this occurrence vs series if supported), time validation, overnight handling, overlaps, untimed tasks, priority ordering, note persistence; clear current-time indication. |
| Deep focus | Start/pause/resume/cancel/reset; preserve timer across navigation, background and process death; distinguish breaks from focus; task context; exactly-once logging; explain notification restrictions and interrupted sessions. |
| Year in Pixels | 365/366 days, correct weekday/month placement, readable legend, accessible date selection, rest vs no activity vs future; historical years from all activity; share only intended data. |
| Insights | Week/month boundaries and totals consistent; no misleading percentages with zero denominators; clear units and sample size; accurate peak window; actionable observation based on actual data; no text disappearing in either theme. |
| Journal | Search, create, edit, delete/undo, mood and gratitude; protected drafts; explicit save state; private content hidden until authenticated; no sensitive previews in notifications or logs. |
| Vision board | Add/replace/delete photos, all eligible goal links, meaningful filters, stable file ownership, orientation and large image handling; backup/restore includes supported image data; no orphan files. |
| Life balance | Seven dimensions, accessible sliders/controls, clearly defined scale, saved assessment date and history; no misleading diagnosis or comparison; preserve unsaved assessment. |
| Future self | Validate future unlock date; preserve letter draft; sealed content inaccessible through normal UI until eligible; explain local clock limitations (not tamper-proof); confirm deletion; avoid leaking letter/promise through previews. |
| 90-day reset | Correct quarter boundaries, historical reflection and pillars, clear save state; new quarter never overwrites old one; next steps connect to goals/planner where meaningful. |
| Comeback mode | Gentle nonjudgmental copy; selectable small steps; no duplicate tasks on repeat submission; explain exactly what soft ramp changes and when it expires; success before returning to Today. |
| Year wrapped | Accurate selected-year totals, leap years, empty/partial year, archived goals and historical data; share preview excludes private journal text by default. |
| Notifications | Ask permission contextually; reflect OS permission/channel state; schedule/cancel on edits, timezone change, reboot and restore; prevent stale/duplicate reminders; correct destination on tap. Explain WorkManager timing limitations. |
| Profile/settings | Name/priorities edit safely; light/dark/system follows actual configuration; accessible settings labels; replay help; no unintended reset. |
| Privacy/data | Authentication before disabling lock; relock on background according to documented policy; verify recent-app preview protection; explicit backup contents and sensitivity; validated restore preview and confirmation; delete-all requires clear confirmation and cancels workers. |

## 5. Design system and rendering contract

Preserve YearOS Fluid UI, not a generic Material template. Crystal Glass light: background #F5F7F2, surface #FFFFFF, lime #C8F76B, soft green #DCE9CF, forest #2D4F12, text #171C16. Obsidian Glass dark: background #101210, surface #1E211E, lime #C8F76B, text #F4F5EF, secondary #90978C. Preserve Manrope and JetBrains Mono where available, existing visual hierarchy, floating navigation and selective glass. Palette values are design targets; semantic color pairs and measured contrast take precedence over blind reuse.

### 5.1 Contrast audit (mandatory regression for UX-29)

Inspect `InsightsScreen.kt`, `YearOsTonalBanner`, theme extensions, LocalContentColor, all custom Canvas drawing, gradients, alpha overlays, selected/disabled states and nested surfaces. The Pattern noticed banner uses `onSecondaryContainer`; verify the actual banner background before choosing a matching content role. This is an investigation lead, not a confirmed root cause. Measure effective composited foreground/background colors, including glass over variable backgrounds. Normal text >=4.5:1, large text >=3:1, meaningful non-text controls >=3:1 where applicable. Disabled controls have accessibility exceptions but must remain understandable. Do not globally hardcode white text. Test light/dark/system, theme change while each screen is open, chart axes, labels, tooltips, icons, dialogs, chips, placeholders, navigation, error and success states. Capture before/after screenshots of Insights and every affected component.

### 5.2 Layout and accessibility

Use adaptive width, safe drawing/IME insets, scrollable forms and dialogs, minimum 48dp interactive targets (or equivalent accessible alternate control for dense charts), readable wrapping, no clipped text, no overlapping controls. Test 320/360/411/600dp, landscape, gesture and three-button navigation, font scale 1.0/1.3/1.5/2.0 and increased display size. TalkBack must announce role, state, label, errors, chart summaries and selected dates. Do not rely on color alone. Focus order must follow reading order. Keep destructive actions distinct and reachable. Verify keyboard Next/Done, focus scrolling, numeric/date input and back behavior.

### 5.3 Motion, glass and tactile feedback

Use consistent motion tokens, natural spring/easing, purposeful transitions and subtle haptics for confirmed actions. Avoid animation that blocks interaction, duplicate haptics, excessive blur, continuous decorative animation and layout jumps. Respect system animation scale and provide reduced-motion behavior. Glass should be selective, with opaque readable fallback on unsupported or low-performance devices. Measure actual frame timing at available 60/90/120Hz devices; do not claim smoothness from code. Avoid per-frame allocation, expensive blur over scrolling lists, unnecessary recomposition and repeated image decoding. Profile startup, navigation, scrolling, timer and theme switching; report device/API/build and measured results.

## 6. Additional UX refinements (separate from defect fixes)

Implement after P0/P1 correction and regression verification, without expanding the app into a new product. Reuse existing components and check whether an equivalent already exists.

- Skippable spotlight coach marks: dim background, highlight actual control, explain one action at a time, Next/Back/Skip/Done, replay from settings; adapt to scrolling, orientation, TalkBack and large fonts; never trap user or cover target.
- Universal Quick Add: accessible entry for task, habit, goal and journal; preserve selected date/goal context; journal action respects lock; avoid obscuring floating navigation.
- Draft protection: shared pattern for forms, per-entity/date/quarter keys, local durable storage where needed, private draft handling, explicit discard; never clear before durable save.
- Undo: reversible completion/deletion where feasible, clear timeout and durable state; use confirmation for irreversible restore/delete-all; do not promise undo if related records cannot be restored.
- Search and selectors: local search, filters, sorting and empty/no-results states; prioritize goals, tasks, habits and journal; journal search respects authentication.
- Smart empty states: explain purpose and one useful next action, no fake statistics; distinguish loading, empty, error and no matching results.
- Dashboard customization, widgets and swipe shortcuts are optional later enhancements, not release blockers; do not add without validating need and maintaining accessibility.

## 7. Architecture, persistence and security audit

- Inspect navigation routes, back stack, deep links, repeated taps, selected tab restoration, scroll restoration, invalid/deleted entity IDs and onboarding completion. Verify Android back and predictive back where supported.
- Use explicit UI states for loading/saving/success/error; single-flight operations must not silently drop legitimate user actions. Await durable writes before navigation or clearing drafts. Keep retries idempotent.
- Audit Room foreign keys, indexes, unique constraints, cascade effects, transactions, migration 1→2 and any new migration. Preserve real existing databases; export schemas and test migrations with representative data. Never use destructive fallback.
- Verify calendar math using local dates and explicit timezone rules; test DST, timezone travel, leap day, month/quarter/year transitions, midnight while foreground/background, clock changes, future dates and recurring schedules. Define historical schedule semantics before changing analytics.
- Review all analytics against independent expected fixtures; zero data must not produce NaN, false achievements or misleading observations. Distinguish completed tasks from priorities, breaks from deep focus, rest days from missed days.
- Keep backup format versioned and validated; reject invalid dates, references, duplicate IDs, oversized data and unsafe paths. Stage images safely, validate integrity and recover from partial restore. Document whether backup contains unencrypted private content and warn user before export. Never log journal/letter content.
- Audit biometric capability, device credential fallback, cancellation, lock disable, background relock, screen capture/recent apps exposure and all navigation/search/export routes. Local biometric UI gating is not equivalent to encrypted storage; accurately describe protection and threat model.
- Verify notification permission and channel state, unique work names, stale workers, cancellation, reboot and timezone rescheduling. Focus timing must remain accurate even when notification delivery is delayed.
- Review release manifest, exported components, permissions, dependency vulnerabilities, R8 rules, release signing configuration without exposing secrets, resource shrinking and offline behavior. Do not introduce network permissions or tracking unnecessarily.

## 8. Test matrix and mandatory scenarios

| Dimension | Required coverage |
|---|---|
| Android | API 24, representative intermediate API, 31/33/35/36 where available; report untested levels |
| Display | Narrow phone, standard phone, large phone/tablet, landscape; light/dark/system; large fonts; gesture/three-button nav |
| Lifecycle | Rotation, background/foreground, process kill, force stop/relaunch, interrupted file picker, incoming interruption |
| Data | Fresh install, existing v1/v2 DB, empty, populated, corrupted backup, low storage, 1,000 tasks/500 goals/2,000 journal entries and multi-year activity |
| Calendar | Feb 29, Dec 31→Jan 1, quarter change, DST, timezone change, midnight during active timer |
| Concurrency | Rapid save/toggle, duplicate worker, simultaneous timer completion, restore interruption, repeated navigation |
| Accessibility | TalkBack, font 200%, contrast measurements, keyboard navigation where applicable, reduced motion |
| Release | Debug and minified release behavior, offline operation, startup, scrolling, timer, backup round-trip |

Create automated unit tests for calendar, analytics, streaks, recurring tasks and focus idempotency; repository/instrumented tests for transactions, migration and backup; Compose UI tests for core journeys, validation, save failure, theme switching and navigation. Inspect existing tests first and extend them. Run appropriate Gradle tasks (for example `./gradlew testDebugUnitTest lintDebug assembleDebug`, and `connectedDebugAndroidTest` only with a device/emulator). Verify release build with the project's existing signing workflow; do not fabricate signing credentials. Record commands, exit codes, failures and artifacts. Manual tests must identify device/API and actual observations. Screenshot tests alone cannot establish motion smoothness.

## 9. Execution order and deliverables

1. Baseline: inspect repository and previous audit; capture build/test baseline; create `YEAROS_MASTER_ISSUE_REGISTER.md` with all 44 IDs plus newly discovered issues. Each entry: source path/line, evidence class, severity, reproduction, expected/actual, root cause, fix, test, status. Identify overlaps and false positives explicitly.
2. Correct P0 data/security issues first, then P1 functional/analytics/contrast issues. Add regression tests alongside fixes. Do not batch unrelated risky migrations without recovery plan.
3. Correct P2/P3 usability, accessibility, visual and performance defects; implement approved UX refinements after core stability. Preserve visual identity and feature coverage.
4. Run automated tests, build checks, manual device tests and regression across linked features. Fix failures and rerun affected tests; do not stop at first success.
5. Deliver `YEAROS_RELEASE_VERIFICATION.md`: commit/branch, changed files, issue status table, test commands/results, screenshots, performance measurements, known limitations, untested scenarios, migration/backup notes and release recommendation. Update README or existing audit with accurate status, without deleting historical evidence.

### Release gate

No unresolved verified P0/P1 defects; no known data-loss or privacy bypass; all core journeys pass on tested devices; Insights contrast issue reproduced and corrected or explicitly unresolved; migrations and backup round-trip verified; no unexplained failing tests; visual and accessibility checks documented; release build verified. If any gate is unverified, label it **NOT VERIFIED**, not passed. Do not describe the app as perfect or 100% bug-free. Do not publish to Google Play automatically.

**Final instruction:** Start by inspecting the existing code and issue register, then implement corrections and verify them. Do not return another PRD or merely a list of suggestions. The requested outcome is a corrected existing YearOS application with evidence of what was fixed and what remains unverified.
