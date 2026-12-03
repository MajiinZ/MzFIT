# MzFit 0.9.0 — December 3, 2026

Version code: 11. Android remains the primary implementation.

## Delivered

- Three-step routine builder using equipment, experience, focus and available time. All 72 preference combinations produce editable templates with no prescribed loads. Templates do not save until confirmed in the existing routine editor.
- Bodyweight starting option includes wall push-ups; 11 additional original exercise guides bring the library to 33.
- Copy the last logged set into an empty, unchecked set without silently logging it.
- Swap an unlogged exercise with confirmation; protect logged sets, preserve saved routines and update the draft plan/exercise together.
- Session review with completed sets, recorded repetitions, timed work, external volume, previous matching-session comparison and new recorded load bests. No estimated calories, recovery score or invented strength measurement.
- Export/import routine JSON via the Android file picker. A 256 KB maximum, format/version checks, existing routine validation and fresh IDs protect imports. Import is a preview, not a database write. Routine files exclude schedules and workout history; they are not full-history backups.
- Memoized record calculations and grouped live exercise history reduce repeated scans while typing. Navigation drawer scrolls to keep all destinations reachable on constrained screens.
- In-app and hosted-policy source updated to describe routine transfers.

## Product and architecture

Read [PRODUCT_STRATEGY.md](PRODUCT_STRATEGY.md) for evidence-backed positioning, acquisition/activation steps, proposed measures and an explicit roadmap. Read [ARCHITECTURE_0_9.md](ARCHITECTURE_0_9.md) for state boundaries, persistence invariants, performance limits and a future optional cloud design.

No network backend, account system, paid subscription, public feed, third-party marketing SDK or medical programming has been added. These require separate product validation and privacy/release work. Nothing in this release establishes superiority over competitors or universal suitability.

## Validation

- 53 shared/data/Compose desktop tests passed, including all planner combinations, review math, swap protection and copied-set checkpoint recovery.
- 26 Android instrumentation tests passed on the Android 37 emulator, including routine-file round trip, invalid/oversized file rejection and existing transaction/recovery coverage.
- Guided UI smoke test selected dumbbells, practiced experience, muscle focus and 15 minutes; the expected three-movement template opened in the editable routine screen. The test closed without saving.
- At 150% system font scale, the navigation drawer and Privacy & safety screen remained reachable. Original emulator font scale was restored. This is a targeted check, not a full accessibility certification.
- Debug APK, Android test APK and signed release AAB built successfully. Release lint: 0 errors, 27 warnings, 1 hint.
- Final debug APK signature verified; package version 0.9.0 / code 11 / target API 36 confirmed. ZIP alignment check returned 0. All eight packaged 64-bit native ELF libraries in the AAB passed the 16 KB static alignment check.
- Emulator runtime used 4 KB pages. Full 16 KB runtime testing, TalkBack coverage and human coaching accuracy are not claimed.

Previous release evidence remains in PLAY_VALIDATION.md and is historical.

## Release gates

Existing Play account/contact, hosted privacy page, store graphics/screenshots, license review, 16 KB runtime checks, accessibility acceptance and real-workout/camera testing remain required. Full-history restore and cross-device synchronization remain planned. Do not uninstall a debug-signed development app just to install the differently signed release APK: existing local history would be removed, and export is not yet a full restore workflow.

## Debug APK SHA-256

5b6e3657b33d9a52eed32d54ab12f4f42190bce25dba2b8cbbb5148d82441570
