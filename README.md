# CallRecording

A native Android app (Kotlin, Jetpack Compose) that **finds the call recordings made by the phone's built-in call recorder, copies them into private storage, and uploads them to a backend** for analysis.

The app does not record calls itself. Android blocks third-party apps from recording call audio: they get silence. Instead it reuses the recordings that the phone maker's system dialer saves, for example on Samsung with Phone app → Settings → Record calls turned on.

**Only new recordings are picked up.** Recordings that already existed when the app was installed are ignored.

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

**Discovery rules:**
- **Folders.** An audio file is picked up if it is in a known recorder folder (`core/RecorderProfiles.kt`). Only Samsung is verified on a real device; the other folders come from public reports.

  | Profile | Folders |
  |---|---|
  | Samsung (verified) | `Recordings/Call/`, `/Call/` at the storage root (older One UI) |
  | Xiaomi / Redmi / POCO | `MIUI/sound_recorder/call_rec/`, `Recordings/call_rec/` |
  | OnePlus (OxygenOS ≤ 11) | `Record/PhoneRecord/` |
  | Oppo / Realme / OnePlus (ColorOS) | `Music/Recordings/Call Recordings/`, `Recordings/Call Recordings/` |
  | Vivo / iQOO | `Recordings/Record/Call/`, `Record/Call/` |
  | Huawei / Honor | `Sounds/CallRecord/`, `Recordings/CallRecord/` |
  | Generic | any `CallRecord/`, `CallRecordings/`, `Call Recordings/`, `Call_Recordings/`, `CallRecording/` folder |

- **Filenames.** `core/RecordingNameParser.kt` reads the contact and time from several naming styles, such as Samsung's `Call recording John_250101_101500.m4a` and Xiaomi's `John(+91…)_20250101101500.mp3`. If it can't read a time, it uses the file's modified time.
- **Only new.** Only files added to MediaStore after the saved watermark are scanned, and the watermark is never earlier than the install time.
- **No duplicates.** Files whose SHA-256 is already in the database are skipped.

**Phones using the Google Phone app** (Motorola, OnePlus in India, Pixel, Nokia, Nothing…): the dialer keeps recordings in its own private storage, so automatic discovery can't find them. Tested on a moto g85 and a OnePlus 10T. Instead, the user imports each one by hand: **Phone → Recents → call details → recording → Share → "Import call recording"**. `ui/share/ShareReceiverActivity.kt` and `core/ShareImporter.kt` copy the file, skip duplicates by SHA-256, and store it as `COPIED`, the same as a discovered recording. Shared files have no MediaStore id, so each gets a stable negative id derived from its hash.

| Phone | Dialer | How recordings reach the app |
|---|---|---|
| Samsung Galaxy A35 (tested) | Samsung Phone | automatic (`Recordings/Call/`) |
| moto g85 5G, OnePlus 10T (tested) | Google Phone | manual share from the Phone app |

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
- **Recordings list**: lists every recording with its status. Each has **Play/Pause** (with a seek bar while playing, using the app's private copy) and an **Upload** button for recordings that are copied.
- **Import call recording** (share target): shows the result of importing audio shared from another app.
- **Diagnostics**: shows the file count for each known recorder folder, and **other folders that look like call recordings**: folders whose path mentions "call" or "record", or whose files MediaStore flags as recordings. It also shows the install time and watermark, a **Copy report** button, and **Rescan since install**.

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

### Testing without a supported phone
Push a file into a known recorder folder, then tap **Sync Now**. The file must be added *after* the app was installed:

```sh
adb shell mkdir -p /sdcard/Recordings/Call
adb push sample.m4a "/sdcard/Recordings/Call/Call recording John Doe_250101_101500.m4a"
```

The app only sees the file after MediaStore has indexed it. If it doesn't appear on the **Diagnostics** screen, reboot the emulator or device to force a rescan.

### Checking a new phone model
1. Turn on the phone's built-in call recording and make a short test call.
2. Install the app, then open **Diagnostics** (wrench icon).
3. If the call shows up under a known recorder folder, that brand works. If it only shows up under "Other folders…", add that folder to `RecorderProfiles.kt`. Either way, tap **Copy report** and send the text to the developers.

The app only scans recordings made after it was installed. On a phone that already has recordings, the counts on the Diagnostics screen still show them, because they cover all files.

## Known gaps

- Non-Samsung folders and filename formats have not been checked on real devices yet.
- Files in a folder with a `.nomedia` file are not indexed by MediaStore, so the app can't see them.
- Uploads only start when you tap the button. There is no automatic upload after a recording is copied.
- `RecordingStatus.READY` exists but nothing sets it.
- The S3 key is stored locally as `recordings/<sha256>.m4a`. That is only an assumption about the backend's naming, not a value the backend returns.
- The package name is still the template's `com.example.myfirstapp`. The app is shown as "Noted AI Call Recording".
- **Legal:** call recording and processing laws vary by jurisdiction. Get consent where it is required.
