# Health Connect Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ironlog writes finished workouts and typed body weights to Health Connect, reads weight and body fat from other apps, off until the owner switches it on. Ships as 0.8.0-beta (code 13).

**Architecture:** A `HealthGateway` interface (real Health Connect implementation, fake for tests) and a `HealthSync` class with all the logic, tested against the fake and a real in-memory Room database. Sync state (switch, times, what was written) lives in its own DataStore file, kept out of Android backups. A small settings section and a privacy screen for the system's permission pages.

**Tech Stack:** `androidx.health.connect:connect-client:1.1.0` (latest stable, minSdk 26), Room (database version 6), DataStore, Compose.

**Spec:** `docs/superpowers/specs/2026-12-17-ironlog-1-0-design.md`, section 3.

## Global Constraints

- Off until switched on. Never runs in the background: only on app open (last sync older than 15 minutes), after data changes while the app runs, and on "Sync now".
- Permissions: write exercise, read weight, write weight, read body fat. Whatever is granted works; the rest shows as not allowed.
- Record ids: `workout-<id>` (version = end time), `weight-<measurement id>`.
- Imported readings go into "Body weight" / "Body fat" (found by name, any letter case, as `bodyWeightUnit` does), created if missing (body weight in the app's unit, body fat in "%"). Same type and time as an existing entry: skipped. Ironlog's own records: skipped by origin.
- No personal data leaves the phone except into Health Connect on this phone. Copy follows the app: sentence case, no dashes.
- Version 0.8.0-beta, code 13. Database version 6 (coach routines move to 7).

## Review Focus

1. Deleting a workout, a body weight entry, or the whole "Body weight" measurement removes the matching records from Health Connect at the next sync. Test in Task 3.
2. A permission granted later (exercise allowed only after weeks) sends all finished workouts then, not only new ones. Test in Task 3.
3. A reading imported from a scale is never written back as an Ironlog record, also after a backup restore. Tests in Tasks 2 and 3.
4. A failing Health Connect call (quota, revoked permission) leaves nothing half-recorded: what failed is retried next time, the error shows in settings. Test in Task 3.
5. A running workout is never written; a workout ending at or before its start still makes a valid session (end = start + 1 s). Tests in Tasks 1 and 3.

---

### Task 1: Gateway, mapping, sync store

**Files:**
- Create: `app/src/main/java/com/ironlog/app/health/HealthGateway.kt` (interface and value types), `health/HealthMapping.kt` (pure functions), `health/HealthStore.kt` (DataStore "health")
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts` (connect-client 1.1.0), `res/xml/data_extraction_rules.xml`, `res/xml/backup_rules.xml` (exclude `datastore/health.preferences_pb`)
- Test: `app/src/test/java/com/ironlog/app/health/HealthMappingTest.kt`, `health/FakeHealthGateway.kt`

**Interfaces:**
- Produces:
  - `enum class HealthStatus { AVAILABLE, NOT_INSTALLED, NEEDS_UPDATE, NOT_SUPPORTED }`
  - `enum class HealthAccess { WRITE_EXERCISE, WRITE_WEIGHT, READ_WEIGHT, READ_BODY_FAT }`
  - `data class SessionOut(val clientId: String, val start: Instant, val end: Instant, val title: String, val notes: String, val version: Long)`
  - `data class WeightOut(val clientId: String, val time: Instant, val kg: Double, val version: Long)`
  - `data class Reading(val time: Instant, val value: Double, val fromThisApp: Boolean)` (kg for weight, percent for body fat)
  - `interface HealthGateway { fun status(): HealthStatus; suspend fun granted(): Set<HealthAccess>; suspend fun writeSessions(s: List<SessionOut>); suspend fun writeWeights(w: List<WeightOut>); suspend fun deleteSessions(clientIds: List<String>); suspend fun deleteWeights(clientIds: List<String>); suspend fun readWeights(since: Instant): List<Reading>; suspend fun readBodyFat(since: Instant): List<Reading> }`
  - `fun sessionFor(w: WorkoutWithExercises, unit: WeightUnit): SessionOut`, `fun workoutNotes(w: WorkoutWithExercises, unit: WeightUnit): String`, `fun weightFor(m: MeasurementEntity, unit: WeightUnit, version: Long): WeightOut`, `fun weightKey(m: MeasurementEntity): String` (`"<takenAt>:<value>"`), `fun accessText(granted: Set<HealthAccess>): String`
  - `HealthStore(context)`: `val state: Flow<HealthState>`; `HealthState(enabled: Boolean, lastSyncAt: Long?, lastReadAt: Long?, lastError: String?, written: Map<String, String>)`; setters `setEnabled`, `recordSuccess(at, readAt?)`, `recordError(message)`, `setWritten(map)`
- [ ] **Step 1: Failing tests** (`HealthMappingTest`, plain JUnit; build `WorkoutWithExercises` by hand):
  - `sessionUsesIdNameTimesAndEndAsVersion`: id 7, name "Push day", 18:00 to 19:05 → clientId "workout-7", title "Push day", version == endedAt
  - `sessionEndingAtStartLastsOneSecond` (Review Focus 5): end == start → end == start + 1 s
  - `notesListExercisesWithDoneSets`: "Bench press: 3 sets, best 80 kg × 8" per line; exercises with no done set left out; lb when unit is LB
  - `weightIsInKg`: entry 176.4 in a "lb" type → kg 80.0 (±0.01), clientId "weight-<id>"
  - `accessTextNamesWhatIsAllowed`: all four → "Sends workouts and weight. Reads weight and body fat."; only WRITE_EXERCISE → "Sends workouts. Not allowed: sending weight, reading weight, reading body fat."; none → "Nothing allowed yet."
- [ ] **Step 2: Run** `./gradlew -q testDebugUnitTest --tests '*HealthMappingTest*'`. Expected: compile failure (unresolved `sessionFor`).
- [ ] **Step 3: Implement** the types, mapping and store; add the dependency and the backup exclusions. `FakeHealthGateway` (test sources) keeps written records in maps by client id, a settable `status`, `granted`, `readings`, and an optional `failOn` call name that throws.
- [ ] **Step 4: Run** the same command. Expected: 0 failures.
- [ ] **Step 5: Commit** `Health Connect: gateway, mapping and sync state`

### Task 2: Imported readings are marked (database version 6)

**Files:**
- Modify: `data/db/Entities.kt` (`MeasurementEntity` gets last field `val fromHealth: Boolean = false`), `data/db/IronlogDatabase.kt` (version 6, `MIGRATION_5_6`: `ALTER TABLE measurement ADD COLUMN fromHealth INTEGER NOT NULL DEFAULT 0`), `data/db/Daos.kt` (WorkoutDao `finishedIds(): List<Long>`), `app/schemas/.../6.json`
- Test: `data/MigrationTest.kt`, `data/BodyAndBackupTest.kt`

- [ ] **Step 1: Failing tests:** `version5DataSurvivesAndFromHealthIsFalse` (a v5 measurement row reads back with `fromHealth == false`); `backupKeepsFromHealth` (a row with `fromHealth = true` survives export and restore); `oldBackupWithoutFromHealthRestores`.
- [ ] **Step 2: Run** `./gradlew -q testDebugUnitTest --tests '*MigrationTest*' --tests '*BodyAndBackupTest*'`. Expected: compile failure (no `fromHealth`).
- [ ] **Step 3: Implement** the field, migration, registration and DAO query.
- [ ] **Step 4: Run** the same command. Expected: 0 failures (a first run may only generate 6.json; run again).
- [ ] **Step 5: Commit** `Health Connect: mark imported measurements (DB v6)`

### Task 3: Sync logic

**Files:**
- Create: `health/HealthSync.kt`
- Test: `app/src/test/java/com/ironlog/app/health/HealthSyncTest.kt` (Robolectric, in-memory database, `FakeHealthGateway`, `HealthStore` on a temp DataStore)

**Interfaces:**
- Consumes: Task 1 types and store, Task 2 `fromHealth` and `finishedIds()`, `bodyWeightUnit`, `kgToUnit`/`unitToKg`, `SettingsRepository.current().unit`.
- Produces:
  - `class HealthSync(gateway: HealthGateway, store: HealthStore, db: IronlogDatabase, workouts: WorkoutRepository, body: BodyRepository, settings: SettingsRepository, ownPackage: String, clock: () -> Long = System::currentTimeMillis)`
  - `suspend fun sync(): SyncOutcome` (`SyncOutcome(sentWorkouts: Int, sentWeights: Int, removed: Int, imported: Int, error: String?)`), one at a time (Mutex)
  - `suspend fun syncIfDue()` (enabled and last sync older than 15 minutes or never)
  - `fun start(scope: CoroutineScope, debounceMs: Long = 2_000)` (after the first value, changes to finished workout ids or measurements sync when enabled)
  - `val state: Flow<HealthState>`, `val gateway`
- Rules: per stream, only with its permission. Workouts: finished ids not in `written` are written; `written` workout ids with no local row are deleted. Weights: entries of the first body weight type with `fromHealth == false`; new or changed `weightKey` is written with version = now; gone ones deleted. Reading: from `lastReadAt − 2 days`, or `now − 365 days` the first time; weight converted to the type's unit and rounded to 0.01; skip own origin and same type and time; insert with `fromHealth = true`. Writes go in chunks of 200. A failing call stops the sync, records the error, keeps `written` for what succeeded.
- [ ] **Step 1: Failing tests:**
  - `firstSyncSendsAllFinishedWorkoutsNotTheRunningOne` (Review Focus 5)
  - `secondSyncSendsOnlyNewOnes`
  - `deletedWorkoutIsRemoved` (Review Focus 1)
  - `deletedWeightAndDeletedTypeAreRemoved` (Review Focus 1)
  - `editedWeightIsResentWithHigherVersion`
  - `exerciseAllowedLaterSendsEverything` (Review Focus 2)
  - `importCreatesTypesConvertsUnitsAndSkipsDuplicatesAndOwn` (body weight type in lb: 80 kg reading → 176.37 lb; same time twice → one entry; own origin skipped; "Body fat" created in "%")
  - `importedReadingsAreNotSentBack` (Review Focus 3)
  - `failureRecordsErrorAndRetriesNextTime` (Review Focus 4)
  - `syncIfDueWaitsFifteenMinutes`
  - `disabledDoesNothing`
- [ ] **Step 2: Run** `./gradlew -q testDebugUnitTest --tests '*HealthSyncTest*'`. Expected: compile failure (no `HealthSync`).
- [ ] **Step 3: Implement** `HealthSync`.
- [ ] **Step 4: Run** the same command. Expected: 0 failures.
- [ ] **Step 5: Commit** `Health Connect: sync workouts, weight and body fat`

### Task 4: Real gateway, manifest, settings section, privacy screen

**Files:**
- Create: `health/HealthConnectGateway.kt`, `ui/health/HealthSettings.kt` (`HealthSettingsSection(inset)`, view model), `health/HealthPrivacyActivity.kt`
- Modify: `IronlogApp.kt` (`AppContainer` param `healthGateway: HealthGateway = HealthConnectGateway(context)`, `val health = HealthSync(...)`, `health.start(appScope)` in `onCreate`), `MainActivity.kt` (`onStart` → `health.syncIfDue()` in app scope), `ui/profile/Profile.kt` (section after "Your data"), `AndroidManifest.xml`
- Test: `app/src/test/java/com/ironlog/app/ui/HealthSettingsTest.kt`

**Interfaces:**
- `HealthConnectGateway(context)`: `getSdkStatus` → status (API below 28 → NOT_SUPPORTED); records built with `Metadata.manualEntry(clientId, version)`, `ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING`; deletes by client ids; reads page through `ReadRecordsRequest`; `fromThisApp` by `metadata.dataOrigin.packageName`. Also `val permissions: Set<String>` and `fun permissionContract()` for the UI.
- Manifest: the four `android.permission.health.*` permissions, `<queries><package android:name="com.google.android.apps.healthdata" /></queries>`, the privacy activity with `androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE`, and an `activity-alias` with `android.intent.action.VIEW_PERMISSION_USAGE`, category `android.intent.category.HEALTH_PERMISSIONS`, permission `android.permission.START_VIEW_PERMISSION_USAGE`.
- Section: "Health Connect" header; switch "Sync with Health Connect" (subtitle "Workouts and weight go to Health Connect; weight and body fat come back"); when switched on: unavailable → a row "Get Health Connect" (Play Store) or "Update Health Connect", switch stays off; available → the permission request, on with anything granted. Rows: status ("Last synced today at 18:05", "Not synced yet", "Last sync failed. Try Sync now."), `accessText`, "Allow more" when something is missing, "Sync now" (snackbar with what happened). Text under it: turning off keeps what is already in Health Connect.
- [ ] **Step 0:** run `ui-consistency:adjusting` for the settings section (one region of one screen).
- [ ] **Step 1: Failing tests** (`HealthSettingsTest`, Compose with an in-memory container and `FakeHealthGateway`): `notInstalledOffersPlayStore` (status NOT_INSTALLED, tap the switch → "Get Health Connect" shown, switch off); `onShowsStatusAndSyncNow` (enabled, synced → "Last synced", "Sync now"; tap → snackbar "Sent 1 workout"); `missingAccessOffersAllowMore`.
- [ ] **Step 2: Run** `./gradlew -q testDebugUnitTest --tests '*HealthSettingsTest*'`. Expected: compile failure.
- [ ] **Step 3: Implement** gateway, wiring, manifest, section, privacy screen.
- [ ] **Step 4: Run** the full suite `./gradlew -q testDebugUnitTest`. Expected: 0 failures.
- [ ] **Step 5: Commit** `Health Connect: settings, permissions and privacy screen`

### Task 5: Tour, README, release

**Files:** `TourApp.kt` (fake gateway, synced state), `ScreenshotTour.kt` (shot of the section), `README.md` (feature line and privacy paragraph)

- [ ] **Step 1:** tour shot `13c-settings-health`; run the tour. Expected: all shots written, the section visible.
- [ ] **Step 2:** README: what goes where, when, and that nothing leaves the phone.
- [ ] **Step 3:** full suite green; signed build `IRONLOG_VERSION_NAME=0.8.0-beta IRONLOG_VERSION_CODE=13`; `aapt2 dump badging` shows the health permissions and the alias; cert digest matches.
- [ ] **Step 4: Commit** `Health Connect: README and tour`, push, CI green.
