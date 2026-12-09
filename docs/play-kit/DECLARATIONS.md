# MzFit Play Console declaration worksheet

Applies to the current accountless Android build, version 0.9.3, package com.mlpt.app. Use this worksheet alongside the exact bundle you submit.

| Play Console item | What the current app does |
| --- | --- |
| App access | Core features require no account or subscription. Optional pose coaching requires camera permission and compatible hardware. |
| Ads | The current build does not display ads. |
| Health apps | Declare the activity and fitness features. MzFit logs workouts and provides general fitness guidance and optional experimental pose feedback. It does not use Health Connect or offer medical features. |
| Account deletion | The app has no account creation. Users can remove local data through Android app storage settings. Files they exported must be removed separately. |
| Content rating and audience | Complete the questionnaire for the published build and select the intended audience in Play Console. |
| Data safety | Review the on-device data and SDK processing separately, as outlined below. |

## Data safety

- Training profile, routines, workout history, notes and saved pose measurements stay in device storage. The app has no account backend or developer-operated upload of those records.
- Camera frames are processed on the device. MzFit does not save or upload photos or videos from coaching.
- The Android document picker writes exports to a location selected by the user. Review the user-directed transfer exception when completing the form.
- Bundled ML Kit Pose Detection may process installation identifiers, app and device information, feature usage, performance and error diagnostics. Google documents HTTPS transport and the SDK's use of Firebase Remote Config and Installations. Review the exact SDK version and applicable collection, purpose, sharing and deletion answers before submitting. An optional camera feature does not establish that all SDK collection is optional.
- Android storage clearing and uninstalling remove app-private local data. Neither removes existing exports or diagnostics previously processed by Google.

References: [Play app content](https://support.google.com/googleplay/android-developer/answer/9859455), [Health apps declaration](https://support.google.com/googleplay/android-developer/answer/14738291), [ML Kit SDK disclosure](https://developers.google.com/ml-kit/android-data-disclosure), [Firebase SDK disclosure](https://firebase.google.com/docs/android/play-data-disclosure).
