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

This app discovers Samsung call recordings, copies them to private storage, and uploads them to a backend (which stores them in S3 and queues analysis). The app does not record calls itself. The pipeline is:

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
- `WatermarkStore` tracks the last `DATE_ADDED` epoch seen. `DiscoveryWorker` only queries MediaStore for files newer than this watermark, then advances it after a successful run.
- Deduplication is by SHA-256: `DiscoveryWorker` skips a file if a matching hash already exists in Room, preventing re-import from another device or prior run.
- `RecordingStatus` flow in practice: `DISCOVERED → COPIED → UPLOADING → UPLOADED`; `FAILED` (with `lastError`) on any error. `UploadWorker` returns `Result.retry()` on failure, so WorkManager retries with exponential backoff while the row stays `FAILED`. `READY` exists in the enum (UI treats it like `COPIED`) but nothing sets it yet.
- Upload is manual only (per-recording button); unique work name `upload_<mediaStoreId>` with `KEEP` ignores double taps.
- Backend base URL is `BuildConfig.BACKEND_BASE_URL`, read from `backend.baseUrl` in `local.properties` (default `http://10.0.2.2:8080/`, i.e. host localhost from the emulator). Cleartext HTTP is enabled in the manifest.
- Never put AWS credentials in the app — S3 access is only via backend-issued pre-signed URLs. `upload/AwsConfig.kt` and `upload/S3Uploader.kt` are comment-only leftovers from the old direct-S3 approach and can be deleted.
- WorkManager is initialized manually (auto-init disabled in manifest) so Hilt's `HiltWorkerFactory` can inject into workers. This is wired in `MyApp`.
- Periodic work runs every 15 minutes (`SyncScheduler.PERIODIC_WORK_NAME`). `enqueueSyncNow()` enqueues an expedited one-time run.

**Filename pattern matched by `CallRecordingDiscovery`:**
```
Call recording <ContactName>_YYMMDD_HHMMSS.m4a
```
Files must also live under a path containing `Recordings/Call`.

## DI (Hilt) Layout

- `di/AppModule.kt` — provides `DataStore<Preferences>`, `WorkManager`, `OkHttpClient`, Retrofit and `BackendApi`
- `di/DatabaseModule.kt` — provides `AppDatabase` and `RecordingDao`
- Workers use `@HiltWorker` + `@AssistedInject`

## UI

Jetpack Compose with Navigation Compose. Screens and their entry points:
- `PermissionScreen` — first-run `READ_MEDIA_AUDIO` permission request
- `SyncDashboardScreen` — main screen; shows sync status, triggers manual sync
- `RecordingsListScreen` — lists all `RecordingEntity` rows from Room
- `DiagnosticsScreen` — raw debug info (watermark, MediaStore count, etc.)

Navigation graph is defined in `navigation/AppNavigation.kt`.
