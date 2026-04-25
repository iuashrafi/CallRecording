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

This app discovers Samsung call recordings and copies them to private storage for eventual upload. The core pipeline is:

```
BootReceiver → SyncScheduler → DiscoveryWorker
                                    ├── CallRecordingDiscovery  (MediaStore query)
                                    ├── WatermarkStore          (DataStore, last scan timestamp)
                                    ├── FileManager             (SHA-256, copy to private storage)
                                    └── RecordingDao            (Room, deduplication by sha256)
```

**Key design decisions:**
- `WatermarkStore` tracks the last `DATE_ADDED` epoch seen. `DiscoveryWorker` only queries MediaStore for files newer than this watermark, then advances it after a successful run.
- Deduplication is by SHA-256: `DiscoveryWorker` skips a file if a matching hash already exists in Room, preventing re-import from another device or prior run.
- `RecordingStatus` is a state machine: `DISCOVERED → COPIED → READY → UPLOADED`. `FAILED` is terminal for the current attempt; a future UploadWorker can retry rows with errors.
- WorkManager is initialized manually (auto-init disabled in manifest) so Hilt's `HiltWorkerFactory` can inject into workers. This is wired in `MyApp`.
- Periodic work runs every 15 minutes (`SyncScheduler.PERIODIC_WORK_NAME`). `enqueueSyncNow()` enqueues an expedited one-time run.

**Filename pattern matched by `CallRecordingDiscovery`:**
```
Call recording <ContactName>_YYMMDD_HHMMSS.m4a
```
Files must also live under a path containing `Recordings/Call`.

## DI (Hilt) Layout

- `di/AppModule.kt` — provides `DataStore<Preferences>` and `WorkManager`
- `di/DatabaseModule.kt` — provides `AppDatabase` and `RecordingDao`
- Workers use `@HiltWorker` + `@AssistedInject`

## UI

Jetpack Compose with Navigation Compose. Screens and their entry points:
- `PermissionScreen` — first-run `READ_MEDIA_AUDIO` permission request
- `SyncDashboardScreen` — main screen; shows sync status, triggers manual sync
- `RecordingsListScreen` — lists all `RecordingEntity` rows from Room
- `DiagnosticsScreen` — raw debug info (watermark, MediaStore count, etc.)

Navigation graph is defined in `navigation/AppNavigation.kt`.
