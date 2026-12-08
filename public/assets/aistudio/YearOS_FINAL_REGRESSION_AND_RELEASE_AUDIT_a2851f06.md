# YearOS | Regression Correction & Release Gate

**Repository:** https://github.com/NiranjanYadavIN/YearOS  
**Reviewed tree:** `10abdbb7cd20fc696309df9dc95e79997f70e845`  
**Application ID:** `com.yearos` (owner-approved; do not change).  
**Scope:** Existing Android application only. This is a follow-up to the Master Fix specification, not a replacement PRD or an exhaustive completed audit.

## 1. Execution contract

Preserve all features, existing data, package identity, Kotlin/Compose/Room/DataStore architecture, offline-first operation, free access and existing visual design. No new login, ads, subscriptions, backend, destructive migrations or redesign. Read `YEAROS_MASTER_ISSUE_REGISTER.md`, `YEAROS_RELEASE_VERIFICATION.md` and the original Master Fix specification. Reconcile all 54 tracked issues against current code and tests. Do not treat a report's Verified label as independent proof. The reported 60 passing tests have not been independently rerun in this review.

The following six findings are source-based. REG-01 is an observed incomplete rollback path; REG-02–06 are source-supported risks requiring targeted reproduction. Priorities are proposed. Reproduce, correct and test each; document any disproven risk with evidence. Do not stop after the first fix.

## 2. Mandatory regression corrections

### REG-01 | P0 | Restore atomicity and crash recovery
**Source:** `data/repository/YearOsRepository.kt`, lines 751–870, particularly 823–865.

Room commits before preferences restore. If the latter fails, the catch path attempts to restore preferences and vision files but does not restore the committed Room database. A process interruption between filesystem swap and database commit can also leave mismatched state.

**Required:** Stage and validate the full payload; coordinate database, files, preferences and timer state through a durable recovery protocol. Keep a recoverable pre-restore state until the commit is complete. Serialize restore against other mutations and workers. On startup reconcile interrupted operations before exposing inconsistent data. Do not delete the last recoverable copy during cleanup. Preserve coroutine cancellation semantics; recovery must survive cancellation and process death. Report committed-with-warning separately from failed-and-rolled-back.

**Acceptance:** Inject failures before and after every filesystem rename, Room commit, preference write, timer cancellation and cleanup. Kill/restart at each durable checkpoint. Verify that all entity IDs, relationships, image bytes and preferences are either consistently old or consistently restored. Test low storage, repeated restore, concurrent worker and failed rollback recovery.

### REG-02 | P1 | Invalid embedded image validation
**Source:** `YearOsRepository.kt`, lines 768–791.

Bounds decode is wrapped in `runCatching`; only upper dimension bounds are checked. Invalid or unsupported payloads can produce nonpositive dimensions and still be written.

**Required:** Reject decode errors, nonpositive dimensions, unsupported or truncated image content and oversized payloads before mutation. Bound decoded bytes, pixel count and memory; verify actual image decoding safely rather than trusting headers or extensions. Preserve previous data on rejection. Apply equivalent validation during preview.

**Acceptance:** Test random bytes encoded as Base64, empty bytes, truncated JPEG/PNG, malformed headers, huge dimensions, valid images and aggregate size limits. No invalid image may silently replace a valid image.

### REG-03 | P1 | Onboarding partial completion
**Source:** `ui/viewmodel/YearOsViewModel.kt`, lines 580–614.

`saveOnboarding` precedes optional goal and habit writes. Failure or process death after the first write can mark onboarding complete while requested seed records are missing. Retrying can duplicate records.

**Required:** Make setup recoverable and idempotent across Room and DataStore. Complete onboarding only after required writes succeed; retain input and provide retry. Ensure optional Skip creates no seed records. Treat reminder scheduling failure separately from durable setup.

**Acceptance:** Inject failure after profile, goal and habit writes; restart and retry. Verify exactly one requested goal/habit, correct link, no duplicate records, no premature navigation, and correct Skip behavior.

### REG-04 | P1 | Stale goal completion toggle
**Source:** `YearOsViewModel.kt`, lines 694–703.

Serialized execution still calculates `!goal.isCompleted` from the captured object. Multiple queued taps may use identical stale state and whole-row updates can overwrite unrelated changes.

