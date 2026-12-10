# CallRecording

A native Android app (Kotlin, Jetpack Compose) that **finds the call recordings made by the Samsung Phone app, copies them into private storage, and uploads them to a backend** for analysis.

The app does not record calls itself. Android blocks third-party apps from recording call audio, so it reuses the recordings Samsung's built-in recorder makes. It only works on Samsung devices with call recording turned on (Phone app → Settings → Record calls).

## How it works

```
BootReceiver / app start / "Sync Now"
        │
        ▼
SyncScheduler ── periodic every 15 min + one-off expedited runs (WorkManager)
        │
        ▼
DiscoveryWorker
  ├── CallRecordingDiscovery   MediaStore query for new Samsung recordings
  ├── WatermarkStore           DataStore: last DATE_ADDED seen
  ├── FileManager              SHA-256 + copy to app-private storage
  └── RecordingDao (Room)      dedupe by sha256, track status
        │
        ▼  (user taps Upload on a recording)
UploadWorker
  1. POST {backend}/recordings/prepare  → recordingId + pre-signed S3 PUT URL
  2. PUT file → S3 (direct; backend never handles the bytes)
  3. POST {backend}/recordings/confirm  → backend queues analysis
```

**Discovery rules:** a file is picked up only if it matches `Call recording <ContactName>_YYMMDD_HHMMSS.m4a` and its path contains `Recordings/Call`. Only files newer than the saved watermark are scanned. Files whose SHA-256 is already in the database are skipped.

**Recording status:** `DISCOVERED → COPIED → UPLOADING → UPLOADED`, or `FAILED` with `lastError` set. If an upload fails, WorkManager retries it with exponential backoff.

**Backend API used:**

| Endpoint | Request | Response |
|---|---|---|
| `POST recordings/prepare` | `sha256, displayName, contactName, recordedAt, durationMs, sizeBytes, deviceId` | `recordingId, uploadUrl, uploadUrlExpiresAt` |
| `POST recordings/confirm` | `recordingId` | `status, analysisStatus` |

The app holds no AWS credentials. All S3 access goes through pre-signed URLs that the backend issues.

## Screens

- **Permission**: asks for `READ_MEDIA_AUDIO` on first run.
- **Sync dashboard**: shows status, stats and the last sync time, with a **Sync Now** button.
- **Recordings list**: lists every recording with its status, and has an **Upload** button for recordings that are copied.
- **Diagnostics**: shows the watermark, the MediaStore count and other debug info.

## Tech stack

Kotlin 2.0, Jetpack Compose (Material 3) and Navigation Compose, Hilt, WorkManager, Room, DataStore, Retrofit/Gson and OkHttp. `minSdk` 34 (Android 14), `targetSdk` 35, AGP 8.10, Gradle 8.11.

## Project layout

```
app/src/main/java/com/example/myfirstapp/
├── MyApp.kt, MainActivity.kt   Hilt app (custom WorkManager init), Compose host
├── core/        discovery, watermark, file copy, scheduler, workers, boot receiver
├── upload/      UploadWorker (AwsConfig.kt / S3Uploader.kt are empty leftovers)
├── backend/     Retrofit API, request/response models, repository (S3 PUT)
├── data/        Room database, entity, DAO, status enum, models
├── di/          Hilt modules
├── navigation/  AppNavigation.kt
└── ui/          permission, dashboard, recordings, diagnostics, theme
```

## Running it

### Requirements
- **JDK 17+.** The JDK bundled with Android Studio works.
- **Android SDK** with platform 35. Set `ANDROID_HOME`, or put `sdk.dir` in `local.properties`.
- **A device on Android 14 or later.** Use a Samsung phone to get real recordings.

### Configure the backend URL
Create `local.properties` in the project root. It is gitignored.

```properties
sdk.dir=/Users/<you>/Library/Android/sdk
backend.baseUrl=http://192.168.1.50:8080/
```

- If `backend.baseUrl` is not set, it defaults to `http://10.0.2.2:8080/`, which is your computer's localhost as seen from the **emulator**.
- On a **physical device**, use your computer's LAN IP, or run `adb reverse tcp:8080 tcp:8080` and use `http://localhost:8080/`.
- The URL must end with `/`, because Retrofit requires it.
- Cleartext HTTP is enabled in the manifest for development.

### Option A: Android Studio (easiest)
1. In Android Studio, choose **File → Open** and pick this folder. Wait for Gradle sync to finish.
2. Connect a device with USB debugging on, or start an emulator (API 34+).
3. Press **Run ▶**.

### Option B: Command line / VS Code
```sh
./gradlew assembleDebug          # build → app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug           # install on the connected device/emulator
adb shell am start -n com.example.myfirstapp/.MainActivity
adb logcat --pid=$(adb shell pidof -s com.example.myfirstapp)   # app logs
```
In VS Code, run these commands in the integrated terminal. The Kotlin extension gives basic editing support. Debugging, Compose previews, the Room/database inspector and the WorkManager inspector are only available in Android Studio. You still need Android Studio, or the standalone SDK command-line tools, for the SDK and emulator.

### Tests
```sh
./gradlew test                   # unit tests
./gradlew connectedAndroidTest   # instrumented tests (device required)
```
Only the template example tests exist so far.

### Testing without a Samsung phone
Push a file that matches the naming pattern into the expected folder, then tap **Sync Now**:

```sh
adb shell mkdir -p /sdcard/Recordings/Call
adb push sample.m4a "/sdcard/Recordings/Call/Call recording John Doe_250101_101500.m4a"
```

The app only sees the file after MediaStore has indexed it. If it doesn't appear on the **Diagnostics** screen, reboot the emulator or device to force a rescan.

## Known gaps

- Uploads only start when you tap the button. There is no automatic upload after a recording is copied.
- `RecordingStatus.READY` exists but nothing sets it.
- The S3 key is stored locally as `recordings/<sha256>.m4a`. That is only an assumption about the backend's naming, not a value the backend returns.
- The package name is still the template's `com.example.myfirstapp`.
- **Legal:** call recording and processing laws vary by jurisdiction. Get consent where it is required.
