# MzFit 0.9.2 — live pose-camera corrections

December 3, 2026 · Android version code 13.

## Observed problem

App-only device snapshots showed the camera image and skeleton rotated sideways while the UI remained portrait. The coach then rejected an upright user as an invalid standing view. The prior landmark status counted all SDK predictions above 0.5 confidence and called them visible. A subsequent on-device re-test exposed moderately frontal views being accepted by the prototype side-view threshold.

Notification-shade captures from an earlier attempt were excluded from diagnosis. Personal demonstration images are stored only under ignored local build output and are not included in this commit.

## Changes

- Live coaching uses a full-window, responsive portrait/landscape view. Camera imagery fits inside its pane instead of cropping wrists/feet to fill it. Stop/save, switch-camera and reset controls remain available while longer feedback scrolls.
- While the live session is active, the activity uses full-sensor orientation and restores the prior orientation afterward. CameraX preview and analysis target rotations follow the display; orientation changes invalidate pending results and reset the active rep phase without resetting accumulated counts.
- SDK points are checked for finite coordinates, confidence >=0.75 and frame bounds. The overlay additionally checks transformed preview bounds. Status describes confidence in relevant joints rather than claiming all 33 landmarks are visible.
- The overlay shows exercise-specific joints, plus optional legs and feet when each complete chain passes stricter confidence, frame-margin and anatomical-proportion checks for three consecutive frames. Incomplete or uncertain foot chains remain hidden. Display-only exponential smoothing reduces jitter; it does not alter rep measurements. Low-visibility or stale tracking clears the overlay.
- Rep angles use a three-sample median. Sustained movement is required before starting an attempt, preventing one noisy middle-range observation from producing a partial attempt. Existing range/return stability and lost-tracking reset rules remain.
- The side-view prototype is more conservative: a sufficiently broad shoulder or hip separation resets tracking and asks for a side-on view. These thresholds are heuristics, not validated estimates of body orientation.
- The camera composition survives portrait/landscape layout changes. Preview-size changes settle for 200 ms before rebinding; a loading indicator covers preview startup. A regression test verifies that rotating the layout does not dispose/recreate the camera component.
- New sessions record algorithm version `angle-checks-v2`; historical sessions retain their stored version.
- Includes the 0.9.1 curved/shaded muscle atlas, selected-muscle panel, directional fiber details and front/back visual previews.

## Validation

- 64 shared/data/Compose desktop tests passed; 26 Android instrumentation tests passed on the connected Samsung phone. Total: 90 tests, zero failures.
- Added regression coverage for non-finite/out-of-frame/low-confidence predictions, range indicator bounds, exercise-specific joints, one-frame false attempts, tracking reset with preserved counters moderately frontal views, optional full-leg visibility and camera composition retention.
- Portrait and landscape feedback states rendered and visually reviewed using clearly labeled camera placeholders.
- Debug APK built and installed as a replacement, preserving app data. Lint debug: 0 errors, 27 warnings, 1 hint.
- On-device snapshots confirmed upright portrait imagery and a working switch to landscape layout. The overlay aligned with the demonstrated body. Curl counters were observed recording attempts, but no ground-truth annotated sequence was collected; no accuracy percentage or independently verified rep count is claimed.
- The final stricter frontal-view check and pinned control layout passed regression/render checks and were installed after the re-test. The conditional-leg and camera-restart refinements were subsequently installed and all 26 device tests passed again. Live rotation and representative exercise testing of those final refinements remain required.

## Boundaries

Camera pose estimation remains a beta SDK plus experimental 2D rules. Dim light, occlusion, clothing, viewpoint and model errors can still produce wrong or missing joints. A high confidence estimate or green overlay does not establish correct or safe technique. No camera images/video are recorded by the app or uploaded by this feature; its existing local derived measurements and SDK diagnostic disclosures remain applicable.

## Technical references

- [CameraX rotation guidance](https://developer.android.com/media/camera/camerax/orientation-rotation)
- [PreviewView transforms and viewport](https://developer.android.com/reference/androidx/camera/view/PreviewView)
- [ImageProxyTransformFactory](https://developer.android.com/reference/androidx/camera/view/transform/ImageProxyTransformFactory)
- [ML Kit pose detection and confidence limitations](https://developers.google.com/ml-kit/vision/pose-detection/android)
