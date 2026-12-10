# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Run Commands

```bash
# Debug build
./gradlew assembleDebug

# Install on connected device
./gradlew installDebug

# Run unit tests
./gradlew test

# Run a single unit test class
./gradlew test --tests "com.example.myfirstapp.ExampleUnitTest"

# Run instrumented tests (requires connected device/emulator)
./gradlew connectedAndroidTest

# Clean build
./gradlew clean assembleDebug
```

minSdk is **34** (Android 14) — no need to handle legacy API paths.

## Architecture Overview

This app discovers call recordings made by the phone's built-in (OEM) call recorder — verified on Samsung, other OEM folders unverified — copies them to private storage, and uploads them to a backend (which stores them in S3 and queues analysis). The app does not record calls itself. The pipeline is:

```
BootReceiver / MyApp.onCreate / "Sync Now" → SyncScheduler → DiscoveryWorker
                                    ├── CallRecordingDiscovery  (MediaStore query)
                                    ├── WatermarkStore          (DataStore, last scan timestamp)
                                    ├── FileManager             (SHA-256, copy to private storage)
                                    └── RecordingDao            (Room, deduplication by sha256)

RecordingsListScreen "Upload" → SyncScheduler.enqueueUpload(mediaStoreId) → UploadWorker
                                    └── BackendRepository
                                          1. POST recordings/prepare  → recordingId + pre-signed S3 PUT URL
                                          2. PUT file to S3 via OkHttp (no AWS creds in app)
                                          3. POST recordings/confirm  → backend queues analysis
```

**Key design decisions:**
- `WatermarkStore` tracks the last `DATE_ADDED` epoch seen. `getCurrent()` never returns earlier than the app's `firstInstallTime`, so **only recordings added after install are imported** (a product decision — don't back-fill). `clear()` ("Rescan since install") resets to install time, not 0.
- Third-party apps cannot record call audio (Android 10+ gives them silence; `CALL_AUDIO_INTERCEPTION` is system-only), which is why this app reuses OEM recorder files.
- Deduplication is by SHA-256: `DiscoveryWorker` skips a file if a matching hash already exists in Room, preventing re-import from another device or prior run.
- `RecordingStatus` flow in practice: `DISCOVERED → COPIED → UPLOADING → UPLOADED`; `FAILED` (with `lastError`) on any error. `UploadWorker` returns `Result.retry()` on failure, so WorkManager retries with exponential backoff while the row stays `FAILED`. `READY` exists in the enum (UI treats it like `COPIED`) but nothing sets it yet.
- Upload is manual only (per-recording button); unique work name `upload_<mediaStoreId>` with `KEEP` ignores double taps.
- Backend base URL is `BuildConfig.BACKEND_BASE_URL`, read from `backend.baseUrl` in `local.properties` (default `http://10.0.2.2:8080/`, i.e. host localhost from the emulator). Cleartext HTTP is enabled in the manifest.
- Never put AWS credentials in the app — S3 access is only via backend-issued pre-signed URLs. `upload/AwsConfig.kt` and `upload/S3Uploader.kt` are comment-only leftovers from the old direct-S3 approach and can be deleted.
- WorkManager is initialized manually (auto-init disabled in manifest) so Hilt's `HiltWorkerFactory` can inject into workers. This is wired in `MyApp`.
- Periodic work runs every 15 minutes (`SyncScheduler.PERIODIC_WORK_NAME`). `enqueueSyncNow()` enqueues an expedited one-time run.

**Discovery rules** (`CallRecordingDiscovery`):
- Folders: `core/RecorderProfiles.kt` — per-OEM SQL LIKE patterns on MediaStore `DATA`; first matching profile wins, keep specific before generic. Only Samsung (`Recordings/Call/`) is device-verified.
- Filenames: `core/RecordingNameParser.kt` (pure Kotlin, unit-tested in `app/src/test/.../RecordingDiscoveryRulesTest.kt`) tries several timestamp formats (`_YYYYMMDD_HHMMSS`, Samsung `_YYMMDD_HHMMSS`, Xiaomi `_YYYYMMDDHHMMSS`, `YYYY-MM-DD HH-MM-SS`); unknown formats fall back to `DATE_MODIFIED`.
- `findCandidateFolders()` powers Diagnostics' "Other folders that look like call recordings" (path contains call/record, or `IS_RECORDING`), used to find recorder paths on new devices. When adding an OEM, add its folder to `RecorderProfiles` and a test case.
- Google Phone app devices (Motorola, OnePlus India, Pixel, Nothing…) store recordings privately, so discovery can't reach them (device-verified on moto g85 and OnePlus 10T). They are imported manually through the share target: `ui/share/ShareReceiverActivity` (ACTION_SEND/SEND_MULTIPLE, `audio/*`) → `core/ShareImporter`. The import runs while the activity is open, because the URI grant ends when it closes. Rows get a stable negative `mediaStoreId` derived from the SHA-256, so they never collide with real MediaStore ids.

## DI (Hilt) Layout

- `di/AppModule.kt` — provides `DataStore<Preferences>`, `WorkManager`, `OkHttpClient`, Retrofit and `BackendApi`
- `di/DatabaseModule.kt` — provides `AppDatabase` and `RecordingDao`
- Workers use `@HiltWorker` + `@AssistedInject`

## UI

Jetpack Compose with Navigation Compose. Screens and their entry points:
- `PermissionScreen` — first-run `READ_MEDIA_AUDIO` permission request
- `SyncDashboardScreen` — main screen; shows sync status, triggers manual sync
- `RecordingsListScreen` — lists all `RecordingEntity` rows from Room; per-row Play/Pause + seek (`MediaPlayer` in `RecordingsViewModel`, plays `copiedToPrivatePath`, falls back to `filePath`)
- `DiagnosticsScreen` — per-OEM folder counts, candidate folders, install time/watermark, "Copy report" (plain-text report testers send back), "Rescan since install"

Navigation graph is defined in `navigation/AppNavigation.kt`.