**Required:** Read current state inside the serialized database transaction or use an atomic targeted update. Define whether rapid taps are processed or intentionally coalesced. Reconcile milestone-derived completion rules. Inspect analogous milestone toggle and other whole-row updates for the same pattern.

**Acceptance:** Two and three rapid toggles, concurrent milestone edit, archived/deleted goal and concurrent title edit. Verify deterministic final state and preservation of unrelated fields.

### REG-05 | P1 | Journal durable save versus draft cleanup
**Source:** `YearOsViewModel.kt`, lines 987–1007.

Room insert succeeds before `clearJournalDraft`. If cleanup fails, the save callback may report failure even though the entry exists. Retrying a new entry can duplicate it.

**Required:** Use a stable submission identity or equivalent durable idempotency. Distinguish committed entry from draft cleanup failure. Prevent delayed draft writes from resurrecting a submitted draft. Preserve unsaved text when the actual insert fails. Apply the same review to capsule, planner and reset drafts.

**Acceptance:** Inject Room failure, DataStore cleanup failure, process death after insert, rapid save and pending draft writes. Verify exactly one entry per submission, correct edit identity and accurate UI status. Verify locked journal drafts are not exposed.

### REG-06 | P1 | Backup preview/confirmation mismatch
**Source:** `YearOsViewModel.kt`, lines 1320–1375.

Preview and confirmation read the URI separately. A mutable document provider can return different bytes after approval.

**Required:** Bind confirmation to the exact validated payload using a bounded immutable staged copy or content digest with mandatory re-preview on change. Reject stale preview tokens and direct restore calls that bypass confirmation. Clean up temporary private files on cancellation, expiry and restart. Prevent concurrent preview/restore confusion.

**Acceptance:** Modify source bytes after preview; revoke URI access; select another backup while preview is active; cancel; confirm twice. Only the explicitly approved payload may be restored.

## 3. Full regression verification still required

The independent review has not covered every file or run the APK. Complete the remaining audit rather than marking unexamined areas passed.

| Area | Required checks |
|---|---|
| All 54 historical/new IDs | Map each to actual implementation, targeted test and status; identify overlapping root causes. |
| Today, Goals, Habits, Planner | Quick Add, edit, delete/undo, recurring dates, linked goals, priority consistency, rapid taps and back navigation. |
| Journal, Future Self, Vision Board | Draft lifecycle, save failures, privacy, image selection, editing, lock/unlock and local clock changes. |
| Insights, Year in Pixels, Wrapped | Dark/light contrast, chart totals, historical years, leap dates, midnight, timezones, empty data and accessibility. |
| Focus, reminders, Comeback, Reset | Idempotent completion, cancel/worker races, background/foreground, reboot, Doze, reminder permission, cross-feature state. |
| Settings and data | Backup round-trip, old formats, migration 1→2→3, restore recovery, delete-all, pending Undo/drafts, biometrics, notification settings. |
| Shared UI and navigation | Spotlight tour skip/replay, Quick Add, system back, keyboard, rotation, process recreation, safe insets, 48dp targets, TalkBack, reduced motion. |
| Performance | Large datasets, startup, scrolling, animation frame pacing, low RAM/storage, image decoding, release R8 behavior. |

## 4. Release evidence and stop conditions

Run and record actual commands, exit codes, test counts, failing test names and artifact paths. Extend the existing regression suite with targeted fault injection, not merely happy-path tests. Run unit/Robolectric, lint, debug assembly and release compilation/R8; run connected tests only when a device exists. Build signed AAB using the owner's existing signing setup; never invent or commit secrets.

Real-device gates: all screens in light/dark, especially Insights; 320/360/411/600dp widths; font scale up to 200%; API 24–36 representative devices; physical IME, TalkBack, biometrics, Recents masking, notification delivery and 60/90/120Hz frame pacing. Record actual screenshots and measurements. No fabricated results. The previous report explicitly left these device/signing gates unverified.

Update `YEAROS_MASTER_ISSUE_REGISTER.md` and `YEAROS_RELEASE_VERIFICATION.md` with the six IDs, source references, reproduction, changes, test evidence, remaining risks and exact commit. Use statuses FIXED AND TESTED, SOURCE FIX ONLY, NOT VERIFIED, BLOCKED, or DISPROVEN WITH EVIDENCE. No unresolved P0/P1 defect or unverified mandatory release gate may be labeled release-ready. Do not publish automatically.
