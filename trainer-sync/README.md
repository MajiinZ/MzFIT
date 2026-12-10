# MzFit trainer sync

MzFit stores trainer rosters, one-time invitations and assigned routines in SQLite. The hosted pilot runs on Cloudflare Workers with Durable Object storage. Trainer and client codes grant separate access. Invitations expire after seven days, and each client can see their own assignments.

## Hosted pilot

1. On Windows, extract the pilot ZIP and open `MzFit.exe` from the extracted folder. Go to **Trainers → Sync roster** and paste your private trainer access code. MzFit asks for this code when you reopen the app.
2. Add a client by nickname. Select **Show invite QR** for an in-person invite or **Copy invitation code** to share it privately. Select a routine and choose **Send to Android**.
3. On Android, install the pilot APK and open **Train → Trainer pilot inbox**. Select **Scan invite** and point the camera at the Windows QR, or paste the invitation code. Select **Accept invitation** to connect. The inbox loads assignments when opened. Use **Start workout** to train or **Review & save** to keep a copy.

The pilot sends the client nickname and assigned routine, including any notes in the routine, to the hosted service. On Android, finish an assigned workout and select **Share finish time with my trainer** before saving. If offline, MzFit queues the report with the workout and retries while the app is running or on its next launch. Disconnecting drops unsent reports. A finish-time report includes the assignment ID, session ID and finish timestamp. Private workout notes and camera data stay local.

On Windows, select the client in **Sync roster** and choose **Refresh roster** to see the latest shared finish time and total reported sessions per assignment. Repeating an assigned workout adds a session. Retrying the same report counts it once. Deploy the updated sync service and update both pilot apps to use this feature. The Android pilot is distributed separately as an APK.

### Deploy and maintain

The updated Android pilot caches the current trainer's assignments after download. The newest assignment the client hasn't completed appears on Today, and a saved draft takes priority. Disconnecting clears the cached assignments. In Windows, **Trainers → Templates** lets you save and duplicate plans before assigning them from the roster.

Workout recaps require a compatible sync service. When it advertises recap support, clients can opt in to sharing logged sets, reps, weights or timed sets and write a separate note. Windows shows the latest five under **View shared recaps** for the selected client. Private workout notes stay in local history. Older app versions and finish-time-only reporting remain compatible.

Use the Cloudflare account that owns the pilot. Authenticate Wrangler, run `node trainer-sync/prepare-hosted.mjs`, then run `npx wrangler@4.171.1 deploy --config trainer-sync/build/hosted.wrangler.json`. The generated configuration contains code hashes. The original trainer credentials stay in the current Windows user's local application data under `MzFit\TrainerSync\Hosted`. Share each trainer’s own access code only with that trainer. Keep the same Worker name and Durable Object migration to preserve existing rosters.

## Local development with USB

1. Build the Windows desktop distribution and Android debug APK with `.\gradlew.bat :composeApp:createDistributable :composeApp:assembleDebug`. Install the debug APK on the test phone.
2. Connect and unlock the Android device with USB debugging authorized. Open `Start-MzFitSync.cmd` to start the local service and open the Windows dashboard. The launcher connects the USB tunnel automatically when one physical device is available. Run `adb -s SERIAL reverse tcp:8787 tcp:8787` when choosing a device manually.
3. On Windows, open **Trainers → Sync roster**, add a client, and copy the invitation code. Choose a routine and select **Send to Android**.
4. On Android, open **Train → Trainer pilot inbox**, then accept the invitation. The inbox loads assignments when opened. Use **Refresh assignments** if the inbox is already open, and tap a routine to review and save it.

The launcher stores the separate local development database and credential in the current Windows user’s local application data.

## Backend development

Use Node with built-in SQLite support. Set `MZFIT_SYNC_DB` to a private local SQLite file before running the service manually.

```text
node --test trainer-sync/server.test.mjs
node trainer-sync/run.mjs --new-trainer
node trainer-sync/run.mjs
```

Keep the trainer token private. Treat invitations as credentials and send only to the intended trainer client. This server binds to loopback for development. Use sample data.

| Endpoint | Caller | Request |
| --- | --- | --- |
| POST /clients | Trainer bearer token | JSON object with name |
| GET /clients | Trainer bearer token | Lists that trainer's roster |
| POST /clients/{id}/invite | Owning trainer bearer token | Replaces unused invitation codes for this client |
| POST /clients/{id}/routines | Owning trainer bearer token | Portable MzFit routine JSON |
| POST /invitations/accept | Recipient with invite | JSON object with invite. Returns the client token. |
| GET /clients/{id}/routines | Owning trainer bearer token | Assignment titles, shared completion counts and latest finish times |
| GET /clients/{id}/recaps | Owning trainer bearer token | Up to five recent opt-in workout recaps |
| POST /routines/{id}/completions | Assigned client bearer token | Session UUID, finish time in epoch milliseconds and optional recap |
| GET /routines | Client bearer token | Client assignments and portable routine JSON. The recap-capable service sends `X-MzFit-Workout-Recaps: 1`. |

The integration test verifies trainer and client isolation, role separation, replacement and single-use invitation codes, and assignment retries without duplicates.
