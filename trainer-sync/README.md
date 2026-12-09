# MzFit trainer sync

MzFit stores trainer rosters, one-time invitations and assigned routines in SQLite. The hosted pilot runs on Cloudflare Workers with Durable Object storage. Trainer and client codes grant separate access. Invitations expire after seven days, and each client can see their own assignments.

## Hosted pilot

1. On Windows, extract the pilot ZIP and open `MzFit.exe` from the extracted folder. Go to **Trainers → Sync roster** and paste your private trainer access code. MzFit asks for this code when you reopen the app.
2. Add a client by nickname, select **Copy invitation code**, and share the full code privately with the intended client. Select a routine and choose **Send to Android**.
3. On Android, install the pilot APK and open **Train → Trainer pilot inbox**. Paste the full invitation into the app and accept it. The inbox loads assignments when opened. Use **Refresh assignments** while the inbox is open, and tap a routine to review and save it.

The pilot sends the client nickname and assigned routine, including any notes in the routine, to the hosted service. Android workout history and camera data stay outside trainer sync. The Android pilot is distributed separately as an APK.

### Deploy and maintain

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
| GET /routines | Client bearer token | Returns that client’s assignments and portable routine JSON |

The integration test verifies trainer and client isolation, role separation, replacement and single-use invitation codes, and assignment retries without duplicates.
