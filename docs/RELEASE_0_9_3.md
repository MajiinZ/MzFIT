# MzFit 0.9.3 — Play testing candidate

December 7, 2026 · Android version code 14 · package `com.mlpt.app`

## Changes

- Consistent typography, forest-green palette, matching navigation icons and direct muscle-map navigation.
- Interactive training calendar on Today and Progress, with local-date workout details, multiple sessions, recorded set results, and an empty-day state. Historical prescriptions are explicitly labeled as planned targets when actual sets are absent.
- Navigation destination and workout filter survive activity recreation. Android Back closes the drawer or returns to Today before exiting.
- Cleartext network traffic disabled. Offline privacy text and ready-to-host policy updated to 0.9.3.
- Desktop window and packaging use the Android artwork.

## Verified

- Signed release AAB and APK built successfully.
- Release lint: 0 errors, 24 warnings, 2 hints. No blanket lint suppression added.
- 65 shared/JVM tests passed, plus 29 Android instrumentation tests on Samsung SM-S938U: 94 automated tests total.
- Phone updated with debug-signed 0.9.3 without clearing app storage; warm launch returned Status: ok.
- JAR bundle signature and APK signature verified.
- Eight packaged 64-bit native libraries passed the 16 KB ELF LOAD alignment check. Release APK passed `zipalign -c -P 16 4`.
- Release manifest: target SDK 36, non-debuggable, backup disabled, cleartext disabled. SDK-added network, boot, wake-lock and foreground-service permissions remain subject to the documented data-safety review.

## Still required before production

- Create and verify the personal Play Console account; confirm permanent application ID before the first upload.
- Supply a public support email and private privacy-contact route, and host the privacy policy on a stable public HTTPS page. Current fallback support is public GitHub issues with a sensitive-data warning.
- Upload the signed bundle to internal testing; review Play-generated APK installation and the pre-launch report.
- Complete Health apps, Data safety, audience, content rating, ads and app-access declarations. Do not declare zero data collection: Google ML Kit has SDK diagnostic/usage collection.
- Complete the personal-account closed test: at least 12 testers continuously opted in for 14 days, followed by the production-access application.
- Capture current phone screenshots, prepare a 1024 × 500 feature graphic, review third-party notices, and validate accessibility and a complete real workout.
- Establish 16 KB runtime compatibility. The isolated read-only emulator booted with PAGE_SIZE=16384 and accepted the release APK, but user 0 remained RUNNING_LOCKED and Android would not resolve the launcher. Unlock attempt failed. This is not a successful app runtime test; static alignment alone is insufficient.
- Representative pose-coaching acceptance remains unestablished; coaching stays explicitly experimental.

The release-signed APK cannot replace the debug-signed phone app. Do not uninstall the phone app to work around the signature mismatch: its local history would be removed. Use the signed bundle through a separate Play test installation/device until data restoration is addressed.

## Bundle

`composeApp/build/outputs/bundle/release/composeApp-release.aab`

SHA-256: `be229cc01694135956972881057164ac40230fd493269c34a400511cea2bb788`

## Policy references

- https://support.google.com/googleplay/android-developer/answer/14151465
- https://support.google.com/googleplay/android-developer/answer/16679511
- https://developers.google.com/ml-kit/android-data-disclosure
- https://developer.android.com/guide/practices/page-sizes
